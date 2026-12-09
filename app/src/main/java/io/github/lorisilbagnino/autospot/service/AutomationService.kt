package io.github.lorisilbagnino.autospot.service

import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.Notifications
import io.github.lorisilbagnino.autospot.R
import io.github.lorisilbagnino.autospot.bt.BluetoothHelper
import io.github.lorisilbagnino.autospot.data.AppSettings
import io.github.lorisilbagnino.autospot.data.Diagnostics
import io.github.lorisilbagnino.autospot.feedback.FeedbackEvent
import io.github.lorisilbagnino.autospot.feedback.FeedbackPlayer
import io.github.lorisilbagnino.autospot.hotspot.HotspotAccessibilityService
import io.github.lorisilbagnino.autospot.hotspot.HotspotController
import io.github.lorisilbagnino.autospot.hotspot.HotspotResult
import io.github.lorisilbagnino.autospot.location.LocationSource
import io.github.lorisilbagnino.autospot.location.TripRecorder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

enum class Phase { IDLE, WAITING_ENABLE, ENABLING, ACTIVE, WAITING_DISABLE, DISABLING, PAUSED, WAITING_UNLOCK, PARKING }

data class ServiceState(
    val running: Boolean = false,
    val devices: Map<String, String> = emptyMap(),
    val phase: Phase = Phase.IDLE,
    /** Istante (ms) in cui scatterà l'azione programmata, per il conto alla rovescia. */
    val scheduledAt: Long = 0L,
)

/**
 * Servizio in primo piano attivo solo mentre l'auto è collegata (più il tempo di disattivazione).
 * Gestisce ritardi, tentativi multipli, il controllo periodico (watchdog) e lo spegnimento.
 */
class AutomationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val hotspotMutex = Mutex()
    private var settings = AppSettings()

    /** Dispositivi monitorati attualmente collegati: indirizzo -> nome */
    private val connected = linkedMapOf<String, String>()

    private var enableJob: Job? = null
    private var disableJob: Job? = null
    private var watchdogJob: Job? = null
    /** L'utente ha spento l'hotspot a mano durante questa sessione in auto: niente watchdog. */
    private var paused = false
    private var wakeLock: PowerManager.WakeLock? = null
    /** Azione rimandata allo sblocco del telefono: true = accendi, false = spegni, null = nessuna. */
    private var pendingOnUnlock: Boolean? = null
    private val timers = mutableMapOf<String, CompletableDeferred<Unit>>()

    /** Servizio in primo piano anche di tipo "location" (registrazione delle posizioni in corso). */
    private var locationForeground = false
    private val recorder by lazy {
        TripRecorder(this, scope, ::sleepReliably, ::setLocationForeground, ::onRecorderIdle)
    }

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val event = when (intent.action) {
                Intent.ACTION_SCREEN_ON -> "screen on"
                Intent.ACTION_SCREEN_OFF -> "screen off"
                Intent.ACTION_USER_PRESENT -> "unlocked by the user"
                else -> intent.action
            }
            Graph.log.detail(
                "Phone: $event · ${Diagnostics.phoneState(context)} · waiting for unlock to " +
                    when (pendingOnUnlock) { true -> "turn ON"; false -> "turn OFF"; null -> "(nothing)" }
            )
            if (intent.action == Intent.ACTION_SCREEN_OFF) return
            val pending = pendingOnUnlock ?: return
            pendingOnUnlock = null
            scope.launch {
                delay(if (intent.action == Intent.ACTION_SCREEN_ON) 1_500 else 800)
                Graph.log.info(if (intent.action == Intent.ACTION_SCREEN_ON) Graph.str(R.string.log_screen_on_retry) else Graph.str(R.string.log_unlocked_retry))
                if (pending) {
                    if (connected.isNotEmpty() && !paused) ensureHotspotOn()
                } else if (connected.isEmpty()) {
                    disableHotspotAndStop()
                }
                updateNotification()
            }
        }
    }

    private val apReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val state = intent.getIntExtra(HotspotController.EXTRA_AP_STATE, -1)
            updateNotification()
            if ((state == HotspotController.AP_DISABLED || state == HotspotController.AP_FAILED) && shouldWatch()) {
                scope.launch {
                    delay(3_000)
                    if (shouldWatch() && HotspotController.isEnabled(this@AutomationService) == false) {
                        Graph.log.warn(Graph.str(R.string.log_hotspot_dropped))
                        ensureHotspotOn()
                    }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        _state.update { it.copy(running = true) }
        ContextCompat.registerReceiver(
            this, apReceiver, IntentFilter(HotspotController.ACTION_AP_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED
        )
        ContextCompat.registerReceiver(
            this, unlockReceiver,
            IntentFilter().apply { addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) },
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Deve avvenire subito (entro pochi secondi da startForegroundService)
        if (!goForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val action = intent?.action ?: ACTION_EVALUATE
        if (action == ACTION_TIMER) {
            // Allarme di sistema scaduto: sblocca l'attesa corrispondente
            timers[intent?.getStringExtra(EXTRA_TIMER)]?.complete(Unit)
            return START_STICKY
        }
        val address = intent?.getStringExtra(EXTRA_ADDRESS)
        val name = intent?.getStringExtra(EXTRA_NAME)
        Graph.log.detail(
            "Service: ${action.substringAfterLast('.')}${address?.let { " ${name ?: ""} (${Diagnostics.mask(it)})" } ?: ""} · " +
                "phase=${_state.value.phase} · ${Diagnostics.phoneState(this)}"
        )
        scope.launch {
            settings = Graph.settings.current()
            when (action) {
                ACTION_CONNECTED -> if (address != null) onDeviceConnected(address, name ?: address)
                ACTION_DISCONNECTED -> if (address != null) onDeviceDisconnected(address)
                ACTION_BT_OFF -> {
                    Graph.log.info(Graph.str(R.string.log_bt_off))
                    connected.keys.toList().forEach { onDeviceDisconnected(it) }
                    maybeStop()
                }
                ACTION_EVALUATE -> evaluate()
                ACTION_PAUSE -> pauseAndDisable()
                ACTION_RESUME -> {
                    paused = false
                    Graph.log.info(Graph.str(R.string.log_automation_resumed))
                    if (connected.isNotEmpty()) { ensureHotspotOn(); startWatchdog() }
                }
                ACTION_STOP -> {
                    Graph.log.info(Graph.str(R.string.log_service_stopped))
                    shutdown()
                }
            }
            updateNotification()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        _state.value = ServiceState()
        runCatching { unregisterReceiver(apReceiver) }
        runCatching { unregisterReceiver(unlockReceiver) }
        releaseWakeLock()
        recorder.release()
        scope.cancel()
        super.onDestroy()
    }

    // -------------------------------------------------------------------------------------------
    // Logica
    // -------------------------------------------------------------------------------------------

    private fun onDeviceConnected(address: String, name: String) {
        if (!settings.automationEnabled) {
            maybeStop(); return
        }
        val isNew = connected.put(address, name) == null
        if (pendingOnUnlock == false) pendingOnUnlock = null
        if (disableJob?.isActive == true) {
            disableJob?.cancel()
            Graph.log.info(Graph.str(R.string.log_reconnected_cancel, name))
            setPhase(if (paused) Phase.PAUSED else Phase.ACTIVE)
        }
        disableJob = null
        publishDevices()
        if (!isNew) return

        Graph.log.info(Graph.str(R.string.log_connected, name))
        feedback(FeedbackEvent.BT_CONNECTED)
        recorder.onConnected(address, name, settings)
        if (paused) return
        enableJob?.cancel()
        enableJob = scope.launch {
            val delaySec = settings.enableDelaySec
            if (delaySec > 0) {
                setPhase(Phase.WAITING_ENABLE, System.currentTimeMillis() + delaySec * 1000L)
                // Nessun wakelock durante l'attesa: lo sveglia l'allarme di sistema
                sleepReliably(TIMER_ENABLE, delaySec * 1000L)
                acquireWakeLock(60_000)
            }
            if (delaySec == 0) acquireWakeLock(60_000)
            ensureHotspotOn(announce = true)
            releaseWakeLock()
            startWatchdog()
        }
    }

    private fun onDeviceDisconnected(address: String) {
        val name = connected.remove(address)
        publishDevices()
        if (name != null) {
            Graph.log.info(Graph.str(R.string.log_disconnected, name))
            feedback(FeedbackEvent.BT_DISCONNECTED)
            recorder.onDisconnected(address)
        }
        if (connected.isNotEmpty()) return
        if (pendingOnUnlock == true) pendingOnUnlock = null

        enableJob?.cancel()
        stopWatchdog()

        if (!settings.disableOnDisconnect || disableJob?.isActive == true) {
            if (!settings.disableOnDisconnect) {
                scope.launch { Graph.settings.setStartedByApp(false) }
                shutdown()
            }
            return
        }

        disableJob = scope.launch {
            val delaySec = settings.disableDelaySec
            if (delaySec > 0) {
                setPhase(Phase.WAITING_DISABLE, System.currentTimeMillis() + delaySec * 1000L)
                // Nessun wakelock durante l'attesa: lo sveglia l'allarme di sistema
                sleepReliably(TIMER_DISABLE, delaySec * 1000L)
                acquireWakeLock(60_000)
            }
            // Ultima verifica: l'auto potrebbe essersi ricollegata senza che arrivasse l'evento
            val still = BluetoothHelper.connectedTargets(this@AutomationService, settings)
            if (still.isNotEmpty()) {
                still.forEach { connected[it.address] = it.name }
                publishDevices()
                Graph.log.info(Graph.str(R.string.log_still_connected, still.first().name))
                setPhase(Phase.ACTIVE)
                startWatchdog()
                releaseWakeLock()
                return@launch
            }
            disableHotspotAndStop() // il wakelock viene rilasciato da shutdown() o scade da solo
        }
    }

    /** Spegne l'hotspot (se previsto) e chiude il servizio; a telefono bloccato rimanda allo sblocco. */
    private suspend fun disableHotspotAndStop() {
        val startedByApp = Graph.settings.startedByApp()
        if (settings.onlyDisableIfStartedByApp && !startedByApp) {
            Graph.log.info(Graph.str(R.string.log_kept_not_by_app))
        } else if (HotspotController.isEnabled(this) != false) {
            setPhase(Phase.DISABLING)
            val keepIfClients = !settings.disableWithClients
            if (keepIfClients && !(settings.useAccessibilityFallback && HotspotAccessibilityService.isRunning)) {
                Graph.log.warn(Graph.str(R.string.log_cannot_check_clients))
            }
            val r = hotspotMutex.withLock {
                HotspotController.setEnabled(this, false, settings.useAccessibilityFallback, keepIfClients)
            }
            if (r is HotspotResult.Ok) {
                Graph.log.success(Graph.str(R.string.log_hotspot_off_method, r.method))
                feedback(FeedbackEvent.HOTSPOT_OFF)
                if (settings.notifyOnAction) Notifications.event(this, Graph.str(R.string.notif_hotspot_off), Graph.str(R.string.notif_car_disconnected))
            } else {
                r as HotspotResult.Error
                if (r.code == HotspotController.ERR_CLIENTS) {
                    Graph.log.info(Graph.str(R.string.log_kept_clients, r.message))
                    if (settings.notifyOnAction) {
                        Notifications.event(this, Graph.str(R.string.notif_hotspot_kept), Graph.str(R.string.notif_hotspot_kept_text, r.message))
                    }
                    Graph.settings.setStartedByApp(false)
                    shutdown()
                    return
                }
                if (r.code == HotspotController.ERR_LOCKED) {
                    pendingOnUnlock = false
                    Graph.log.warn(Graph.str(R.string.log_locked_will_disable))
                    setPhase(Phase.WAITING_UNLOCK)
                    return
                }
                Graph.log.error(Graph.str(R.string.log_disable_failed, r.message))
                if (settings.notifyOnError) Notifications.event(this, Graph.str(R.string.notif_cannot_disable), r.message, error = true)
            }
        }
        Graph.settings.setStartedByApp(false)
        shutdown()
    }

    private suspend fun evaluate() {
        if (!settings.automationEnabled || !settings.hasTargets) {
            if (connected.isNotEmpty() || disableJob?.isActive == true) Graph.log.info(Graph.str(R.string.log_automation_disabled))
            shutdown()
            return
        }
        // Rimuove i dispositivi che non sono più tra quelli monitorati
        connected.keys.filter { !settings.matches(it) }.forEach { onDeviceDisconnected(it) }
        val targets = BluetoothHelper.connectedTargets(this, settings)
        targets.forEach { onDeviceConnected(it.address, it.name) }
        if (targets.isEmpty() && connected.isEmpty()) maybeStop()
        if (connected.isNotEmpty()) startWatchdog()
    }

    /** Accende l'hotspot con i tentativi configurati. */
    /** @param announce riproduce l'avviso "hotspot attivato" (solo per l'attivazione da connessione). */
    private suspend fun ensureHotspotOn(announce: Boolean = false): Boolean = hotspotMutex.withLock {
        if (paused || connected.isEmpty()) return false
        if (HotspotController.isEnabled(this) == true) {
            setPhase(Phase.ACTIVE)
            return true
        }
        setPhase(Phase.ENABLING)
        val attempts = settings.retryCount + 1
        var last: HotspotResult.Error? = null
        for (i in 1..attempts) {
            val r = HotspotController.setEnabled(this, true, settings.useAccessibilityFallback)
            if (r is HotspotResult.Ok) {
                Graph.settings.setStartedByApp(true)
                Graph.log.success(if (i > 1) Graph.str(R.string.log_hotspot_on_attempt, r.method, i) else Graph.str(R.string.log_hotspot_on_method, r.method))
                if (announce) feedback(FeedbackEvent.HOTSPOT_ON)
                if (settings.notifyOnAction) {
                    Notifications.event(this, Graph.str(R.string.notif_hotspot_on), Graph.str(R.string.log_connected, connected.values.joinToString()))
                }
                setPhase(Phase.ACTIVE)
                return true
            }
            last = r as HotspotResult.Error
            if (r.code == HotspotController.ERR_LOCKED) {
                pendingOnUnlock = true
                // Blocco con PIN: suggerisce Smart Lock alla prossima apertura dell'app
                if (getSystemService(android.app.KeyguardManager::class.java)?.isDeviceLocked == true) Graph.settings.setSmartLockHint()
                Graph.log.warn(Graph.str(R.string.log_locked_will_enable))
                if (settings.notifyOnError) {
                    Notifications.event(this, Graph.str(R.string.notif_unlock), Graph.str(R.string.notif_unlock_text), error = true)
                }
                setPhase(Phase.WAITING_UNLOCK)
                return false
            }
            Graph.log.warn(Graph.str(R.string.log_attempt_failed, i, attempts, r.message))
            if (i < attempts) delay(settings.retryIntervalSec * 1000L)
            if (connected.isEmpty() || paused) break
        }
        Graph.log.error(Graph.str(R.string.log_enable_failed, last?.message.orEmpty()))
        if (settings.notifyOnError) {
            Notifications.event(this, Graph.str(R.string.notif_cannot_enable), last?.message ?: Graph.str(R.string.error_unknown), error = true)
        }
        setPhase(Phase.ACTIVE)
        false
    }

    /**
     * Attesa che funziona anche in Doze: un allarme esatto di sistema e un timer interno
     * corrono in parallelo, vince il primo che scatta.
     */
    private suspend fun sleepReliably(kind: String, ms: Long) {
        val done = CompletableDeferred<Unit>()
        timers[kind] = done
        val am = getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getForegroundService(
            this, kind.hashCode(),
            Intent(this, AutomationService::class.java).setAction(ACTION_TIMER).putExtra(EXTRA_TIMER, kind),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val at = SystemClock.elapsedRealtime() + ms
        try {
            if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        } catch (e: Exception) {
            Graph.log.warn(Graph.str(R.string.log_alarm_failed, e.javaClass.simpleName))
        }
        try {
            withTimeoutOrNull(ms) { done.await() }
        } finally {
            am.cancel(pi)
            timers.remove(kind)
        }
    }

    /** Vibrazione/suono per l'evento, secondo le preferenze dell'utente. */
    private fun feedback(event: FeedbackEvent) {
        val cfg = settings.feedbackFor(event)
        if (!cfg.enabled) return
        val global = settings.feedbackGlobal
        if (global.hotspotOnlyImmediate) {
            if (event == FeedbackEvent.HOTSPOT_ON && settings.enableDelaySec > 0) return
            if (event == FeedbackEvent.HOTSPOT_OFF && settings.disableDelaySec > 0) return
        }
        feedbackJob = FeedbackPlayer.launch(applicationContext, cfg, global)
    }

    /** Avviso in riproduzione: il servizio resta in primo piano finché non finisce (Android 17 silenzia l'audio in background). */
    private var feedbackJob: Job? = null

    private fun shouldWatch() =
        settings.watchdogEnabled && !paused && connected.isNotEmpty() && pendingOnUnlock == null &&
            enableJob?.isActive != true && disableJob?.isActive != true

    private fun startWatchdog() {
        if (!settings.watchdogEnabled || watchdogJob?.isActive == true) return
        watchdogJob = scope.launch {
            while (isActive) {
                delay(settings.watchdogIntervalSec.coerceAtLeast(10) * 1000L)
                if (shouldWatch() && HotspotController.isEnabled(this@AutomationService) == false) {
                    Graph.log.warn(Graph.str(R.string.log_watchdog))
                    ensureHotspotOn()
                }
                updateNotification()
            }
        }
    }

    private fun stopWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = null
    }

    private suspend fun pauseAndDisable() {
        paused = true
        enableJob?.cancel()
        setPhase(Phase.PAUSED)
        Graph.log.info(Graph.str(R.string.log_paused))
        val r = hotspotMutex.withLock { HotspotController.setEnabled(this, false, settings.useAccessibilityFallback) }
        if (r is HotspotResult.Ok) Graph.log.success(Graph.str(R.string.log_manual_off))
        Graph.settings.setStartedByApp(false)
        if (connected.isEmpty()) shutdown()
    }

    private fun maybeStop() {
        if (connected.isEmpty() && disableJob?.isActive != true && pendingOnUnlock != false) shutdown()
    }

    private fun shutdown() {
        enableJob?.cancel()
        disableJob?.cancel()
        stopWatchdog()
        connected.clear()
        releaseWakeLock()
        _state.value = ServiceState(running = true)
        val pendingFeedback = feedbackJob?.takeIf { it.isActive }
        feedbackJob = null
        if (pendingFeedback == null) {
            stopService()
            return
        }
        // Resta in primo piano finché l'avviso non finisce, poi chiude (se nel frattempo nulla è ripartito)
        scope.launch {
            withTimeoutOrNull(10_000) { pendingFeedback.join() }
            if (connected.isEmpty() && enableJob?.isActive != true && disableJob?.isActive != true) stopService()
        }
    }

    private fun stopService() {
        if (recorder.busy) {
            // Parcheggio in attesa di conferma: il servizio resta attivo fino alla fine dell'attesa
            setPhase(Phase.PARKING, recorder.parkingConfirmAt)
            return
        }
        _state.value = ServiceState()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // -------------------------------------------------------------------------------------------
    // Stato, notifica, wakelock
    // -------------------------------------------------------------------------------------------

    private fun setPhase(phase: Phase, scheduledAt: Long = 0L) {
        _state.update { it.copy(phase = phase, scheduledAt = scheduledAt) }
        updateNotification()
    }

    private fun publishDevices() {
        _state.update { it.copy(devices = LinkedHashMap(connected)) }
    }

    private fun goForeground(): Boolean = try {
        startForegroundTyped()
        true
    } catch (e: Exception) {
        Graph.log.error(Graph.str(R.string.log_fgs_denied, e.javaClass.simpleName))
        false
    }

    private fun startForegroundTyped() {
        var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        if (locationForeground) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        ServiceCompat.startForeground(this, Notifications.ID_SERVICE, buildNotification(), types)
    }

    /**
     * Aggiunge/toglie il tipo "location" al servizio in primo piano: serve per ricevere la posizione
     * con il telefono in tasca. Richiede "Consenti sempre" se il servizio è partito in background.
     */
    private fun setLocationForeground(on: Boolean): Boolean {
        if (on == locationForeground) return true
        if (on && !(LocationSource.hasBackground(this) && LocationSource.hasFine(this))) return false
        locationForeground = on
        return try {
            startForegroundTyped()
            true
        } catch (e: Exception) {
            locationForeground = false
            runCatching { startForegroundTyped() }
            false
        }
    }

    /** Il parcheggio è stato confermato: se non c'è altro da fare il servizio si chiude. */
    private fun onRecorderIdle() {
        if (connected.isEmpty() && enableJob?.isActive != true && disableJob?.isActive != true && pendingOnUnlock == null) {
            stopService()
        } else {
            updateNotification()
        }
    }

    @android.annotation.SuppressLint("MissingPermission") // verificato da canNotify()
    private fun updateNotification() {
        if (!isRunning || !Notifications.canNotify(this)) return
        runCatching { NotificationManagerCompat.from(this).notify(Notifications.ID_SERVICE, buildNotification()) }
    }

    private fun buildNotification(): Notification {
        val st = _state.value
        val devices = connected.values.joinToString().ifEmpty { Graph.str(R.string.notif_car_fallback) }
        val hotspotOn = HotspotController.isEnabled(this) == true
        val text = when (st.phase) {
            Phase.WAITING_ENABLE -> Graph.str(R.string.notif_waiting_enable, devices)
            Phase.ENABLING -> Graph.str(R.string.notif_enabling, devices)
            Phase.WAITING_DISABLE -> Graph.str(R.string.notif_waiting_disable)
            Phase.DISABLING -> Graph.str(R.string.notif_disabling)
            Phase.PAUSED -> Graph.str(R.string.notif_paused, devices)
            Phase.WAITING_UNLOCK -> if (pendingOnUnlock == false) Graph.str(R.string.notif_unlock_to_disable)
                else Graph.str(R.string.notif_unlock_to_enable, devices)
            Phase.PARKING -> Graph.str(R.string.notif_parking_wait)
            else -> Graph.str(if (hotspotOn) R.string.notif_connected_on else R.string.notif_connected_off, devices)
        }
        val b = NotificationCompat.Builder(this, Notifications.CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_autospot)
            .setContentTitle(if (hotspotOn) Graph.str(R.string.hotspot_on) else Graph.str(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(Notifications.openAppIntent(this))
        if (st.scheduledAt > 0) {
            b.setUsesChronometer(true).setChronometerCountDown(true).setWhen(st.scheduledAt).setShowWhen(true)
        }
        when (st.phase) {
            Phase.WAITING_DISABLE -> b.addAction(0, Graph.str(R.string.action_turn_off_now), actionIntent(ACTION_STOP_NOW_DISABLE))
            Phase.PAUSED -> b.addAction(0, Graph.str(R.string.action_resume), actionIntent(ACTION_RESUME))
            else -> b.addAction(0, Graph.str(R.string.action_turn_off_hotspot), actionIntent(ACTION_PAUSE))
        }
        return b.build()
    }

    private fun actionIntent(action: String): PendingIntent {
        val i = Intent(this, AutomationService::class.java).setAction(
            if (action == ACTION_STOP_NOW_DISABLE) ACTION_PAUSE else action
        )
        return PendingIntent.getService(this, action.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        releaseWakeLock()
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AutoHotspot:automation")
            .apply { acquire(timeoutMs) }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    companion object {
        const val ACTION_CONNECTED = "io.github.lorisilbagnino.autospot.action.CONNECTED"
        const val ACTION_DISCONNECTED = "io.github.lorisilbagnino.autospot.action.DISCONNECTED"
        const val ACTION_BT_OFF = "io.github.lorisilbagnino.autospot.action.BT_OFF"
        const val ACTION_EVALUATE = "io.github.lorisilbagnino.autospot.action.EVALUATE"
        const val ACTION_PAUSE = "io.github.lorisilbagnino.autospot.action.PAUSE"
        const val ACTION_RESUME = "io.github.lorisilbagnino.autospot.action.RESUME"
        const val ACTION_STOP = "io.github.lorisilbagnino.autospot.action.STOP"
        private const val ACTION_TIMER = "io.github.lorisilbagnino.autospot.action.TIMER"
        private const val EXTRA_TIMER = "timer"
        private const val TIMER_ENABLE = "enable"
        private const val TIMER_DISABLE = "disable"
        private const val ACTION_STOP_NOW_DISABLE = "io.github.lorisilbagnino.autospot.action.STOP_NOW_DISABLE"
        const val EXTRA_ADDRESS = "address"
        const val EXTRA_NAME = "name"

        @Volatile
        var isRunning = false
            private set

        private val _state = MutableStateFlow(ServiceState())
        val state: StateFlow<ServiceState> = _state.asStateFlow()

        fun send(context: Context, action: String, address: String? = null, name: String? = null) {
            val i = Intent(context, AutomationService::class.java).setAction(action)
            address?.let { i.putExtra(EXTRA_ADDRESS, it) }
            name?.let { i.putExtra(EXTRA_NAME, it) }
            ContextCompat.startForegroundService(context, i)
        }
    }
}
