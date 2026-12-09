package io.github.lorisilbagnino.autospot.ui

import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import io.github.lorisilbagnino.autospot.R
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import android.graphics.Color
import androidx.activity.viewModels
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.lorisilbagnino.autospot.hotspot.HotspotController
import io.github.lorisilbagnino.autospot.ui.screens.DevicesScreen
import io.github.lorisilbagnino.autospot.ui.screens.FeedbackScreen
import io.github.lorisilbagnino.autospot.ui.screens.HomeScreen
import io.github.lorisilbagnino.autospot.ui.screens.LocationSettingsScreen
import io.github.lorisilbagnino.autospot.ui.screens.LogScreen
import io.github.lorisilbagnino.autospot.ui.screens.TripDetailScreen
import io.github.lorisilbagnino.autospot.ui.screens.TripsScreen
import io.github.lorisilbagnino.autospot.ui.screens.SettingsScreen
import io.github.lorisilbagnino.autospot.ui.screens.SetupScreen
import io.github.lorisilbagnino.autospot.ui.theme.AutospotTheme
import io.github.lorisilbagnino.autospot.ui.theme.isAppInDarkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    private val apReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = vm.refreshHotspot()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Aggiorna stato e permessi quando l'app è in primo piano (anche al ritorno dalle Impostazioni)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ContextCompat.registerReceiver(
                    this@MainActivity, apReceiver,
                    IntentFilter(HotspotController.ACTION_AP_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED
                )
                try {
                    while (true) {
                        vm.refresh()
                        delay(3_000)
                    }
                } finally {
                    runCatching { unregisterReceiver(apReceiver) }
                }
            }
        }

        setContent {
            val appSettings by vm.settings.collectAsStateWithLifecycle()
            val dark = isAppInDarkTheme(appSettings.themeMode)
            // Icone di barra di stato e navigazione coerenti con il tema scelto nell'app
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            AutospotTheme(accentColor = appSettings.accentColor, themeMode = appSettings.themeMode) {
                val onboarding by vm.onboardingDone.collectAsStateWithLifecycle()
                // Attende il caricamento delle preferenze per scegliere la schermata iniziale
                onboarding?.let { AppNavigation(vm, startOnSetup = !it) }
                    ?: Box(Modifier.fillMaxSize())
            }
        }
    }
}

private enum class Tab(val route: String, @StringRes val label: Int, val selected: ImageVector, val unselected: ImageVector) {
    HOME("home", R.string.tab_home, Icons.Rounded.Home, Icons.Outlined.Home),
    TRIPS("trips", R.string.loc_trips, Icons.Rounded.Route, Icons.Outlined.Route),
    DEVICES("devices", R.string.tab_devices, Icons.Rounded.Bluetooth, Icons.Outlined.Bluetooth),
    SETTINGS("settings", R.string.tab_settings, Icons.Rounded.Settings, Icons.Outlined.Settings),
}

@Composable
private fun AppNavigation(vm: MainViewModel, startOnSetup: Boolean) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = Tab.entries.any { it.route == route }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    fun goTab(tab: Tab) = nav.navigate(tab.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        val sel = route == tab.route
                        NavigationBarItem(
                            selected = sel,
                            onClick = { goTab(tab) },
                            icon = { Icon(if (sel) tab.selected else tab.unselected, null) },
                            label = { Text(stringResource(tab.label)) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = if (startOnSetup) "onboarding" else Tab.HOME.route,
            modifier = Modifier.padding(padding),
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
        ) {
            composable("onboarding") {
                SetupScreen(vm, firstRun = true, onDone = {
                    nav.navigate(Tab.HOME.route) { popUpTo("onboarding") { inclusive = true } }
                })
            }
            composable(Tab.HOME.route) {
                HomeScreen(
                    vm, snackbar,
                    onOpenLog = { nav.navigate("log") },
                    onOpenSetup = { nav.navigate("setup") },
                    onOpenDevices = { goTab(Tab.DEVICES) },
                    onOpenTrips = { goTab(Tab.TRIPS) },
                )
            }
            composable(Tab.DEVICES.route) { DevicesScreen(vm) }
            composable(Tab.SETTINGS.route) {
                SettingsScreen(
                    vm,
                    onOpenSetup = { nav.navigate("setup") },
                    onOpenLog = { nav.navigate("log") },
                    onOpenFeedback = { nav.navigate("feedback") },
                    onOpenLocations = { nav.navigate("locations") },
                )
            }
            composable("setup") { SetupScreen(vm, firstRun = false, onDone = { nav.popBackStack() }) }
            composable("feedback") { FeedbackScreen(vm, onBack = { nav.popBackStack() }) }
            composable("log") { LogScreen(vm, onBack = { nav.popBackStack() }) }
            composable("locations") {
                LocationSettingsScreen(vm, onBack = { nav.popBackStack() })
            }
            composable(Tab.TRIPS.route) {
                TripsScreen(
                    vm, onBack = null,
                    onOpenTrip = { id -> nav.navigate("trip/$id") },
                    onOpenSettings = { nav.navigate("locations") { launchSingleTop = true } },
                )
            }
            composable("trip/{id}") { entry ->
                val id = entry.arguments?.getString("id")?.toLongOrNull() ?: return@composable
                TripDetailScreen(vm, id, onBack = { nav.popBackStack() })
            }
        }
    }
}
