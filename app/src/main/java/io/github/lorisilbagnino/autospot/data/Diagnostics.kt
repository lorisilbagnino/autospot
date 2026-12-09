package io.github.lorisilbagnino.autospot.data

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import io.github.lorisilbagnino.autospot.BuildConfigInfo
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.hotspot.HotspotAccessibilityService
import io.github.lorisilbagnino.autospot.hotspot.HotspotController
import io.github.lorisilbagnino.autospot.location.LocationSource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Informazioni per la diagnosi: righe tecniche del registro e intestazione del log condiviso. */
object Diagnostics {

    /** Indirizzo Bluetooth abbreviato (ultimi due byte): basta a distinguere i dispositivi in un log condiviso. */
    fun mask(address: String?): String = address?.takeLast(5)?.let { "…$it" } ?: "?"

    /** Es. "screen on, locked (secure)". */
    fun phoneState(ctx: Context): String {
        val pm = ctx.getSystemService(PowerManager::class.java)
        val km = ctx.getSystemService(KeyguardManager::class.java)
        val screen = if (pm?.isInteractive == true) "screen on" else "screen off"
        val lock = when {
            km == null -> "lock ?"
            !km.isKeyguardLocked -> "unlocked"
            km.isDeviceLocked -> "locked (secure)"
            else -> "locked (no PIN needed: Smart Lock/swipe)"
        }
        val power = if (pm?.isPowerSaveMode == true) ", battery saver" else ""
        return "$screen, $lock$power"
    }

    /** Intestazione del log condiviso: telefono, versione, permessi e impostazioni principali (niente posizioni). */
    fun header(ctx: Context, s: AppSettings): String = buildString {
        appendLine("Autospot ${BuildConfigInfo.versionName(ctx)}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
        appendLine("Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), build ${Build.DISPLAY}")
        appendLine("Language: ${Locale.getDefault().toLanguageTag()}")
        appendLine(
            "Permissions: writeSettings=${HotspotController.hasWriteSettings(ctx)}, " +
                "accessibility=${HotspotAccessibilityService.isEnabledInSettings(ctx)} (running=${HotspotAccessibilityService.isRunning}), " +
                "batteryUnrestricted=${ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)}, " +
                "location=${LocationSource.hasFine(ctx)}/${LocationSource.hasBackground(ctx)}"
        )
        appendLine(
            "Settings: automation=${s.automationEnabled}, devices=${if (s.anyDevice) "any" else s.targetDevices.size}, " +
                "enableDelay=${s.enableDelaySec}s, retries=${s.retryCount}x${s.retryIntervalSec}s, " +
                "disableOnDisconnect=${s.disableOnDisconnect} (${s.disableDelaySec}s), keepAlive=${s.watchdogEnabled}, " +
                "accessibilityFallback=${s.useAccessibilityFallback}, locations=${s.location.enabled}"
        )
        appendLine("Phone now: ${phoneState(ctx)}, hotspot=${HotspotController.isEnabled(ctx)}")
        appendLine()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)
        Graph.log.events.value.asReversed().forEach { e ->
            appendLine("${fmt.format(Date(e.time))} ${e.level.name.first()} ${e.message}")
        }
    }
}
