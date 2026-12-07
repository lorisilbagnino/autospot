package io.github.lorisilbagnino.autospot.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lorisilbagnino.autospot.AppLinks
import io.github.lorisilbagnino.autospot.BuildConfigInfo
import io.github.lorisilbagnino.autospot.ui.MainViewModel
import io.github.lorisilbagnino.autospot.ui.SystemIntents
import io.github.lorisilbagnino.autospot.ui.startSafely

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onOpenSetup: () -> Unit, onOpenLog: () -> Unit, onOpenFeedback: () -> Unit) {
    val ctx = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val cs = MaterialTheme.colorScheme

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = { LargeTopAppBar(title = { Text("Impostazioni") }, scrollBehavior = scroll) }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 32.dp)) {

            item { SectionHeader("Quando l'auto si collega") }
            item {
                SettingsGroup {
                    SliderSetting(
                        title = "Ritardo attivazione",
                        summary = "Attesa prima di accendere l'hotspot",
                        icon = Icons.Rounded.Timer,
                        value = s.enableDelaySec, range = 0..60, step = 5,
                        format = ::formatSeconds,
                        onChange = { v -> vm.update { it.copy(enableDelaySec = v) } }
                    )
                    SliderSetting(
                        title = "Tentativi aggiuntivi",
                        summary = "Se l'attivazione fallisce, riprova",
                        icon = Icons.Rounded.Replay,
                        value = s.retryCount, range = 0..10, step = 1,
                        format = { if (it == 0) "Nessuno" else "$it" },
                        onChange = { v -> vm.update { it.copy(retryCount = v) } }
                    )
                    SliderSetting(
                        title = "Intervallo tra i tentativi",
                        icon = Icons.Rounded.Autorenew,
                        value = s.retryIntervalSec, range = 2..30, step = 1,
                        format = { "$it s" },
                        enabled = s.retryCount > 0,
                        onChange = { v -> vm.update { it.copy(retryIntervalSec = v) } }
                    )
                }
            }

            item { SectionHeader("Quando l'auto si scollega") }
            item {
                SettingsGroup {
                    SwitchSetting(
                        title = "Spegni l'hotspot",
                        summary = "Disattiva l'hotspot quando l'auto si scollega",
                        icon = Icons.Rounded.LinkOff,
                        checked = s.disableOnDisconnect,
                        onChange = { v -> vm.update { it.copy(disableOnDisconnect = v) } }
                    )
                    ChoiceSliderSetting(
                        title = "Ritardo spegnimento",
                        summary = "Evita di spegnere l'hotspot per brevi soste o disconnessioni (es. riavvio dell'autoradio)",
                        icon = Icons.Rounded.TimerOff,
                        value = s.disableDelaySec,
                        choices = listOf(0, 10, 30, 60, 120, 180, 300, 600, 900, 1200, 1800, 2700, 3600),
                        format = ::formatSeconds,
                        enabled = s.disableOnDisconnect,
                        onChange = { v -> vm.update { it.copy(disableDelaySec = v) } }
                    )
                    SwitchSetting(
                        title = "Spegni anche con altri dispositivi connessi",
                        summary = if (s.disableWithClients) "L'hotspot si spegne comunque, anche se qualcuno lo sta usando"
                        else "Se tablet o altri telefoni sono ancora connessi, l'hotspot resta acceso (letto dal riquadro Hotspot, serve l'accessibilità)",
                        icon = Icons.Rounded.Devices,
                        checked = s.disableWithClients,
                        enabled = s.disableOnDisconnect,
                        onChange = { v -> vm.update { it.copy(disableWithClients = v) } }
                    )
                    SwitchSetting(
                        title = "Solo se acceso dall'app",
                        summary = "Non spegnere un hotspot che hai attivato tu manualmente",
                        icon = Icons.Rounded.Shield,
                        checked = s.onlyDisableIfStartedByApp,
                        enabled = s.disableOnDisconnect,
                        onChange = { v -> vm.update { it.copy(onlyDisableIfStartedByApp = v) } }
                    )
                }
            }

            item { SectionHeader("Affidabilità") }
            item {
                SettingsGroup {
                    SwitchSetting(
                        title = "Mantieni attivo",
                        summary = "Riaccende l'hotspot se si spegne mentre sei in auto (per spegnerlo usa l'app, il riquadro rapido o la notifica)",
                        icon = Icons.Rounded.Wifi,
                        checked = s.watchdogEnabled,
                        onChange = { v -> vm.update { it.copy(watchdogEnabled = v) } }
                    )
                    SliderSetting(
                        title = "Frequenza controllo",
                        icon = Icons.Rounded.History,
                        value = s.watchdogIntervalSec, range = 10..120, step = 10,
                        format = { "ogni $it s" },
                        enabled = s.watchdogEnabled,
                        onChange = { v -> vm.update { it.copy(watchdogIntervalSec = v) } }
                    )
                    SwitchSetting(
                        title = "Usa l'accessibilità",
                        summary = when {
                            !perms.accessibility -> "Servizio di accessibilità non attivo: tocca Permessi per abilitarlo"
                            else -> "Preme il riquadro Hotspot nelle Impostazioni rapide quando il metodo diretto non è consentito"
                        },
                        icon = Icons.Rounded.Accessibility,
                        checked = s.useAccessibilityFallback,
                        onChange = { v -> vm.update { it.copy(useAccessibilityFallback = v) } }
                    )
                    SwitchSetting(
                        title = "Controlla all'avvio del telefono",
                        summary = "Se l'auto è già collegata dopo un riavvio, attiva l'hotspot",
                        icon = Icons.Rounded.RestartAlt,
                        checked = s.checkOnBoot,
                        onChange = { v -> vm.update { it.copy(checkOnBoot = v) } }
                    )
                    LinkSetting(
                        title = "Batteria senza restrizioni",
                        summary = if (perms.battery) "Attivo: Android non bloccherà l'app" else "Consigliato: evita che Android blocchi l'app in background",
                        icon = Icons.Rounded.BatteryChargingFull,
                        onClick = { ctx.startSafely(SystemIntents.batteryOptimization(ctx), SystemIntents.appDetails(ctx)) },
                        trailing = { StatusIcon(perms.battery) }
                    )
                }
            }

            item { SectionHeader("Notifiche e avvisi") }
            item {
                SettingsGroup {
                    LinkSetting(
                        title = "Suoni e vibrazione",
                        summary = "Avvisi quando l'auto si collega o scollega e quando l'hotspot cambia stato",
                        icon = Icons.Rounded.Vibration,
                        onClick = onOpenFeedback
                    )
                    SwitchSetting(
                        title = "Attivazione e spegnimento",
                        summary = "Avvisa quando l'hotspot viene acceso o spento",
                        icon = Icons.Rounded.Notifications,
                        checked = s.notifyOnAction,
                        onChange = { v -> vm.update { it.copy(notifyOnAction = v) } }
                    )
                    SwitchSetting(
                        title = "Errori",
                        summary = "Avvisa se l'hotspot non può essere attivato",
                        icon = Icons.Rounded.ErrorOutline,
                        checked = s.notifyOnError,
                        onChange = { v -> vm.update { it.copy(notifyOnError = v) } }
                    )
                    LinkSetting(
                        title = "Impostazioni notifiche di sistema",
                        icon = Icons.Rounded.NotificationsActive,
                        onClick = { ctx.startSafely(SystemIntents.notificationSettings(ctx)) }
                    )
                }
            }

            item { SectionHeader("Aspetto") }
            item { AppearanceSettings(s) { transform -> vm.update(transform) } }

            item { SectionHeader("Strumenti") }
            item {
                SettingsGroup {
                    LinkSetting(
                        title = "Permessi e configurazione",
                        summary = if (perms.allRecommendedOk) "Tutto pronto" else "Alcuni permessi mancano",
                        icon = Icons.Rounded.Security,
                        onClick = onOpenSetup,
                        trailing = { StatusIcon(perms.allRecommendedOk) }
                    )
                    LinkSetting(title = "Registro eventi", icon = Icons.Rounded.History, onClick = onOpenLog)
                    LinkSetting(
                        title = "Impostazioni hotspot di sistema",
                        summary = "Nome rete, password, banda",
                        icon = Icons.Rounded.PowerSettingsNew,
                        onClick = { ctx.startSafely(SystemIntents.hotspotSettings(), SystemIntents.appDetails(ctx)) }
                    )
                }
            }

            item { SectionHeader("Informazioni") }
            item {
                SettingsGroup {
                    LinkSetting(
                        title = "Autospot",
                        summary = "Versione ${BuildConfigInfo.versionName(ctx)}",
                        icon = Icons.Rounded.Info,
                        onClick = { ctx.startSafely(SystemIntents.appDetails(ctx)) }
                    )
                    LinkSetting(
                        title = "Offrimi un caffè",
                        summary = "Autospot è gratuito e open source: se ti è utile, puoi sostenerlo su Ko-fi",
                        icon = Icons.Rounded.Coffee,
                        onClick = { ctx.startSafely(SystemIntents.web(AppLinks.DONATE)) },
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }
                    )
                    LinkSetting(
                        title = "Codice sorgente",
                        summary = "Licenza GPL-3.0 · ${AppLinks.SOURCE.removePrefix("https://")}",
                        icon = Icons.Rounded.Code,
                        onClick = { ctx.startSafely(SystemIntents.web(AppLinks.SOURCE)) },
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }
                    )
                }
            }
        }
    }
}

@Composable
fun StatusIcon(ok: Boolean) {
    val cs = MaterialTheme.colorScheme
    Icon(
        if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
        contentDescription = if (ok) "OK" else "Da configurare",
        tint = if (ok) cs.primary else cs.error
    )
}
