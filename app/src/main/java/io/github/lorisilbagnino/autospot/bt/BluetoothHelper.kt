package io.github.lorisilbagnino.autospot.bt

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import io.github.lorisilbagnino.autospot.data.AppSettings

enum class DeviceKind { CAR, HEADSET, SPEAKER, PHONE, COMPUTER, WATCH, OTHER }

data class BtDevice(
    val name: String,
    val address: String,
    val kind: DeviceKind,
    val connected: Boolean,
)

object BluetoothHelper {

    fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun isBluetoothOn(context: Context): Boolean =
        context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun bondedDevices(context: Context): List<BtDevice> {
        if (!hasPermission(context)) return emptyList()
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return try {
            adapter.bondedDevices.orEmpty().map { d ->
                BtDevice(
                    name = d.alias ?: d.name ?: d.address,
                    address = d.address.uppercase(),
                    kind = kindOf(d),
                    connected = isConnected(d),
                )
            }.sortedWith(compareByDescending<BtDevice> { it.kind == DeviceKind.CAR }.thenByDescending { it.connected }.thenBy { it.name.lowercase() })
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    /** Dispositivi monitorati attualmente connessi (richiede accesso a BluetoothDevice#isConnected). */
    fun connectedTargets(context: Context, settings: AppSettings): List<BtDevice> =
        bondedDevices(context).filter { it.connected && settings.matches(it.address) }

    /** BluetoothDevice#isConnected è un'API di sistema: la leggiamo via reflection. */
    fun isConnected(device: BluetoothDevice): Boolean = try {
        BluetoothDevice::class.java.getMethod("isConnected").invoke(device) as Boolean
    } catch (_: Throwable) {
        false
    }

    @SuppressLint("MissingPermission")
    fun displayName(device: BluetoothDevice): String = try {
        device.alias ?: device.name ?: device.address
    } catch (_: SecurityException) {
        device.address
    }

    @SuppressLint("MissingPermission")
    private fun kindOf(d: BluetoothDevice): DeviceKind {
        val c: BluetoothClass = try { d.bluetoothClass } catch (_: SecurityException) { null } ?: return DeviceKind.OTHER
        return when (c.deviceClass) {
            BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO, BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> DeviceKind.CAR
            BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET, BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES -> DeviceKind.HEADSET
            BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO, BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> DeviceKind.SPEAKER
            BluetoothClass.Device.WEARABLE_WRIST_WATCH -> DeviceKind.WATCH
            else -> when (c.majorDeviceClass) {
                BluetoothClass.Device.Major.PHONE -> DeviceKind.PHONE
                BluetoothClass.Device.Major.COMPUTER -> DeviceKind.COMPUTER
                BluetoothClass.Device.Major.WEARABLE -> DeviceKind.WATCH
                BluetoothClass.Device.Major.AUDIO_VIDEO -> DeviceKind.HEADSET
                else -> DeviceKind.OTHER
            }
        }
    }
}
