package io.github.lorisilbagnino.autospot.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.R
import io.github.lorisilbagnino.autospot.data.TripMode
import io.github.lorisilbagnino.autospot.ui.MainViewModel
import io.github.lorisilbagnino.autospot.ui.SystemIntents
import io.github.lorisilbagnino.autospot.ui.startSafely
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationSettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val l = s.location
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var askBackground by rememberSaveable { mutableStateOf(false) }

    val version by Graph.trips.version.collectAsStateWithLifecycle()
    val usage by produceState(0L to 0, version) {
        value = withContext(Dispatchers.IO) { Graph.trips.sizeBytes() to Graph.trips.trips().size }
    }

    fun updateLoc(transform: (io.github.lorisilbagnino.autospot.data.LocationPrefs) -> io.github.lorisilbagnino.autospot.data.LocationPrefs) =
        vm.update { it.copy(location = transform(it.location)) }

    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refresh() }
    val foregroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        vm.refresh()
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            updateLoc { it.copy(enabled = true) }
            askBackground = true
        } else if (result.values.none { it }) {
            ctx.startSafely(SystemIntents.appDetails(ctx))
        }
    }

    fun requestForeground() = foregroundLauncher.launch(
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    )

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.loc_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                scrollBehavior = scroll,
            )
        }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).navigationBarsPadding(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                SettingsGroup {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                        IconBadge(Icons.Rounded.Shield)
                        Spacer(Modifier.width(16.dp))
                        Text(
                            stringResource(R.string.loc_privacy),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.loc_sec_recording)) }
            item {
                SettingsGroup {
                    SwitchSetting(
                        title = stringResource(R.string.loc_enable),
                        summary = stringResource(R.string.loc_enable_desc),
                        icon = Icons.Rounded.LocationOn,
                        checked = l.enabled,
                        onChange = { on ->
                            if (on && !perms.locationFine) requestForeground()
                            else {
                                updateLoc { it.copy(enabled = on) }
                                if (on && !perms.locationBackground) askBackground = true
                            }
                        }
                    )
                    if (l.enabled) {
                        LinkSetting(
                            title = stringResource(R.string.loc_perm_precise),
                            summary = stringResource(
                                if (perms.locationFine) R.string.loc_perm_precise_ok
                                else if (perms.locationCoarse) R.string.loc_perm_precise_coarse
                                else R.string.loc_perm_precise_missing
                            ),
                            icon = Icons.Rounded.GpsFixed,
                            onClick = { if (!perms.locationFine) requestForeground() else ctx.startSafely(SystemIntents.appDetails(ctx)) },
                            trailing = { StatusIcon(perms.locationFine) }
                        )
                        LinkSetting(
                            title = stringResource(R.string.loc_perm_background),
                            summary = stringResource(if (perms.locationBackground) R.string.loc_perm_background_ok else R.string.loc_perm_background_missing),
                            icon = Icons.Rounded.MyLocation,
                            onClick = {
                                if (!perms.locationFine) requestForeground()
                                else if (!perms.locationBackground) askBackground = true
                                else ctx.startSafely(SystemIntents.appDetails(ctx))
                            },
                            trailing = { StatusIcon(perms.locationBackground) }
                        )
                        if (!perms.locationOn) {
                            LinkSetting(
                                title = stringResource(R.string.loc_system_off),
                                summary = stringResource(R.string.loc_system_off_desc),
                                icon = Icons.Rounded.LocationOn,
                                onClick = { ctx.startSafely(SystemIntents.locationSettings()) },
                                trailing = { StatusIcon(false) }
                            )
                        }
                        val devices = s.targetDevices.map { s.targetNames[it] ?: it }
                        Text(
                            if (devices.isEmpty()) stringResource(R.string.loc_devices_none)
                            else stringResource(R.string.loc_devices, devices.joinToString()),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (devices.isEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 72.dp, end = 20.dp, top = 4.dp, bottom = 12.dp)
                        )
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.loc_sec_what)) }
            item {
                SettingsGroup {
                    SwitchSetting(
                        title = stringResource(R.string.loc_departure),
                        summary = stringResource(R.string.loc_departure_desc),
                        icon = Icons.Rounded.Flag,
                        checked = l.departure,
                        enabled = l.enabled,
                        onChange = { v -> updateLoc { it.copy(departure = v) } }
                    )
                    SwitchSetting(
                        title = stringResource(R.string.loc_parking),
                        summary = stringResource(R.string.loc_parking_desc),
                        icon = Icons.Rounded.LocalParking,
                        checked = l.parking,
                        enabled = l.enabled,
                        onChange = { v -> updateLoc { it.copy(parking = v) } }
                    )
                    ChoiceSliderSetting(
                        title = stringResource(R.string.loc_parking_confirm),
                        summary = stringResource(R.string.loc_parking_confirm_desc),
                        icon = Icons.Rounded.Timer,
                        value = l.parkingConfirmSec,
                        choices = listOf(30, 60, 120, 180, 300, 600, 900, 1200, 1800),
                        format = ::formatSeconds,
                        enabled = l.enabled,
                        onChange = { v -> updateLoc { it.copy(parkingConfirmSec = v) } }
                    )
                    SwitchSetting(
                        title = stringResource(R.string.loc_parking_notify),
                        summary = stringResource(R.string.loc_parking_notify_desc),
                        icon = Icons.Rounded.Notifications,
                        checked = l.parkingNotify,
                        enabled = l.enabled && l.parking,
                        onChange = { v -> updateLoc { it.copy(parkingNotify = v) } }
                    )
                    ChoiceSliderSetting(
                        title = stringResource(R.string.loc_trip),
                        summary = stringResource(tripModeDesc(l.tripMode)),
                        icon = Icons.Rounded.Route,
                        value = l.tripMode.ordinal,
                        choices = TripMode.entries.map { it.ordinal },
                        format = { Graph.str(tripModeName(TripMode.of(it))) },
                        enabled = l.enabled,
                        onChange = { v -> updateLoc { it.copy(tripMode = TripMode.of(v)) } }
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.loc_sec_storage)) }
            item {
                SettingsGroup {
                    // Solo informativo: i tragitti hanno una scheda dedicata nella barra in basso
                    androidx.compose.material3.ListItem(
                        colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                        leadingContent = { IconBadge(Icons.Rounded.Route) },
                        headlineContent = { Text(stringResource(R.string.loc_space_used)) },
                        supportingContent = { Text(stringResource(R.string.loc_usage, usage.second, formatBytes(usage.first))) },
                    )
                    ChoiceSliderSetting(
                        title = stringResource(R.string.loc_retention),
                        summary = stringResource(R.string.loc_retention_desc),
                        icon = Icons.Rounded.Today,
                        value = if (l.retentionDays == 0) Int.MAX_VALUE else l.retentionDays,
                        choices = listOf(7, 14, 30, 60, 90, 180, 365, 730, Int.MAX_VALUE),
                        format = { if (it == Int.MAX_VALUE) Graph.str(R.string.loc_forever) else Graph.str(R.string.loc_days, it) },
                        onChange = { v ->
                            updateLoc { it.copy(retentionDays = if (v == Int.MAX_VALUE) 0 else v) }
                            vm.applyLocationRetention()
                        }
                    )
                    ChoiceSliderSetting(
                        title = stringResource(R.string.loc_max_size),
                        summary = stringResource(R.string.loc_max_size_desc),
                        icon = Icons.Rounded.Storage,
                        value = if (l.maxMb == 0) Int.MAX_VALUE else l.maxMb,
                        choices = listOf(5, 10, 20, 50, 100, 200, 500, 1000, Int.MAX_VALUE),
                        format = { if (it == Int.MAX_VALUE) Graph.str(R.string.loc_unlimited) else Graph.str(R.string.loc_mb, it) },
                        onChange = { v ->
                            updateLoc { it.copy(maxMb = if (v == Int.MAX_VALUE) 0 else v) }
                            vm.applyLocationRetention()
                        }
                    )
                    SwitchSetting(
                        title = stringResource(R.string.loc_backup),
                        summary = stringResource(if (l.includeInBackup) R.string.loc_backup_on else R.string.loc_backup_off),
                        icon = Icons.Rounded.Backup,
                        checked = l.includeInBackup,
                        onChange = { v -> vm.setLocationBackup(v) }
                    )
                    LinkSetting(
                        title = stringResource(R.string.loc_delete_all),
                        summary = stringResource(R.string.loc_delete_all_desc),
                        icon = Icons.Rounded.DeleteForever,
                        onClick = { confirmDelete = true },
                        trailing = {},
                    )
                }
            }
        }
    }

    if (askBackground && !perms.locationBackground) {
        AlertDialog(
            onDismissRequest = { askBackground = false },
            icon = { Icon(Icons.Rounded.MyLocation, null) },
            title = { Text(stringResource(R.string.loc_background_title)) },
            text = { Text(stringResource(R.string.loc_background_text)) },
            confirmButton = {
                TextButton(onClick = {
                    askBackground = false
                    backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }) { Text(stringResource(R.string.loc_background_go)) }
            },
            dismissButton = { TextButton(onClick = { askBackground = false }) { Text(stringResource(R.string.loc_later)) } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.DeleteForever, null) },
            title = { Text(stringResource(R.string.loc_delete_all)) },
            text = { Text(stringResource(R.string.loc_delete_all_confirm)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.deleteAllTrips() }) { Text(stringResource(R.string.loc_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

fun tripModeName(m: TripMode) = when (m) {
    TripMode.OFF -> R.string.loc_trip_off
    TripMode.SAVER -> R.string.loc_trip_saver
    TripMode.BALANCED -> R.string.loc_trip_balanced
    TripMode.FULL -> R.string.loc_trip_full
}

private fun tripModeDesc(m: TripMode) = when (m) {
    TripMode.OFF -> R.string.loc_trip_off_desc
    TripMode.SAVER -> R.string.loc_trip_saver_desc
    TripMode.BALANCED -> R.string.loc_trip_balanced_desc
    TripMode.FULL -> R.string.loc_trip_full_desc
}

fun formatBytes(b: Long): String = when {
    b < 1024 * 1024 -> Graph.str(R.string.loc_kb, (b + 1023) / 1024)
    else -> Graph.str(R.string.loc_mb_dec, b / (1024.0 * 1024.0))
}
