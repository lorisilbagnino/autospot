package io.github.lorisilbagnino.autospot.hotspot

import android.content.Context
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.service.AutomationService
import io.github.lorisilbagnino.autospot.service.Phase

/** Accensione/spegnimento manuale (app e riquadro rapido), coordinato con l'automazione. */
object ManualHotspot {
    suspend fun set(context: Context, enable: Boolean): HotspotResult {
        val s = Graph.settings.current()
        if (AutomationService.isRunning) {
            if (!enable) {
                // In auto: spegnimento manuale = pausa dell'automazione fino alla prossima connessione
                AutomationService.send(context, AutomationService.ACTION_PAUSE)
                return HotspotResult.Ok("pausa automazione")
            }
            if (AutomationService.state.value.phase == Phase.PAUSED) {
                AutomationService.send(context, AutomationService.ACTION_RESUME)
                return HotspotResult.Ok("automazione ripresa")
            }
        }
        val r = HotspotController.setEnabled(context, enable, s.useAccessibilityFallback)
        when (r) {
            is HotspotResult.Ok -> Graph.log.success("Hotspot ${if (enable) "attivato" else "disattivato"} manualmente (${r.method})")
            is HotspotResult.Error -> Graph.log.error("Comando manuale non riuscito: ${r.message}")
        }
        if (r is HotspotResult.Ok && !enable) Graph.settings.setStartedByApp(false)
        return r
    }
}
