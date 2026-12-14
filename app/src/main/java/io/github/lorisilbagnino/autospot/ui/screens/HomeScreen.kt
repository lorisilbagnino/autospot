package io.github.lorisilbagnino.autospot.ui.screens

import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.ui.startSafely
import androidx.compose.material.icons.rounded.LockOpen
import io.github.lorisilbagnino.autospot.data.LogLevel
import io.github.lorisilbagnino.autospot.location.MapLinks
import io.github.lorisilbagnino.autospot.location.Trip
import androidx.compose.runtime.produceState
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.res.stringResource
import io.github.lorisilbagnino.autospot.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.WifiTetheringOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lorisilbagnino.autospot.service.Phase
import io.github.lorisilbagnino.autospot.service.ServiceState
import io.github.lorisilbagnino.autospot.ui.MainViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: MainViewModel,
    snackbar: SnackbarHostState,
    onOpenLog: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenTrips: () -> Unit,
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val tripsVersion by Graph.trips.version.collectAsStateWithLifecycle()
    val smartLockHint by Graph.settings.smartLockHint.collectAsStateWithLifecycle(false)
    if (smartLockHint) SmartLockDialog(onClose = { never -> vm.dismissSmartLockHint(never) })
    val lastParking by produceState<Trip?>(null, tripsVersion, settings.location.enabled) {
        value = if (settings.location.enabled) withContext(Dispatchers.IO) { Graph.trips.lastParking() } else null
    }
    val hotspot by vm.hotspot.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val service by vm.service.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onOpenLog) { Icon(Icons.Rounded.History, stringResource(R.string.event_log)) }
                },
                scrollBehavior = scroll,
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!perms.requiredOk) {
                item { SetupBanner(onOpenSetup) }
            }
            item {
                HotspotHero(
                    on = hotspot == true,
                    unknown = hotspot == null,
                    busy = busy,
                    service = service,
                    onToggle = { vm.setHotspot(hotspot != true) }
                )
            }
            item {
                AutomationCard(
                    enabled = settings.automationEnabled,
                    onEnabledChange = { v -> vm.update { it.copy(automationEnabled = v) } },
                    service = service,
                    targetNames = when {
                        settings.anyDevice -> listOf(stringResource(R.string.any_bt_device))
                        else -> settings.targetDevices.map { settings.targetNames[it] ?: it }
                    },
                    onOpenDevices = onOpenDevices,
                )
            }
            if (settings.location.enabled) {
                item { ParkingCard(lastParking, onOpenTrips, onError = { vm.message(it) }) }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = 28.dp, end = 12.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.recent_activity), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    TextButton(onClick = onOpenLog) { Text(stringResource(R.string.see_all)) }
                }
            }
            item {
                SettingsGroup {
                    if (events.none { it.level != LogLevel.DEBUG }) {
                        Text(
                            stringResource(R.string.no_events_home),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    } else {
                        events.filter { it.level != LogLevel.DEBUG }.take(5).forEach { EventRow(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupBanner(onOpenSetup: () -> Unit) {
    Card(
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, null)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.setup_incomplete), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.setup_incomplete_text), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Button(
            onClick = onOpenSetup,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp).align(Alignment.End),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
        ) { Text(stringResource(R.string.configure)) }
    }
}

@Composable
private fun HotspotHero(on: Boolean, unknown: Boolean, busy: Boolean, service: ServiceState, onToggle: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val container by animateColorAsState(if (on) cs.primaryContainer else cs.surfaceContainerHigh, label = "container")
    val content by animateColorAsState(if (on) cs.onPrimaryContainer else cs.onSurface, label = "content")
    val circle by animateColorAsState(if (on) cs.primary else cs.surfaceContainerHighest, label = "circle")
    val circleIcon by animateColorAsState(if (on) cs.onPrimary else cs.onSurfaceVariant, label = "circleIcon")

    val pulse = rememberInfiniteTransition(label = "pulse")
    val scale by pulse.animateFloat(1f, 1.12f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "scale")

    Card(
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (on) {
                    Box(Modifier.size(132.dp).scale(scale).background(circle.copy(alpha = 0.18f), CircleShape))
                }
                Box(Modifier.size(112.dp).background(circle, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(
                        if (on) Icons.Rounded.WifiTethering else Icons.Rounded.WifiTetheringOff,
                        null, tint = circleIcon, modifier = Modifier.size(56.dp)
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                when {
                    unknown -> stringResource(R.string.hotspot_unknown)
                    on -> stringResource(R.string.hotspot_on)
                    else -> stringResource(R.string.hotspot_off)
                },
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                phaseText(service, on),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = content.copy(alpha = 0.8f)
            )
            Spacer(Modifier.height(24.dp))
            if (on) {
                FilledTonalButton(onClick = onToggle, enabled = !busy, modifier = Modifier.height(56.dp).width(200.dp)) {
                    ButtonContent(busy, stringResource(R.string.turn_off))
                }
            } else {
                Button(onClick = onToggle, enabled = !busy, modifier = Modifier.height(56.dp).width(200.dp)) {
                    ButtonContent(busy, stringResource(R.string.turn_on_now))
                }
            }
        }
    }
}

@Composable
private fun ButtonContent(busy: Boolean, label: String) {
    if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
    else Text(label, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun phaseText(service: ServiceState, on: Boolean): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(service.scheduledAt) {
        while (service.scheduledAt > 0) {
            now = System.currentTimeMillis(); delay(500)
        }
    }
    val remaining = ((service.scheduledAt - now) / 1000).coerceAtLeast(0).toInt()
    val devices = service.devices.values.joinToString()
    return when {
        !service.running -> if (on) stringResource(R.string.phase_manual) else stringResource(R.string.phase_waiting)
        service.phase == Phase.WAITING_ENABLE -> stringResource(R.string.phase_waiting_enable, devices, formatSeconds(remaining))
        service.phase == Phase.ENABLING -> stringResource(R.string.phase_enabling, devices)
        service.phase == Phase.WAITING_DISABLE -> stringResource(R.string.phase_waiting_disable, formatSeconds(remaining))
        service.phase == Phase.DISABLING -> stringResource(R.string.phase_disabling)
        service.phase == Phase.PAUSED -> stringResource(R.string.notif_paused, devices)
        service.phase == Phase.WAITING_UNLOCK -> stringResource(R.string.phase_unlock)
        service.phase == Phase.PARKING -> stringResource(R.string.phase_parking, formatSeconds(remaining))
        devices.isEmpty() -> stringResource(R.string.phase_checking)
        else -> stringResource(R.string.log_connected, devices)
    }
}

@Composable
private fun AutomationCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    service: ServiceState,
    targetNames: List<String>,
    onOpenDevices: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    SettingsGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { IconBadge(Icons.Rounded.DirectionsCar, cs.tertiaryContainer, cs.onTertiaryContainer) },
            headlineContent = { Text(stringResource(R.string.automation), style = MaterialTheme.typography.titleMedium) },
            supportingContent = { Text(if (enabled) stringResource(R.string.automation_on_desc) else stringResource(R.string.disabled)) },
            trailingContent = { Switch(checked = enabled, onCheckedChange = onEnabledChange) },
        )
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when {
                !enabled -> StatusPill(stringResource(R.string.pill_paused), cs.surfaceContainerHighest, cs.onSurfaceVariant, Icons.Rounded.PauseCircle)
                service.devices.isNotEmpty() -> StatusPill(stringResource(R.string.pill_connected), cs.primary, cs.onPrimary, Icons.Rounded.BluetoothConnected)
                service.phase == Phase.WAITING_DISABLE -> StatusPill(stringResource(R.string.pill_scheduled_off), cs.tertiaryContainer, cs.onTertiaryContainer, Icons.Rounded.Timer)
                else -> StatusPill(stringResource(R.string.pill_listening), cs.secondaryContainer, cs.onSecondaryContainer, Icons.Rounded.Bluetooth)
            }
        }
        LinkSetting(
            title = if (targetNames.isEmpty()) stringResource(R.string.choose_car) else targetNames.joinToString(),
            summary = if (targetNames.isEmpty()) stringResource(R.string.no_device_selected) else stringResource(R.string.trigger_devices),
            icon = Icons.Rounded.Bluetooth,
            onClick = onOpenDevices,
        )
    }
}

/** Ultimo parcheggio confermato, con il pulsante per aprirlo nell'app di mappe preferita. */
@Composable
fun ParkingCard(trip: Trip?, onOpenTrips: (() -> Unit)?, onError: (String) -> Unit) {
    val ctx = LocalContext.current
    SettingsGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { IconBadge(Icons.Rounded.LocalParking) },
            headlineContent = { Text(stringResource(R.string.loc_where_parked)) },
            supportingContent = {
                Text(
                    trip?.end?.let { end ->
                        listOfNotNull(
                            trip.deviceName,
                            formatDateTime(end.time),
                            end.accuracy?.let { stringResource(R.string.loc_accuracy, it.toInt()) },
                        ).joinToString(" · ")
                    } ?: stringResource(R.string.loc_no_parking)
                )
            },
        )
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
        ) {
            if (onOpenTrips != null) TextButton(onClick = onOpenTrips) { Text(stringResource(R.string.loc_trips)) }
            val end = trip?.end
            if (trip != null && end != null) {
                FilledTonalButton(onClick = {
                    if (!MapLinks.open(ctx, end, Graph.str(R.string.loc_my_car, trip.deviceName))) onError(Graph.str(R.string.loc_no_map_app))
                }) {
                    Icon(Icons.Rounded.Map, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.loc_open_in))
                }
            }
        }
    }
}

/**
 * Il telefono era bloccato con PIN quando l'auto si è collegata: l'hotspot ha dovuto aspettare lo
 * sblocco. Fino ad Android 15, se manca, propone "Modifica impostazioni di sistema" (il metodo diretto
 * funziona anche a telefono bloccato); altrimenti spiega cosa può fare Smart Lock (Sblocco esteso):
 * mantiene sbloccato il telefono già sbloccato, ma non lo sblocca.
 */
@Composable
private fun SmartLockDialog(onClose: (never: Boolean) -> Unit) {
    val ctx = LocalContext.current
    if (io.github.lorisilbagnino.autospot.hotspot.HotspotController.writeSettingsMissing(ctx)) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { onClose(false) },
            icon = { Icon(Icons.Rounded.LockOpen, null) },
            title = { Text(stringResource(R.string.smartlock_title)) },
            text = { Text(stringResource(R.string.locked_write_settings_text)) },
            confirmButton = {
                TextButton(onClick = {
                    onClose(false)
                    ctx.startSafely(io.github.lorisilbagnino.autospot.ui.SystemIntents.writeSettings(ctx))
                }) { Text(stringResource(R.string.grant)) }
            },
            dismissButton = {
                TextButton(onClick = { onClose(false) }) { Text(stringResource(R.string.loc_later)) }
            },
        )
        return
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { onClose(false) },
        icon = { Icon(Icons.Rounded.LockOpen, null) },
        title = { Text(stringResource(R.string.smartlock_title)) },
        text = { Text(stringResource(R.string.smartlock_text)) },
        confirmButton = {
            TextButton(onClick = {
                onClose(false)
                ctx.startSafely(android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
            }) { Text(stringResource(R.string.smartlock_open)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onClose(true) }) { Text(stringResource(R.string.smartlock_never)) }
                TextButton(onClick = { onClose(false) }) { Text(stringResource(R.string.loc_later)) }
            }
        },
    )
}
