package io.github.lorisilbagnino.autospot.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Posizione tramite il LocationManager di Android: niente Google Play Services (app per F-Droid),
 * niente rete da parte dell'app.
 */
object LocationSource {

    fun hasFine(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasCoarse(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackground(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun isLocationOn(ctx: Context) = ctx.getSystemService(LocationManager::class.java)?.isLocationEnabled == true

    private fun manager(ctx: Context) = ctx.getSystemService(LocationManager::class.java)

    /** Provider utilizzabili, dal più preciso. */
    private fun providers(lm: LocationManager) =
        listOf(LocationManager.GPS_PROVIDER, LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.hasProvider(it) && lm.isProviderEnabled(it) }.getOrDefault(false) }

    /**
     * Provider per il tragitto: quello combinato (usa il GPS quando c'è cielo libero e ripiega su
     * Wi‑Fi/rete in garage e gallerie), altrimenti il GPS.
     */
    fun trackingProvider(ctx: Context): String? {
        val p = providers(manager(ctx) ?: return null)
        return p.firstOrNull { it == LocationManager.FUSED_PROVIDER } ?: p.firstOrNull { it == LocationManager.GPS_PROVIDER } ?: p.firstOrNull()
    }

    fun ageMs(l: Location) = (SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000

    private fun usable(l: Location) = !l.isMock && l.hasAccuracy()

    /** Ultima posizione nota più precisa, non più vecchia di [maxAgeMs]. */
    fun lastKnown(ctx: Context, maxAgeMs: Long): Location? {
        if (!hasFine(ctx) && !hasCoarse(ctx)) return null
        val lm = manager(ctx) ?: return null
        return providers(lm)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { usable(it) && ageMs(it) <= maxAgeMs }
            .minByOrNull { it.accuracy }
    }

    /**
     * Miglior posizione entro [timeoutMs]: si ferma appena la precisione scende sotto [goodAccuracyM].
     * Parte dall'ultima posizione nota se recente ([maxLastKnownAgeMs]).
     */
    suspend fun bestFix(ctx: Context, timeoutMs: Long, goodAccuracyM: Float, maxLastKnownAgeMs: Long): Location? =
        withContext(Dispatchers.Main) {
            if (!hasFine(ctx) && !hasCoarse(ctx)) return@withContext null
            val lm = manager(ctx) ?: return@withContext null
            var best = lastKnown(ctx, maxLastKnownAgeMs)
            if (best != null && best.accuracy <= goodAccuracyM) return@withContext best
            val done = CompletableDeferred<Unit>()
            val listener = LocationListener { l ->
                if (!usable(l)) return@LocationListener
                val b = best
                if (b == null || l.accuracy <= b.accuracy) best = l
                if (l.accuracy <= goodAccuracyM) done.complete(Unit)
            }
            val request = LocationRequest.Builder(1_000).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()
            val executor = ContextCompat.getMainExecutor(ctx)
            try {
                providers(lm).filter { it != LocationManager.NETWORK_PROVIDER }.ifEmpty { providers(lm) }.forEach { p ->
                    runCatching { lm.requestLocationUpdates(p, request, executor, listener) }
                }
                withTimeoutOrNull(timeoutMs) { done.await() }
            } finally {
                runCatching { lm.removeUpdates(listener) }
            }
            best
        }
}
