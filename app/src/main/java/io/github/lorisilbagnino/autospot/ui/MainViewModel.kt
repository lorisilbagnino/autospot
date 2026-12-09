package io.github.lorisilbagnino.autospot.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.bt.BluetoothHelper
import io.github.lorisilbagnino.autospot.bt.BtDevice
import io.github.lorisilbagnino.autospot.data.AppSettings
import io.github.lorisilbagnino.autospot.hotspot.HotspotController
import io.github.lorisilbagnino.autospot.hotspot.HotspotResult
import io.github.lorisilbagnino.autospot.hotspot.ManualHotspot
import io.github.lorisilbagnino.autospot.service.AutomationService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()

    val settings: StateFlow<AppSettings> =
        Graph.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val onboardingDone: StateFlow<Boolean?> =
        Graph.settings.onboardingDone.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val events = Graph.log.events
    val service = AutomationService.state

    private val _hotspot = MutableStateFlow<Boolean?>(null)
    val hotspot = _hotspot.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _devices = MutableStateFlow<List<BtDevice>>(emptyList())
    val devices = _devices.asStateFlow()
    private val _permissions = MutableStateFlow(PermissionState.read(ctx))
    val permissions = _permissions.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    fun refresh() {
        _hotspot.value = HotspotController.isEnabled(ctx)
        _permissions.value = PermissionState.read(ctx)
        _devices.value = BluetoothHelper.bondedDevices(ctx)
    }

    fun refreshHotspot() {
        _hotspot.value = HotspotController.isEnabled(ctx)
    }

    fun setHotspot(enable: Boolean) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            val r = ManualHotspot.set(ctx, enable)
            if (r is HotspotResult.Error) _messages.tryEmit(r.message)
            _busy.value = false
            refresh()
        }
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            Graph.settings.update(transform)
            reevaluate()
        }
    }

    /** Sposta l'archivio delle posizioni dentro o fuori dai backup di Android. */
    fun setLocationBackup(include: Boolean) {
        viewModelScope.launch {
            Graph.settings.update { it.copy(location = it.location.copy(includeInBackup = include)) }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Graph.trips.setIncludedInBackup(include) }
        }
    }

    fun applyLocationRetention() {
        val l = settings.value.location
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { Graph.trips.applyRetention(l.retentionDays, l.maxMb) }
    }

    fun deleteAllTrips() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { Graph.trips.deleteAll() }
    }

    fun dismissSmartLockHint(never: Boolean) {
        viewModelScope.launch { Graph.settings.dismissSmartLockHint(never) }
    }

    fun message(text: String) {
        _messages.tryEmit(text)
    }

    fun setDeviceSelected(device: BtDevice, selected: Boolean) = update { s ->
        if (selected) s.copy(
            targetDevices = s.targetDevices + device.address,
            targetNames = s.targetNames + (device.address to device.name)
        ) else s.copy(
            targetDevices = s.targetDevices - device.address,
            targetNames = s.targetNames - device.address
        )
    }

    fun completeOnboarding() = viewModelScope.launch { Graph.settings.setOnboardingDone() }

    fun clearLog() = Graph.log.clear()

    /** Allinea il servizio alle nuove impostazioni (es. auto già collegata quando la si seleziona). */
    private suspend fun reevaluate() {
        val s = Graph.settings.current()
        if (AutomationService.isRunning) {
            AutomationService.send(ctx, AutomationService.ACTION_EVALUATE)
        } else if (s.automationEnabled && s.hasTargets && BluetoothHelper.connectedTargets(ctx, s).isNotEmpty()) {
            runCatching { AutomationService.send(ctx, AutomationService.ACTION_EVALUATE) }
        }
        _devices.value = BluetoothHelper.bondedDevices(ctx)
    }
}
