package io.github.lorisilbagnino.autospot.tile

import io.github.lorisilbagnino.autospot.Graph
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import io.github.lorisilbagnino.autospot.R
import io.github.lorisilbagnino.autospot.hotspot.HotspotController
import io.github.lorisilbagnino.autospot.hotspot.ManualHotspot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class HotspotTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var busy = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refresh()
    }

    override fun onStartListening() {
        ContextCompat.registerReceiver(this, receiver, IntentFilter(HotspotController.ACTION_AP_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        refresh()
    }

    override fun onStopListening() {
        runCatching { unregisterReceiver(receiver) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        if (busy) return
        val enable = HotspotController.isEnabled(this) != true
        busy = true
        qsTile?.apply { state = Tile.STATE_UNAVAILABLE; subtitle = Graph.str(if (enable) R.string.tile_turning_on else R.string.tile_turning_off); updateTile() }
        scope.launch {
            ManualHotspot.set(applicationContext, enable)
            busy = false
            refresh()
        }
    }

    private fun refresh() {
        if (busy) return
        val tile = qsTile ?: return
        val on = HotspotController.isEnabled(this) == true
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = Graph.str(R.string.tile_label)
        tile.subtitle = Graph.str(if (on) R.string.tile_state_on else R.string.tile_state_off)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_autospot)
        tile.updateTile()
    }
}
