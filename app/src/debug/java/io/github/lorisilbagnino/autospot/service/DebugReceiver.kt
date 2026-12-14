package io.github.lorisilbagnino.autospot.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.feedback.AudioChannel
import io.github.lorisilbagnino.autospot.feedback.EventFeedback
import io.github.lorisilbagnino.autospot.feedback.FeedbackGlobal
import io.github.lorisilbagnino.autospot.feedback.FeedbackPlayer
import io.github.lorisilbagnino.autospot.hotspot.ManualHotspot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Comandi di test via adb (protetti dal permesso DUMP, che ha solo la shell):
 *   adb shell am broadcast -n io.github.lorisilbagnino.autospot/.service.DebugReceiver -a io.github.lorisilbagnino.autospot.debug.ON
 *   ... -a io.github.lorisilbagnino.autospot.debug.OFF
 *   ... -a io.github.lorisilbagnino.autospot.debug.CONNECT --es address AA:BB:CC:DD:EE:FF --es name Auto
 *   ... -a io.github.lorisilbagnino.autospot.debug.DISCONNECT --es address AA:BB:CC:DD:EE:FF
 */
class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            try {
                val address = intent.getStringExtra("address")?.uppercase()
                val name = intent.getStringExtra("name") ?: address
                Graph.log.info("[test] ${intent.action?.substringAfterLast('.')}")
                when (intent.action) {
                    "io.github.lorisilbagnino.autospot.debug.ON" -> ManualHotspot.set(context, true)
                    "io.github.lorisilbagnino.autospot.debug.OFF" -> ManualHotspot.set(context, false)
                    "io.github.lorisilbagnino.autospot.debug.CONNECT" -> AutomationService.send(context, AutomationService.ACTION_CONNECTED, address, name)
                    "io.github.lorisilbagnino.autospot.debug.FEEDBACK" -> {
                        // --es channel ALARM|MEDIA|NOTIFICATION --es sound up --ei minvol 60
                        val global = FeedbackGlobal(
                            volume = intent.getIntExtra("volume", 80),
                            channel = AudioChannel.valueOf(intent.getStringExtra("channel") ?: "NOTIFICATION"),
                            minVolumeEnabled = intent.hasExtra("minvol"),
                            minVolume = intent.getIntExtra("minvol", 50),
                        )
                        val cfg = EventFeedback(true, intent.getStringExtra("vib") ?: "double", intent.getStringExtra("sound") ?: "up")
                        FeedbackPlayer.play(context, cfg, global)
                    }
                    // Fa scattare subito l'attesa in corso: --es timer enable|disable
                    "io.github.lorisilbagnino.autospot.debug.FIRE_TIMER" -> context.startService(
                        Intent(context, AutomationService::class.java)
                            .setAction("io.github.lorisilbagnino.autospot.action.TIMER")
                            .putExtra("timer", intent.getStringExtra("timer") ?: "disable")
                    )
                    // Posizioni: --ez enabled true --ei confirm 30 --es mode OFF|SAVER|BALANCED|FULL; --ez dump true
                    "io.github.lorisilbagnino.autospot.debug.LOC" -> {
                        if (intent.hasExtra("enabled")) Graph.settings.update { s ->
                            s.copy(location = s.location.copy(
                                enabled = intent.getBooleanExtra("enabled", true),
                                parkingConfirmSec = intent.getIntExtra("confirm", s.location.parkingConfirmSec),
                                tripMode = intent.getStringExtra("mode")?.let { io.github.lorisilbagnino.autospot.data.TripMode.valueOf(it) } ?: s.location.tripMode,
                            ))
                        }
                        if (intent.getBooleanExtra("dump", false)) {
                            kotlinx.coroutines.withContext(Dispatchers.IO) {
                                Graph.trips.trips().take(3).forEach { t ->
                                    android.util.Log.i("AutospotLoc", "$t size=${Graph.trips.sizeBytes()}")
                                }
                            }
                        }
                    }
                    // Solo API diretta (niente accessibilità): --ez enable true|false
                    "io.github.lorisilbagnino.autospot.debug.API" -> {
                        val en = intent.getBooleanExtra("enable", true)
                        val hc = io.github.lorisilbagnino.autospot.hotspot.HotspotController
                        val r = if (en) hc.startViaApi(context) else hc.stopViaApi(context)
                        val reached = if (r is io.github.lorisilbagnino.autospot.hotspot.HotspotResult.Ok) hc.awaitState(context, en, 10_000) else null
                        android.util.Log.i("AutospotApi", "enable=$en result=$r reached=$reached state=${hc.apState(context)} writeSettings=${hc.hasWriteSettings(context)}")
                    }
                    "io.github.lorisilbagnino.autospot.debug.SMARTLOCK_HINT" -> Graph.settings.setSmartLockHint()
                    "io.github.lorisilbagnino.autospot.debug.DISCONNECT" -> AutomationService.send(context, AutomationService.ACTION_DISCONNECTED, address, name)
                }
            } catch (e: Exception) {
                Graph.log.error("[test] ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }
}
