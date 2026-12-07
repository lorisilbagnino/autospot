package io.github.lorisilbagnino.autospot.ui.screens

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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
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
import androidx.compose.ui.graphics.Color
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
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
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
                title = { Text("Autospot") },
                actions = {
                    IconButton(onClick = onOpenLog) { Icon(Icons.Rounded.History, "Registro eventi") }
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
                        settings.anyDevice -> listOf("Qualsiasi dispositivo Bluetooth")
                        else -> settings.targetDevices.map { settings.targetNames[it] ?: it }
                    },
                    onOpenDevices = onOpenDevices,
                )
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = 28.dp, end = 12.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Attività recente", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    TextButton(onClick = onOpenLog) { Text("Vedi tutto") }
                }
            }
            item {
                SettingsGroup {
                    if (events.isEmpty()) {
                        Text(
                            "Nessun evento. Quando ti colleghi all'auto vedrai qui cosa succede.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    } else {
                        events.take(5).forEach { EventRow(it) }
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
                Text("Configurazione incompleta", style = MaterialTheme.typography.titleMedium)
                Text("Servono alcuni permessi per attivare l'hotspot in automatico.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Button(
            onClick = onOpenSetup,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp).align(Alignment.End),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
        ) { Text("Configura") }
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
                    unknown -> "Stato hotspot sconosciuto"
                    on -> "Hotspot attivo"
                    else -> "Hotspot spento"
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
                    ButtonContent(busy, "Spegni")
                }
            } else {
                Button(onClick = onToggle, enabled = !busy, modifier = Modifier.height(56.dp).width(200.dp)) {
                    ButtonContent(busy, "Attiva ora")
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
        !service.running -> if (on) "Attivato manualmente o da un'altra app" else "In attesa della connessione all'auto"
        service.phase == Phase.WAITING_ENABLE -> "Collegato a $devices · attivazione tra ${formatSeconds(remaining)}"
        service.phase == Phase.ENABLING -> "Collegato a $devices · attivazione in corso…"
        service.phase == Phase.WAITING_DISABLE -> "Auto scollegata · spegnimento tra ${formatSeconds(remaining)}"
        service.phase == Phase.DISABLING -> "Spegnimento in corso…"
        service.phase == Phase.PAUSED -> "Collegato a $devices · automazione in pausa"
        service.phase == Phase.WAITING_UNLOCK -> "Sblocca il telefono per completare l'operazione"
        devices.isEmpty() -> "Verifica della connessione…"
        else -> "Collegato a $devices"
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
            headlineContent = { Text("Automazione", style = MaterialTheme.typography.titleMedium) },
            supportingContent = { Text(if (enabled) "Attiva l'hotspot quando ti colleghi all'auto" else "Disattivata") },
            trailingContent = { Switch(checked = enabled, onCheckedChange = onEnabledChange) },
        )
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when {
                !enabled -> StatusPill("In pausa", cs.surfaceContainerHighest, cs.onSurfaceVariant, Icons.Rounded.PauseCircle)
                service.devices.isNotEmpty() -> StatusPill("Collegato", cs.primary, cs.onPrimary, Icons.Rounded.BluetoothConnected)
                service.phase == Phase.WAITING_DISABLE -> StatusPill("Spegnimento programmato", cs.tertiaryContainer, cs.onTertiaryContainer, Icons.Rounded.Timer)
                else -> StatusPill("In ascolto", cs.secondaryContainer, cs.onSecondaryContainer, Icons.Rounded.Bluetooth)
            }
        }
        LinkSetting(
            title = if (targetNames.isEmpty()) "Scegli la tua auto" else targetNames.joinToString(),
            summary = if (targetNames.isEmpty()) "Nessun dispositivo selezionato" else "Dispositivi che attivano l'hotspot",
            icon = Icons.Rounded.Bluetooth,
            onClick = onOpenDevices,
        )
    }
}
