package io.github.lorisilbagnino.autospot.location

import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import androidx.core.content.ContextCompat
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.Notifications
import io.github.lorisilbagnino.autospot.R
import io.github.lorisilbagnino.autospot.data.AppSettings
import io.github.lorisilbagnino.autospot.data.LocationPrefs
import io.github.lorisilbagnino.autospot.data.TripMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Registra partenza, tragitto e parcheggio dell'auto. Guidato da [AutomationService]:
 *  - collegamento: crea il tragitto (o riprende quello in attesa), legge la partenza, avvia il tragitto;
 *  - scollegamento: ferma il tragitto, legge subito la posizione di parcheggio e la conferma solo se
 *    l'auto non si ricollega entro l'attesa scelta dall'utente.
 *
 * @param sleep attesa affidabile anche in Doze (allarmi del servizio).
 * @param setLocationForeground attiva/disattiva il tipo "location" del servizio in primo piano.
 * @param onIdle chiamato quando non c'è più nulla in sospeso (il servizio può chiudersi).
 */
class TripRecorder(
    private val ctx: Context,
    private val scope: CoroutineScope,
    private val sleep: suspend (String, Long) -> Unit,
    private val setLocationForeground: (Boolean) -> Boolean,
    private val onIdle: () -> Unit,
) {
    private val store get() = Graph.trips
    private var prefs = LocationPrefs()

    private var tripId: Long? = null
    private var address: String? = null
    private var tripStartedAt = 0L
    private var startAccuracy: Float? = null

    private var departureJob: Job? = null
    private var parkingJob: Job? = null
    /** Istante della conferma del parcheggio, per il conto alla rovescia nella notifica. */
    var parkingConfirmAt = 0L
        private set

    private var listener: LocationListener? = null
    private var mode = TripMode.OFF
    private val buffer = mutableListOf<TrackPoint>()
    private var bufferDistance = 0.0
    private var lastFlush = 0L
    private var distanceAnchor: Location? = null
    private var lastFix: Location? = null

    /** Parcheggio in attesa di conferma: il servizio deve restare attivo. */
    val busy get() = parkingJob?.isActive == true

    fun onConnected(address: String, name: String, settings: AppSettings) {
        if (!settings.recordsLocation(address)) return
        prefs = settings.location
        if (!prefs.departure && !prefs.parking && prefs.tripMode == TripMode.OFF) return
        if (!LocationSource.hasFine(ctx)) {
            Graph.log.warn(Graph.str(R.string.log_loc_no_permission))
            return
        }
        scope.launch {
            val current = tripId
            if (current != null && this@TripRecorder.address == address.uppercase()) {
                if (parkingJob?.isActive == true) {
                    // Ricollegata prima della conferma (sosta breve): il tragitto continua
                    parkingJob?.cancel()
                    parkingJob = null
                    io { store.reopen(current) }
                    Graph.log.info(Graph.str(R.string.log_loc_trip_resumed, name))
                    setLocationForeground(true)
                    startTracking(current)
                }
                return@launch
            }
            if (current != null) {
                // Un'altra auto mentre la prima attende la conferma: si chiude subito la prima
                if (parkingJob?.isActive == true) {
                    parkingJob?.cancel()
                    finish(current, notify = false)
                } else {
                    return@launch
                }
            }
            val now = System.currentTimeMillis()
            val resumable = io {
                store.setIncludedInBackup(prefs.includeInBackup)
                store.resumable(address, now, RESUME_WINDOW_MS)?.also { store.reopen(it.id) }
                    .also { store.closeStale(now, prefs.parkingConfirmSec * 1000L, RESUME_WINDOW_MS, exceptId = it?.id) }
            }
            val id = resumable?.id ?: io { store.createTrip(address, name, now) }
            tripId = id
            this@TripRecorder.address = address.uppercase()
            tripStartedAt = resumable?.startTime ?: now
            startAccuracy = resumable?.start?.accuracy
            lastFix = null
            distanceAnchor = null
            if (!setLocationForeground(true)) Graph.log.warn(Graph.str(R.string.log_loc_no_background))
            if (!LocationSource.isLocationOn(ctx)) Graph.log.warn(Graph.str(R.string.log_loc_off))
            Graph.log.info(Graph.str(if (resumable != null) R.string.log_loc_trip_resumed else R.string.log_loc_trip_started, name))

            if (resumable == null && prefs.departure) {
                departureJob = scope.launch {
                    val fix = LocationSource.bestFix(ctx, DEPARTURE_TIMEOUT_MS, GOOD_ACCURACY_M, LAST_KNOWN_MAX_AGE_MS)
                    if (fix != null && tripId == id && (startAccuracy ?: Float.MAX_VALUE) > fix.accuracy) {
                        io { store.setStart(id, Fix.of(fix)) }
                        startAccuracy = fix.accuracy
                        Graph.log.success(Graph.str(R.string.log_loc_departure_saved, fix.accuracy.toInt()))
                    } else if (fix == null) {
                        Graph.log.warn(Graph.str(R.string.log_loc_departure_missing))
                    }
                }
            }
            startTracking(id)
        }
    }

    fun onDisconnected(address: String) {
        val id = tripId ?: return
        if (this.address != address.uppercase() || parkingJob?.isActive == true) return
        val disconnectedAt = System.currentTimeMillis()
        stopTracking(id)
        departureJob?.cancel()
        val confirmMs = prefs.parkingConfirmSec * 1000L
        parkingConfirmAt = disconnectedAt + confirmMs
        parkingJob = scope.launch {
            val fix = if (prefs.parking) parkingFix() else null
            io { store.setPendingEnd(id, fix?.let { Fix.of(it).copy(time = disconnectedAt) }, disconnectedAt) }
            setLocationForeground(false)
            if (prefs.parking && fix == null) Graph.log.warn(Graph.str(R.string.log_loc_parking_missing))
            val left = parkingConfirmAt - System.currentTimeMillis()
            if (left > 0) sleep(TIMER_PARKING, left)
            finish(id, notify = true)
            parkingJob = null
            onIdle()
        }
    }

    /** Servizio in chiusura: salva i punti in memoria (il tragitto resta aperto e verrà ripreso o chiuso). */
    fun release() {
        tripId?.let { stopTracking(it, async = false) }
    }

    private suspend fun finish(id: Long, notify: Boolean) {
        tripId = null
        address = null
        val trip = io {
            store.close(id)
            store.trip(id)
        } ?: return
        val km = trip.distanceM / 1000
        when {
            trip.end != null -> Graph.log.success(Graph.str(R.string.log_loc_parking_saved, trip.end.accuracy?.toInt() ?: 0))
            else -> Graph.log.info(Graph.str(R.string.log_loc_trip_ended))
        }
        if (trip.pointCount > 0) Graph.log.info(Graph.str(R.string.log_loc_trip_stats, trip.pointCount, km))
        if (notify && prefs.parkingNotify && trip.end != null) Notifications.parking(ctx, trip)
        io { store.applyRetention(prefs.retentionDays, prefs.maxMb) }
    }

    /**
     * Posizione dell'auto alla disconnessione: l'ultimo punto del tragitto se recente e preciso,
     * altrimenti un fix nuovo (l'utente è ancora vicino all'auto).
     */
    private suspend fun parkingFix(): Location? {
        lastFix?.takeIf { LocationSource.ageMs(it) <= 45_000 && it.accuracy <= GOOD_ACCURACY_M }?.let { return it }
        return LocationSource.bestFix(ctx, PARKING_TIMEOUT_MS, 20f, 60_000)
    }

    // -------------------------------------------------------------------------------------------
    // Tragitto
    // -------------------------------------------------------------------------------------------

    private fun startTracking(id: Long) {
        mode = prefs.tripMode
        if (mode == TripMode.OFF || listener != null) return
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return
        val provider = LocationSource.trackingProvider(ctx) ?: run {
            Graph.log.warn(Graph.str(R.string.log_loc_off))
            return
        }
        val l = LocationListener { onLocation(id, it) }
        val request = LocationRequest.Builder(mode.intervalMs)
            .setMinUpdateIntervalMillis(mode.intervalMs)
            .setMinUpdateDistanceMeters(mode.minDistanceM)
            .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
            .build()
        try {
            lm.requestLocationUpdates(provider, request, ContextCompat.getMainExecutor(ctx), l)
            listener = l
            lastFlush = System.currentTimeMillis()
        } catch (e: SecurityException) {
            Graph.log.warn(Graph.str(R.string.log_loc_no_permission))
        }
    }

    private fun stopTracking(id: Long, async: Boolean = true) {
        listener?.let { l -> runCatching { ctx.getSystemService(LocationManager::class.java)?.removeUpdates(l) } }
        listener = null
        flush(id, async)
    }

    private fun onLocation(id: Long, l: Location) {
        if (l.isMock || !l.hasAccuracy() || l.accuracy > mode.maxAccuracyM) return
        lastFix = l
        // Distanza: solo spostamenti più ampi dell'incertezza (niente "chilometri" da fermi)
        val anchor = distanceAnchor
        if (anchor == null) {
            distanceAnchor = l
        } else {
            val d = anchor.distanceTo(l)
            if (d > maxOf(l.accuracy, anchor.accuracy, 5f)) {
                bufferDistance += d
                distanceAnchor = l
            }
        }
        buffer += TrackPoint(
            time = l.time,
            lat = l.latitude,
            lon = l.longitude,
            accuracy = l.accuracy,
            altitude = if (mode.fullData && l.hasAltitude()) l.altitude else null,
            speed = if (mode.fullData && l.hasSpeed()) l.speed else null,
            bearing = if (mode.fullData && l.hasBearing()) l.bearing else null,
        )
        // Partenza imprecisa o mancante (es. garage sotterraneo): la migliora il primo punto buono
        if (prefs.departure && (startAccuracy ?: Float.MAX_VALUE) > 50f && l.accuracy <= GOOD_ACCURACY_M &&
            System.currentTimeMillis() - tripStartedAt < 5 * 60_000
        ) {
            startAccuracy = l.accuracy
            departureJob?.cancel()
            scope.launch {
                io { store.setStart(id, Fix.of(l)) }
                Graph.log.success(Graph.str(R.string.log_loc_departure_saved, l.accuracy.toInt()))
            }
        }
        val now = System.currentTimeMillis()
        if (buffer.size >= 30 || now - lastFlush >= 20_000) flush(id)
    }

    private fun flush(id: Long, async: Boolean = true) {
        lastFlush = System.currentTimeMillis()
        if (buffer.isEmpty()) return
        val points = buffer.toList()
        val distance = bufferDistance
        buffer.clear()
        bufferDistance = 0.0
        if (async) scope.launch { io { store.addPoints(id, points, distance) } }
        else runCatching { store.addPoints(id, points, distance) }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    companion object {
        const val TIMER_PARKING = "parking"
        private const val GOOD_ACCURACY_M = 25f
        private const val DEPARTURE_TIMEOUT_MS = 60_000L
        private const val PARKING_TIMEOUT_MS = 25_000L
        private const val LAST_KNOWN_MAX_AGE_MS = 120_000L
        /** Un tragitto rimasto aperto (app chiusa dal sistema) si riprende se fermo da meno di così. */
        private const val RESUME_WINDOW_MS = 30 * 60_000L
    }
}
