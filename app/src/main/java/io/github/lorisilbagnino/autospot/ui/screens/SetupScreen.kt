package io.github.lorisilbagnino.autospot.ui.screens

import androidx.compose.ui.res.stringResource
import io.github.lorisilbagnino.autospot.R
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
                title = { Text(if (firstRun) stringResource(R.string.welcome) else stringResource(R.string.permissions)) },
                navigationIcon = {
                    if (!firstRun) IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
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
                    stringResource(R.string.setup_intro),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
            item {
                StepCard(
                    number = 1, icon = Icons.Rounded.Bluetooth, required = true,
                    title = stringResource(R.string.perm_nearby),
                    text = stringResource(R.string.perm_nearby_desc),
                    granted = perms.bluetooth,
                    onGrant = { permLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }
                )
            }
            item {
                StepCard(
                    number = 2, icon = Icons.Rounded.Accessibility, required = !perms.hotspotControl,
                    title = stringResource(R.string.perm_accessibility),
                    text = stringResource(R.string.perm_accessibility_desc),
                    granted = perms.accessibility,
                    onGrant = { ctx.startSafely(SystemIntents.accessibility()) },
                    secondary = { TextButton(onClick = { ctx.startSafely(SystemIntents.appDetails(ctx)) }) { Text(stringResource(R.string.app_info)) } }
                )
            }
            item {
                StepCard(
                    number = 3, icon = Icons.Rounded.SettingsSuggest, required = false,
                    title = stringResource(R.string.perm_write_settings),
                    text = stringResource(
                        if (io.github.lorisilbagnino.autospot.hotspot.HotspotController.directApiSupported) R.string.perm_write_settings_desc
                        else R.string.perm_write_settings_desc_unsupported
                    ),
                    // Da Android 16 il permesso non serve: la scheda resta solo come spiegazione
                    granted = perms.writeSettings || !io.github.lorisilbagnino.autospot.hotspot.HotspotController.directApiSupported,
                    grantedLabel = if (io.github.lorisilbagnino.autospot.hotspot.HotspotController.directApiSupported) null
                        else stringResource(R.string.not_needed),
                    onGrant = { ctx.startSafely(SystemIntents.writeSettings(ctx)) }
                )
            }
            item {
                StepCard(
                    number = 4, icon = Icons.Rounded.BatteryChargingFull, required = false,
                    title = stringResource(R.string.battery_unrestricted),
                    text = stringResource(R.string.perm_battery_desc),
                    granted = perms.battery,
                    onGrant = { ctx.startSafely(SystemIntents.batteryOptimization(ctx), SystemIntents.appDetails(ctx)) }
                )
            }
            item {
                StepCard(
                    number = 5, icon = Icons.Rounded.Notifications, required = false,
                    title = stringResource(R.string.perm_notifications),
                    text = stringResource(R.string.perm_notifications_desc),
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
                        Text(stringResource(R.string.test), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.test_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(onClick = { vm.setHotspot(hotspot != true) }, enabled = !busy && perms.hotspotControl) {
                            Text(
                                when {
                                    busy -> stringResource(R.string.please_wait)
                                    hotspot == true -> stringResource(R.string.action_turn_off_hotspot)
                                    else -> stringResource(R.string.turn_on_hotspot)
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
                ) { Text(if (firstRun) stringResource(R.string.continue_) else stringResource(R.string.done), style = MaterialTheme.typography.titleMedium) }
                if (firstRun && !perms.requiredOk) {
                    TextButton(
                        onClick = { vm.completeOnboarding(); onDone() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.setup_later)) }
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
    grantedLabel: String? = null,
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
                            granted -> grantedLabel ?: stringResource(R.string.granted)
                            required -> stringResource(R.string.required)
                            else -> stringResource(R.string.recommended)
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
                    if (required) Button(onClick = onGrant) { Text(stringResource(R.string.grant)) }
                    else OutlinedButton(onClick = onGrant) { Text(stringResource(R.string.grant)) }
                    secondary?.invoke()
                }
            }
        }
    }
}
