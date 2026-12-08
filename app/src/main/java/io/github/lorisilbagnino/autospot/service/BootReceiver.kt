package io.github.lorisilbagnino.autospot.service

import io.github.lorisilbagnino.autospot.R
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.bt.BluetoothHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Dopo il riavvio (o un aggiornamento dell'app) controlla se l'auto è già collegata. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val s = Graph.settings.current()
                if (!s.automationEnabled || !s.checkOnBoot || !s.hasTargets) return@launch
                val targets = BluetoothHelper.connectedTargets(context, s)
                if (targets.isNotEmpty()) {
                    Graph.log.info(Graph.str(R.string.log_boot_connected, targets.joinToString { it.name }))
                    runCatching { AutomationService.send(context, AutomationService.ACTION_EVALUATE) }
                        .onFailure { Graph.log.error(Graph.str(R.string.log_boot_failed, it.toString())) }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
