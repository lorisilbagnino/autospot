package io.github.lorisilbagnino.autospot.bt

import io.github.lorisilbagnino.autospot.R
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.hotspot.HotspotController
import io.github.lorisilbagnino.autospot.service.AutomationService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Riceve gli eventi Bluetooth anche ad app chiusa. Questi broadcast (che richiedono BLUETOOTH_CONNECT)
 * sono esentati dai limiti di Android sull'avvio dei servizi in primo piano dal background.
 */
class BluetoothReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return

        if (action == BluetoothAdapter.ACTION_STATE_CHANGED) {
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
            if ((state == BluetoothAdapter.STATE_TURNING_OFF || state == BluetoothAdapter.STATE_OFF) && AutomationService.isRunning) {
                runCatching { AutomationService.send(context, AutomationService.ACTION_BT_OFF) }
            }
            return
        }

        val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        val connected: Boolean = when (action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> true
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            // I profili servono solo come conferma di connessione: una disconnessione del solo
            // profilo audio non significa che l'auto sia scollegata.
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
            BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED ->
                if (intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) == BluetoothProfile.STATE_CONNECTED) true else return
            else -> return
        }

        val pending = goAsync()
        scope.launch {
            try {
                val settings = Graph.settings.current()
                val address = device.address.uppercase()
                val name = BluetoothHelper.displayName(device)
                val watched = settings.automationEnabled && settings.matches(address)
                // Solo i dispositivi scelti (o tutti con "qualsiasi"): niente nomi di estranei nel registro
                if (watched) {
                    Graph.log.detail(
                        "Bluetooth: ${action.substringAfterLast('.')}" +
                            (if (action.endsWith("CONNECTION_STATE_CHANGED")) " (profile)" else "") +
                            " $name (${io.github.lorisilbagnino.autospot.data.Diagnostics.mask(address)})"
                    )
                }
                if (!watched) return@launch
                try {
                    AutomationService.send(
                        context,
                        if (connected) AutomationService.ACTION_CONNECTED else AutomationService.ACTION_DISCONNECTED,
                        address, name
                    )
                } catch (e: Exception) {
                    // Il sistema ha impedito l'avvio del servizio: agiamo direttamente.
                    Graph.log.warn(Graph.str(R.string.log_service_blocked, e.javaClass.simpleName))
                    if (connected && HotspotController.isEnabled(context) != true) {
                        val r = HotspotController.setEnabled(context, true, settings.useAccessibilityFallback)
                        Graph.log.add(
                            if (r is io.github.lorisilbagnino.autospot.hotspot.HotspotResult.Ok) io.github.lorisilbagnino.autospot.data.LogLevel.SUCCESS else io.github.lorisilbagnino.autospot.data.LogLevel.ERROR,
                            Graph.str(R.string.log_direct_enable, name, r.toString())
                        )
                        if (r is io.github.lorisilbagnino.autospot.hotspot.HotspotResult.Ok) Graph.settings.setStartedByApp(true)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
