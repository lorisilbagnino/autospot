package io.github.lorisilbagnino.autospot.ui.screens

import androidx.compose.ui.res.stringResource
import io.github.lorisilbagnino.autospot.R
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lorisilbagnino.autospot.bt.BtDevice
import io.github.lorisilbagnino.autospot.bt.DeviceKind
import io.github.lorisilbagnino.autospot.ui.MainViewModel
import io.github.lorisilbagnino.autospot.ui.SystemIntents
import io.github.lorisilbagnino.autospot.ui.startSafely

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val devices by vm.devices.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refresh() }
    val cs = MaterialTheme.colorScheme

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.tab_devices)) },
                actions = { IconButton(onClick = vm::refresh) { Icon(Icons.Rounded.Refresh, stringResource(R.string.refresh)) } },
                scrollBehavior = scroll
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.devices_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp)
                )
            }
            if (!perms.bluetooth) {
                item {
                    Card(
                        Modifier.padding(16.dp).fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = cs.secondaryContainer)
                    ) {
                        Column(Modifier.padding(20.dp)) {
                            IconBadge(Icons.Rounded.BluetoothDisabled, cs.surface, cs.onSurface)
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.bt_access_needed), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.bt_access_needed_text), style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }) { Text(stringResource(R.string.allow)) }
                        }
                    }
                }
                return@LazyColumn
            }
            item {
                Spacer(Modifier.height(8.dp))
                SettingsGroup {
                    SwitchSetting(
                        title = stringResource(R.string.any_device),
                        summary = stringResource(R.string.any_device_desc),
                        icon = Icons.Rounded.Bluetooth,
                        checked = settings.anyDevice,
                        onChange = { v -> vm.update { it.copy(anyDevice = v) } }
                    )
                }
            }
            item { SectionHeader(stringResource(R.string.paired_devices)) }
            item {
                SettingsGroup {
                    if (devices.isEmpty()) {
                        Text(
                            stringResource(R.string.no_paired),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                    devices.forEachIndexed { i, d ->
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = cs.outlineVariant.copy(alpha = 0.4f))
                        DeviceRow(
                            device = d,
                            selected = settings.anyDevice || settings.targetDevices.contains(d.address),
                            enabled = !settings.anyDevice,
                            onSelected = { vm.setDeviceSelected(d, it) }
                        )
                    }
                }
            }
            val orphan = settings.targetDevices.filter { addr -> devices.none { it.address == addr } }
            if (orphan.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.selected_not_paired)) }
                item {
                    SettingsGroup {
                        orphan.forEach { addr ->
                            val name = settings.targetNames[addr] ?: addr
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = { IconBadge(Icons.Rounded.DevicesOther) },
                                headlineContent = { Text(name) },
                                supportingContent = { Text(addr) },
                                trailingContent = {
                                    IconButton(onClick = { vm.setDeviceSelected(BtDevice(name, addr, DeviceKind.OTHER, false), false) }) {
                                        Icon(Icons.Rounded.Delete, stringResource(R.string.remove))
                                    }
                                }
                            )
                        }
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = { ctx.startSafely(SystemIntents.bluetoothSettings()) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp).fillMaxWidth()
                ) { Text(stringResource(R.string.open_bt_settings)) }
            }
        }
    }
}

@Composable
private fun DeviceRow(device: BtDevice, selected: Boolean, enabled: Boolean, onSelected: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val isCar = device.kind == DeviceKind.CAR
    ListItem(
        modifier = Modifier.clickable(enabled = enabled) { onSelected(!selected) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            if (selected) IconBadge(device.kind.icon(), cs.primary, cs.onPrimary)
            else IconBadge(device.kind.icon(), if (isCar) cs.tertiaryContainer else cs.secondaryContainer, if (isCar) cs.onTertiaryContainer else cs.onSecondaryContainer)
        },
        headlineContent = { Text(device.name) },
        supportingContent = {
            val kind = stringResource(device.kind.label())
            Text(
                if (device.connected) stringResource(R.string.connected_kind, kind) else kind,
                color = if (device.connected) cs.primary else cs.onSurfaceVariant
            )
        },
        trailingContent = { Checkbox(checked = selected, onCheckedChange = onSelected, enabled = enabled) }
    )
}

private fun DeviceKind.icon(): ImageVector = when (this) {
    DeviceKind.CAR -> Icons.Rounded.DirectionsCar
    DeviceKind.HEADSET -> Icons.Rounded.Headphones
    DeviceKind.SPEAKER -> Icons.Rounded.Speaker
    DeviceKind.PHONE -> Icons.Rounded.Smartphone
    DeviceKind.COMPUTER -> Icons.Rounded.Computer
    DeviceKind.WATCH -> Icons.Rounded.Watch
    DeviceKind.OTHER -> Icons.Rounded.Bluetooth
}

private fun DeviceKind.label(): Int = when (this) {
    DeviceKind.CAR -> R.string.kind_car
    DeviceKind.HEADSET -> R.string.kind_audio
    DeviceKind.SPEAKER -> R.string.kind_speaker
    DeviceKind.PHONE -> R.string.kind_phone
    DeviceKind.COMPUTER -> R.string.kind_computer
    DeviceKind.WATCH -> R.string.kind_watch
    DeviceKind.OTHER -> R.string.kind_other
}
