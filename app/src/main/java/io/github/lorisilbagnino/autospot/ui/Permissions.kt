package io.github.lorisilbagnino.autospot.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import io.github.lorisilbagnino.autospot.Notifications
import io.github.lorisilbagnino.autospot.bt.BluetoothHelper
import io.github.lorisilbagnino.autospot.hotspot.HotspotAccessibilityService
import io.github.lorisilbagnino.autospot.hotspot.HotspotController
import io.github.lorisilbagnino.autospot.location.LocationSource

data class PermissionState(
    val bluetooth: Boolean = true,
    val writeSettings: Boolean = true,
    val notifications: Boolean = true,
    val battery: Boolean = true,
    val accessibility: Boolean = false,
    val accessibilityRunning: Boolean = false,
    val locationFine: Boolean = false,
    val locationCoarse: Boolean = false,
    val locationBackground: Boolean = false,
    val locationOn: Boolean = true,
) {
    /** Tutto pronto per registrare le posizioni anche con il telefono in tasca. */
    val locationOk get() = locationFine && locationBackground && locationOn

    /** Serve almeno un metodo per comandare l'hotspot: API diretta o accessibilità. */
    val hotspotControl get() = (writeSettings && HotspotController.directApiSupported) || accessibility
    val requiredOk get() = bluetooth && hotspotControl
    val allRecommendedOk get() = requiredOk && notifications && battery

    companion object {
        fun read(context: Context) = PermissionState(
            bluetooth = BluetoothHelper.hasPermission(context),
            writeSettings = HotspotController.hasWriteSettings(context),
            notifications = Notifications.canNotify(context),
            battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
            accessibility = HotspotAccessibilityService.isEnabledInSettings(context),
            accessibilityRunning = HotspotAccessibilityService.isRunning,
            locationFine = LocationSource.hasFine(context),
            locationCoarse = LocationSource.hasCoarse(context),
            locationBackground = LocationSource.hasBackground(context),
            locationOn = LocationSource.isLocationOn(context),
        )
    }
}

object SystemIntents {
    fun writeSettings(ctx: Context) =
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))

    @android.annotation.SuppressLint("BatteryLife")
    fun batteryOptimization(ctx: Context) =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))

    fun accessibility() = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    fun appDetails(ctx: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))

    fun notificationSettings(ctx: Context) =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)

    fun web(url: String) = Intent(Intent.ACTION_VIEW, Uri.parse(url))

    fun bluetoothSettings() = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)

    fun locationSettings() = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)

    fun hotspotSettings() = Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings")
}

fun Context.startSafely(intent: Intent, fallback: Intent? = null) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        fallback?.let { runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }
}
