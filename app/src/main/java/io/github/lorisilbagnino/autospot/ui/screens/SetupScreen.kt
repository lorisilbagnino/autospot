package io.github.lorisilbagnino.autospot.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lorisilbagnino.autospot.ui.MainViewModel
import io.github.lorisilbagnino.autospot.ui.SystemIntents
import io.github.lorisilbagnino.autospot.ui.startSafely

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(vm: MainViewModel, firstRun: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val hotspot by vm.hotspot.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refresh() }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeTopAppBar(
                title = { Text(if (firstRun) "Benvenuto" else "Permessi") },
                navigationIcon = {
                    if (!firstRun) IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Indietro") }
                },
                scrollBehavior = scroll
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Autospot accende l'hotspot del telefono quando ti colleghi al Bluetooth dell'auto, così l'autoradio ha sempre Internet. Per funzionare in modo affidabile servono questi permessi.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
            item {
                StepCard(
                    number = 1, icon = Icons.Rounded.Bluetooth, required = true,
                    title = "Dispositivi nelle vicinanze",
                    text = "Per sapere quando l'auto si collega via Bluetooth.",
                    granted = perms.bluetooth,
                    onGrant = { permLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }
                )
            }
            item {
                StepCard(
                    number = 2, icon = Icons.Rounded.Accessibility, required = !perms.hotspotControl,
                    title = "Accessibilità",
                    text = "Metodo principale: l'app preme il riquadro \"Hotspot\" nelle Impostazioni rapide, come faresti tu. " +
                        "Aggiungi il riquadro Hotspot alla tendina se non c'è. " +
                        "Se Android lo indica come \"impostazione con limitazioni\", apri Info app › menu ⋮ › Consenti impostazioni con limitazioni.",
                    granted = perms.accessibility,
                    onGrant = { ctx.startSafely(SystemIntents.accessibility()) },
                    secondary = { TextButton(onClick = { ctx.startSafely(SystemIntents.appDetails(ctx)) }) { Text("Info app") } }
                )
            }
            item {
                StepCard(
                    number = 3, icon = Icons.Rounded.SettingsSuggest, required = false,
                    title = "Modifica impostazioni di sistema (facoltativo)",
                    text = "Metodo diretto e silenzioso, funziona anche a telefono bloccato. Su alcune versioni di Android o con alcuni operatori viene rifiutato: in quel caso si usa l'accessibilità.",
                    granted = perms.writeSettings,
                    onGrant = { ctx.startSafely(SystemIntents.writeSettings(ctx)) }
                )
            }
            item {
                StepCard(
                    number = 4, icon = Icons.Rounded.BatteryChargingFull, required = false,
                    title = "Batteria senza restrizioni",
                    text = "Evita che Android sospenda l'app: fondamentale per l'affidabilità in auto.",
                    granted = perms.battery,
                    onGrant = { ctx.startSafely(SystemIntents.batteryOptimization(ctx), SystemIntents.appDetails(ctx)) }
                )
            }
            item {
                StepCard(
                    number = 5, icon = Icons.Rounded.Notifications, required = false,
                    title = "Notifiche",
                    text = "Per mostrare lo stato mentre sei in auto e avvisarti in caso di problemi.",
                    granted = perms.notifications,
                    onGrant = {
                        if (android.os.Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else ctx.startSafely(SystemIntents.notificationSettings(ctx))
                    }
                )
            }
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text("Prova", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Verifica che l'app riesca ad accendere e spegnere l'hotspot su questo telefono.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(onClick = { vm.setHotspot(hotspot != true) }, enabled = !busy && perms.hotspotControl) {
                            Text(
                                when {
                                    busy -> "Attendere…"
                                    hotspot == true -> "Spegni hotspot"
                                    else -> "Accendi hotspot"
                                }
                            )
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        if (firstRun) vm.completeOnboarding()
                        onDone()
                    },
                    enabled = !firstRun || perms.requiredOk,
                    modifier = Modifier.fillMaxWidth().height(56.dp).padding(top = 4.dp)
                ) { Text(if (firstRun) "Continua" else "Fatto", style = MaterialTheme.typography.titleMedium) }
                if (firstRun && !perms.requiredOk) {
                    TextButton(
                        onClick = { vm.completeOnboarding(); onDone() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Configura più tardi") }
                }
            }
        }
    }
}

@Composable
private fun StepCard(
    number: Int,
    icon: ImageVector,
    title: String,
    text: String,
    granted: Boolean,
    required: Boolean,
    onGrant: () -> Unit,
    secondary: (@Composable () -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = if (granted) cs.surfaceContainer else cs.surfaceContainerHigh)
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (granted) IconBadge(Icons.Rounded.Check, cs.primary, cs.onPrimary)
                else IconBadge(icon, cs.secondaryContainer, cs.onSecondaryContainer)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("$number. $title", style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            granted -> "Concesso"
                            required -> "Obbligatorio"
                            else -> "Consigliato"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            granted -> cs.primary
                            required -> cs.error
                            else -> cs.tertiary
                        }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            if (!granted) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (required) Button(onClick = onGrant) { Text("Concedi") }
                    else OutlinedButton(onClick = onGrant) { Text("Concedi") }
                    secondary?.invoke()
                }
            }
        }
    }
}
