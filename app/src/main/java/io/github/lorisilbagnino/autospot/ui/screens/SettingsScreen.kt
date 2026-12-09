package io.github.lorisilbagnino.autospot.ui.screens

import io.github.lorisilbagnino.autospot.Graph
import androidx.compose.ui.res.stringResource
import io.github.lorisilbagnino.autospot.R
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
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Update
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
fun SettingsScreen(vm: MainViewModel, onOpenSetup: () -> Unit, onOpenLog: () -> Unit, onOpenFeedback: () -> Unit, onOpenLocations: () -> Unit) {
    val ctx = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val cs = MaterialTheme.colorScheme

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = { LargeTopAppBar(title = { Text(stringResource(R.string.tab_settings)) }, scrollBehavior = scroll) }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 32.dp)) {

            item { SectionHeader(stringResource(R.string.sec_on_connect)) }
            item {
                SettingsGroup {
                    SliderSetting(
                        title = stringResource(R.string.enable_delay),
                        summary = stringResource(R.string.enable_delay_desc),
                        icon = Icons.Rounded.Timer,
                        value = s.enableDelaySec, range = 0..60, step = 5,
                        format = ::formatSeconds,
                        onChange = { v -> vm.update { it.copy(enableDelaySec = v) } }
                    )
                    SliderSetting(
                        title = stringResource(R.string.retries),
                        summary = stringResource(R.string.retries_desc),
                        icon = Icons.Rounded.Replay,
                        value = s.retryCount, range = 0..10, step = 1,
                        format = { if (it == 0) Graph.str(R.string.none_m) else "$it" },
                        onChange = { v -> vm.update { it.copy(retryCount = v) } }
                    )
                    SliderSetting(
                        title = stringResource(R.string.retry_interval),
                        icon = Icons.Rounded.Autorenew,
                        value = s.retryIntervalSec, range = 2..30, step = 1,
                        format = { Graph.str(R.string.duration_sec, it) },
                        enabled = s.retryCount > 0,
                        onChange = { v -> vm.update { it.copy(retryIntervalSec = v) } }
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.sec_on_disconnect)) }
            item {
                SettingsGroup {
                    SwitchSetting(
                        title = stringResource(R.string.disable_hotspot),
                        summary = stringResource(R.string.disable_hotspot_desc),
                        icon = Icons.Rounded.LinkOff,
                        checked = s.disableOnDisconnect,
                        onChange = { v -> vm.update { it.copy(disableOnDisconnect = v) } }
                    )
                    ChoiceSliderSetting(
                        title = stringResource(R.string.disable_delay),
                        summary = stringResource(R.string.disable_delay_desc),
                        icon = Icons.Rounded.TimerOff,
                        value = s.disableDelaySec,
                        choices = listOf(0, 10, 30, 60, 120, 180, 300, 600, 900, 1200, 1800, 2700, 3600),
                        format = ::formatSeconds,
                        enabled = s.disableOnDisconnect,
                        onChange = { v -> vm.update { it.copy(disableDelaySec = v) } }
                    )
                    SwitchSetting(
                        title = stringResource(R.string.disable_with_clients),
                        summary = if (s.disableWithClients) stringResource(R.string.disable_with_clients_on)
                        else stringResource(R.string.disable_with_clients_off),
                        icon = Icons.Rounded.Devices,
                        checked = s.disableWithClients,
                        enabled = s.disableOnDisconnect,
                        onChange = { v -> vm.update { it.copy(disableWithClients = v) } }
                    )
                    SwitchSetting(
                        title = stringResource(R.string.only_by_app),
                        summary = stringResource(R.string.only_by_app_desc),
                        icon = Icons.Rounded.Shield,
                        checked = s.onlyDisableIfStartedByApp,
                        enabled = s.disableOnDisconnect,
                        onChange = { v -> vm.update { it.copy(onlyDisableIfStartedByApp = v) } }
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.sec_reliability)) }
            item {
                SettingsGroup {
                    SwitchSetting(
                        title = stringResource(R.string.keep_alive),
                        summary = stringResource(R.string.keep_alive_desc),
                        icon = Icons.Rounded.Wifi,
                        checked = s.watchdogEnabled,
                        onChange = { v -> vm.update { it.copy(watchdogEnabled = v) } }
                    )
                    SliderSetting(
                        title = stringResource(R.string.check_interval),
                        icon = Icons.Rounded.History,
                        value = s.watchdogIntervalSec, range = 10..120, step = 10,
                        format = { Graph.str(R.string.every_sec, it) },
                        enabled = s.watchdogEnabled,
                        onChange = { v -> vm.update { it.copy(watchdogIntervalSec = v) } }
                    )
                    SwitchSetting(
                        title = stringResource(R.string.use_accessibility),
                        summary = when {
                            !perms.accessibility -> stringResource(R.string.accessibility_off_desc)
                            else -> stringResource(R.string.accessibility_on_desc)
                        },
                        icon = Icons.Rounded.Accessibility,
                        checked = s.useAccessibilityFallback,
                        onChange = { v -> vm.update { it.copy(useAccessibilityFallback = v) } }
                    )
                    SwitchSetting(
                        title = stringResource(R.string.check_on_boot),
                        summary = stringResource(R.string.check_on_boot_desc),
                        icon = Icons.Rounded.RestartAlt,
                        checked = s.checkOnBoot,
                        onChange = { v -> vm.update { it.copy(checkOnBoot = v) } }
                    )
                    LinkSetting(
                        title = stringResource(R.string.battery_unrestricted),
                        summary = if (perms.battery) stringResource(R.string.battery_on) else stringResource(R.string.battery_off),
                        icon = Icons.Rounded.BatteryChargingFull,
                        onClick = { ctx.startSafely(SystemIntents.batteryOptimization(ctx), SystemIntents.appDetails(ctx)) },
                        trailing = { StatusIcon(perms.battery) }
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.loc_title)) }
            item {
                SettingsGroup {
                    LinkSetting(
                        title = stringResource(R.string.loc_title),
                        summary = stringResource(if (s.location.enabled) R.string.loc_summary_on else R.string.loc_summary_off),
                        icon = Icons.Rounded.LocationOn,
                        onClick = onOpenLocations,
                        trailing = if (s.location.enabled) { { StatusIcon(perms.locationOk) } } else null,
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.sec_notifications)) }
            item {
                SettingsGroup {
                    LinkSetting(
                        title = stringResource(R.string.sounds_vibration),
                        summary = stringResource(R.string.sounds_vibration_desc),
                        icon = Icons.Rounded.Vibration,
                        onClick = onOpenFeedback
                    )
                    SwitchSetting(
                        title = stringResource(R.string.notify_actions),
                        summary = stringResource(R.string.notify_actions_desc),
                        icon = Icons.Rounded.Notifications,
                        checked = s.notifyOnAction,
                        onChange = { v -> vm.update { it.copy(notifyOnAction = v) } }
                    )
                    SwitchSetting(
                        title = stringResource(R.string.notify_errors),
                        summary = stringResource(R.string.notify_errors_desc),
                        icon = Icons.Rounded.ErrorOutline,
                        checked = s.notifyOnError,
                        onChange = { v -> vm.update { it.copy(notifyOnError = v) } }
                    )
                    LinkSetting(
                        title = stringResource(R.string.system_notification_settings),
                        icon = Icons.Rounded.NotificationsActive,
                        onClick = { ctx.startSafely(SystemIntents.notificationSettings(ctx)) }
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.sec_appearance)) }
            item { AppearanceSettings(s) { transform -> vm.update(transform) } }

            item { SectionHeader(stringResource(R.string.sec_language)) }
            item { LanguageSettings() }

            item { SectionHeader(stringResource(R.string.sec_tools)) }
            item {
                SettingsGroup {
                    LinkSetting(
                        title = stringResource(R.string.permissions_setup),
                        summary = if (perms.allRecommendedOk) stringResource(R.string.all_set) else stringResource(R.string.some_missing),
                        icon = Icons.Rounded.Security,
                        onClick = onOpenSetup,
                        trailing = { StatusIcon(perms.allRecommendedOk) }
                    )
                    LinkSetting(title = stringResource(R.string.event_log), icon = Icons.Rounded.History, onClick = onOpenLog)
                    LinkSetting(
                        title = stringResource(R.string.system_hotspot_settings),
                        summary = stringResource(R.string.system_hotspot_settings_desc),
                        icon = Icons.Rounded.PowerSettingsNew,
                        onClick = { ctx.startSafely(SystemIntents.hotspotSettings(), SystemIntents.appDetails(ctx)) }
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.sec_about)) }
            item {
                SettingsGroup {
                    LinkSetting(
                        title = stringResource(R.string.app_name),
                        summary = stringResource(R.string.version, BuildConfigInfo.versionName(ctx)),
                        icon = Icons.Rounded.Info,
                        onClick = { ctx.startSafely(SystemIntents.appDetails(ctx)) }
                    )
                    // Nessun controllo dall'app (niente permesso INTERNET): la pagina delle release si apre nel browser
                    LinkSetting(
                        title = stringResource(R.string.check_updates),
                        summary = stringResource(R.string.check_updates_desc, BuildConfigInfo.versionName(ctx)),
                        icon = Icons.Rounded.SystemUpdate,
                        onClick = { ctx.startSafely(SystemIntents.web(AppLinks.RELEASES)) },
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }
                    )
                    LinkSetting(
                        title = stringResource(R.string.auto_updates),
                        summary = stringResource(R.string.auto_updates_desc),
                        icon = Icons.Rounded.Update,
                        onClick = { ctx.startSafely(SystemIntents.web(AppLinks.OBTAINIUM_ADD), SystemIntents.web(AppLinks.OBTAINIUM)) },
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }
                    )
                    LinkSetting(
                        title = stringResource(R.string.donate),
                        summary = stringResource(R.string.donate_desc),
                        icon = Icons.Rounded.Coffee,
                        onClick = { ctx.startSafely(SystemIntents.web(AppLinks.DONATE)) },
                        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }
                    )
                    LinkSetting(
                        title = stringResource(R.string.source_code),
                        summary = stringResource(R.string.source_code_desc, AppLinks.SOURCE.removePrefix("https://")),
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
        contentDescription = if (ok) stringResource(R.string.status_ok) else stringResource(R.string.status_todo),
        tint = if (ok) cs.primary else cs.error
    )
}
