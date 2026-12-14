package io.github.lorisilbagnino.autospot.hotspot

import io.github.lorisilbagnino.autospot.R
import io.github.lorisilbagnino.autospot.Graph
import android.content.Context
import android.net.wifi.WifiManager
import android.provider.Settings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.util.concurrent.Executor

sealed interface HotspotResult {
    data class Ok(val method: String) : HotspotResult
    data class Error(val code: Int, val message: String) : HotspotResult
}

/**
 * Accende/spegne l'hotspot Wi‑Fi.
 *
 * Metodo principale: TetheringManager#startTethering (API di sistema). Android la consente alle app
 * normali che hanno il permesso "Modifica impostazioni di sistema" (WRITE_SETTINGS), purché
 * l'operatore non richieda una verifica di abilitazione (entitlement).
 *
 * Metodo alternativo: servizio di accessibilità che preme l'interruttore nelle Impostazioni.
 */
object HotspotController {

    private const val TETHERING_WIFI = 0
    const val ERR_NO_PERMISSION = 14
    const val ERR_TIMEOUT = -2
    const val ERR_REFLECTION = -3
    const val ERR_LOCKED = -6
    const val ERR_CLIENTS = -7

    /** Stati di WifiManager.WIFI_AP_STATE_* */
    const val AP_DISABLING = 10
    const val AP_DISABLED = 11
    const val AP_ENABLING = 12
    const val AP_ENABLED = 13
    const val AP_FAILED = 14
    const val ACTION_AP_STATE_CHANGED = "android.net.wifi.WIFI_AP_STATE_CHANGED"
    const val EXTRA_AP_STATE = "wifi_state"

    fun hasWriteSettings(context: Context) = Settings.System.canWrite(context)

    /**
     * Fino ad Android 15 startTethering è concesso alle app con "Modifica impostazioni di sistema".
     * Da Android 16 il servizio di tethering lo rifiuta comunque (errore 14): resta solo l'accessibilità.
     */
    val directApiSupported get() = android.os.Build.VERSION.SDK_INT <= 35

    /** Il metodo diretto potrebbe funzionare, ma manca il permesso. */
    fun writeSettingsMissing(context: Context) = directApiSupported && !hasWriteSettings(context)

    /**
     * Il sistema ha rifiutato il metodo diretto (es. Android 17 o verifica dell'operatore):
     * fino al riavvio dell'app si passa subito all'accessibilità.
     */
    @Volatile
    private var apiRejected = false

    /** Stato hotspot: [AP_ENABLED], [AP_DISABLED]… oppure null se non leggibile. */
    fun apState(context: Context): Int? = try {
        val wm = context.applicationContext.getSystemService(WifiManager::class.java)
        WifiManager::class.java.getMethod("getWifiApState").invoke(wm) as Int
    } catch (_: Throwable) {
        null
    }

    /** true/false se lo stato è noto, null se non leggibile. */
    fun isEnabled(context: Context): Boolean? = when (apState(context)) {
        null -> null
        AP_ENABLED, AP_ENABLING -> true
        else -> false
    }

    // ---------------------------------------------------------------------------------------
    // Accensione / spegnimento con API di sistema
    // ---------------------------------------------------------------------------------------

    suspend fun startViaApi(context: Context): HotspotResult = withContext(Dispatchers.Main) {
        try {
            val tm = context.applicationContext.getSystemService("tethering")
                ?: return@withContext HotspotResult.Error(ERR_REFLECTION, Graph.str(R.string.err_no_tethering_manager))
            val tmClass = Class.forName("android.net.TetheringManager")
            val reqClass = Class.forName("android.net.TetheringManager\$TetheringRequest")
            val builderClass = Class.forName("android.net.TetheringManager\$TetheringRequest\$Builder")
            val cbClass = Class.forName("android.net.TetheringManager\$StartTetheringCallback")

            val builder = builderClass.getConstructor(Int::class.javaPrimitiveType).newInstance(TETHERING_WIFI)
            val request = builderClass.getMethod("build").invoke(builder)

            val result = CompletableDeferred<HotspotResult>()
            val callback = Proxy.newProxyInstance(
                HotspotController::class.java.classLoader, arrayOf(cbClass)
            ) { proxy, method, args ->
                when (method.name) {
                    "onTetheringStarted" -> {
                        result.complete(HotspotResult.Ok(Graph.str(R.string.method_api))); null
                    }
                    "onTetheringFailed" -> {
                        val code = (args?.getOrNull(0) as? Int) ?: -1
                        result.complete(HotspotResult.Error(code, describeError(code))); null
                    }
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.getOrNull(0)
                    "toString" -> "AutoHotspotStartCallback"
                    else -> null
                }
            }
            val executor = Executor { it.run() }
            tmClass.getMethod("startTethering", reqClass, Executor::class.java, cbClass)
                .invoke(tm, request, executor, callback)

            withTimeoutOrNull(12_000) { result.await() }
                ?: HotspotResult.Error(ERR_TIMEOUT, Graph.str(R.string.err_timeout))
        } catch (e: InvocationTargetException) {
            HotspotResult.Error(ERR_REFLECTION, e.targetException?.toString() ?: e.toString())
        } catch (t: Throwable) {
            HotspotResult.Error(ERR_REFLECTION, t.toString())
        }
    }

    suspend fun stopViaApi(context: Context): HotspotResult = withContext(Dispatchers.Main) {
        try {
            val tm = context.applicationContext.getSystemService("tethering")
                ?: return@withContext HotspotResult.Error(ERR_REFLECTION, Graph.str(R.string.err_no_tethering_manager))
            Class.forName("android.net.TetheringManager")
                .getMethod("stopTethering", Int::class.javaPrimitiveType)
                .invoke(tm, TETHERING_WIFI)
            HotspotResult.Ok(Graph.str(R.string.method_api))
        } catch (e: InvocationTargetException) {
            HotspotResult.Error(ERR_REFLECTION, e.targetException?.toString() ?: e.toString())
        } catch (t: Throwable) {
            HotspotResult.Error(ERR_REFLECTION, t.toString())
        }
    }

    /** Attende che l'hotspot raggiunga lo stato desiderato. Se lo stato non è leggibile ritorna null. */
    suspend fun awaitState(context: Context, enabled: Boolean, timeoutMs: Long = 10_000): Boolean? {
        if (apState(context) == null) return null
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            val s = apState(context)
            if (enabled && s == AP_ENABLED) return true
            if (!enabled && s == AP_DISABLED) return true
            if (enabled && s == AP_FAILED) return false
            delay(400)
        }
        return false
    }

    // ---------------------------------------------------------------------------------------
    // Operazione completa: API + verifica + eventuale fallback accessibilità
    // ---------------------------------------------------------------------------------------

    /**
     * Imposta l'hotspot nello stato richiesto, verificando il risultato.
     * @param allowAccessibility usa il servizio di accessibilità se l'API fallisce.
     */
    suspend fun setEnabled(
        context: Context,
        enable: Boolean,
        allowAccessibility: Boolean,
        keepIfClients: Boolean = false,
    ): HotspotResult {
        // Per sapere se ci sono client serve leggere il riquadro: si passa subito dall'accessibilità
        if (!enable && keepIfClients && allowAccessibility && HotspotAccessibilityService.isRunning) {
            return accessibility(context, false, keepIfClients = true, apiError = null)
        }
        val useApi = !apiRejected || !allowAccessibility || !HotspotAccessibilityService.isRunning
        Graph.log.detail(
            "Hotspot ${if (enable) "ON" else "OFF"} requested · state=${apState(context)} · writeSettings=${hasWriteSettings(context)} · " +
                "accessibility=${if (!allowAccessibility) "disabled in settings" else if (HotspotAccessibilityService.isRunning) "running" else "not running"}"
        )
        val api = when {
            !useApi -> HotspotResult.Error(ERR_NO_PERMISSION, describeError(ERR_NO_PERMISSION))
            enable -> startViaApi(context)
            else -> stopViaApi(context)
        }
        Graph.log.detail(
            if (!useApi) "API: skipped (refused earlier in this session)"
            else "API: " + when (api) {
                is HotspotResult.Ok -> "accepted"
                is HotspotResult.Error -> "error ${api.code} (${api.message})"
            }
        )
        if (useApi && api is HotspotResult.Error && (api.code == ERR_NO_PERMISSION || api.code == 15)) apiRejected = true
        var error: HotspotResult.Error? = api as? HotspotResult.Error
        if (api is HotspotResult.Ok) {
            // stopTethering non segnala i rifiuti: attesa breve, poi si passa all'accessibilità
            val reached = awaitState(context, enable, if (enable) 10_000 else 3_000)
            Graph.log.detail("API: hotspot state after the request = ${apState(context)} (${reached ?: "not readable"})")
            when (reached) {
                true, null -> return api
                false -> error = HotspotResult.Error(-4, if (enable) Graph.str(R.string.err_not_turned_on) else Graph.str(R.string.err_not_turned_off))
            }
        }
        if (allowAccessibility && HotspotAccessibilityService.isRunning) {
            return accessibility(context, enable, keepIfClients = false, apiError = error)
        }
        Graph.log.detail("Accessibility: not available (${if (!allowAccessibility) "disabled in settings" else "service not running"})")
        return error ?: HotspotResult.Error(-1, Graph.str(R.string.error_unknown))
    }

    private suspend fun accessibility(context: Context, enable: Boolean, keepIfClients: Boolean, apiError: HotspotResult.Error?): HotspotResult =
            when (HotspotAccessibilityService.setHotspot(enable, keepIfClients)) {
                HotspotAccessibilityService.AccessibilityResult.OK -> {
                    awaitState(context, enable, 6_000)
                    HotspotResult.Ok(Graph.str(R.string.method_accessibility))
                }
                HotspotAccessibilityService.AccessibilityResult.LOCKED ->
                    HotspotResult.Error(ERR_LOCKED, Graph.str(R.string.err_locked))
                HotspotAccessibilityService.AccessibilityResult.CLIENTS_CONNECTED -> {
                    val n = HotspotAccessibilityService.lastClientCount
                    HotspotResult.Error(ERR_CLIENTS, Graph.plural(R.plurals.clients_still_connected, n, n))
                }
                else -> {
                    // Il servizio è già attivo: non ripetere "attiva l'accessibilità" dell'errore 14
                    val api = apiError?.let { if (it.code == ERR_NO_PERMISSION) Graph.str(R.string.err_api_refused) else it.message }
                    HotspotResult.Error(-5, api?.let { "$it; " }.orEmpty() + Graph.str(R.string.err_tile_not_found))
                }
            }

    fun describeError(code: Int): String = when (code) {
        0 -> Graph.str(R.string.tether_err_0)
        2 -> Graph.str(R.string.tether_err_2)
        3 -> Graph.str(R.string.tether_err_3)
        4 -> Graph.str(R.string.tether_err_4)
        5 -> Graph.str(R.string.tether_err_5)
        6, 7, 10 -> Graph.str(R.string.tether_err_iface)
        8, 9 -> Graph.str(R.string.tether_err_fwd)
        11 -> Graph.str(R.string.tether_err_11)
        12 -> Graph.str(R.string.tether_err_12)
        13 -> Graph.str(R.string.tether_err_13)
        ERR_NO_PERMISSION -> Graph.str(if (writeSettingsMissing(Graph.localeContext())) R.string.tether_err_14_perm else R.string.tether_err_14)
        15 -> Graph.str(R.string.tether_err_15)
        ERR_TIMEOUT -> Graph.str(R.string.err_timeout)
        else -> Graph.str(R.string.tether_err_other, code)
    }
}
