<p align="center"><img src="fastlane/metadata/android/en-US/images/icon.png" width="112" alt="Autospot"></p>

<h1 align="center">Autospot</h1>

<p align="center">
Turns on your phone's hotspot when you connect to your car's Bluetooth, and off when you leave.
</p>

<p align="center">
<a href="https://github.com/lorisilbagnino/autospot/releases/latest"><img src="https://img.shields.io/github/v/release/lorisilbagnino/autospot" alt="Release"></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue" alt="GPL-3.0"></a>
<a href="TRANSLATING.md"><img src="https://img.shields.io/badge/translations-welcome-brightgreen" alt="Translations welcome"></a>
<a href="https://ko-fi.com/lorisilbagnino"><img src="https://img.shields.io/badge/Ko--fi-Buy%20me%20a%20coffee-FF5E5B?logo=ko-fi&logoColor=white" alt="Ko-fi"></a>
</p>

Made for Android head units without a SIM: the phone becomes their Internet connection, and you never have to remember to turn on the hotspot again.

<p align="center">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_home.png" width="24%" alt="Home">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_devices.png" width="24%" alt="Devices">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4_appearance.png" width="24%" alt="Appearance">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6_alert.png" width="24%" alt="Alerts">
</p>

## Features

- Choose which Bluetooth devices turn on the hotspot (or any device)
- Activation delay, retries and verification of the real hotspot state
- Turn off on disconnect with a delay of up to 60 minutes; optionally keep it on while other devices are still connected
- "Keep alive": turns the hotspot back on if it switches off while you are in the car
- Works with the phone locked and in Doze (exact alarms), retries on unlock when needed
- Customizable sounds and vibrations for connect, disconnect (a reminder not to leave your phone in the car) and hotspot state, with selectable audio channel and guaranteed minimum volume
- **Car locations** (optional, off by default): parking spot, departure and the whole trip (four precision levels), Trips tab, "Open in…" your maps app, GPX export, storage limits by time and size
- Quick Settings tile, countdown notification, detailed event log with "Share log" for bug reports
- Material 3: dynamic colors, light/dark theme, accent color with shades
- English and Italian, with per-app language selection; [more languages welcome](TRANSLATING.md)
- No ads, no tracking, no Internet permission: car locations stay on the phone and are excluded from Android backups unless you enable it

## Install

- **GitHub**: download the APK from [Releases](https://github.com/lorisilbagnino/autospot/releases/latest), or add `https://github.com/lorisilbagnino/autospot` to [Obtainium](https://github.com/ImranR98/Obtainium) to get updates automatically.
- **F-Droid**: planned. F-Droid only accepts projects maintained for at least 3 months, so Autospot will be submitted again in spring 2027.

Requires Android 12 or later. The **Hotspot** tile must be present in Quick Settings.

## How it turns on the hotspot

Android has no public API for apps to enable the hotspot. Autospot uses, in order:

1. **System API** `TetheringManager#startTethering`, allowed for apps holding *Modify system settings* (rejected on Android 16/17 or when the carrier requires an entitlement check);
2. **Accessibility service**: opens Quick Settings and taps the *Hotspot* tile, or the switch in the Hotspot settings page. It only reads the screen during this operation and only in System UI / Settings. Reading the tile also tells how many devices are connected to the hotspot.

The tile is recognized by its name in many variants and languages ("Hotspot", "Personal hotspot", "Mobile Hotspot", "Router Wi-Fi", "Punto de acceso"…). If your phone uses a name Autospot doesn't know, please [open an issue](https://github.com/lorisilbagnino/autospot/issues) with a screenshot of your Quick Settings.

**Locked phone**: some phones (e.g. Xiaomi/HyperOS) don't allow the Hotspot tile on the lock screen. Up to Android 15, granting *Modify system settings* lets Autospot use the system API, which works with the phone locked. On Android 16+ only the tile works, so Autospot waits until you unlock the phone. **Smart Lock** (Extend Unlock) with your car as a trusted device only *keeps* an already unlocked phone unlocked (it can't unlock a locked one): in that case Autospot dismisses the lock screen (no PIN is needed), turns on the hotspot and locks the phone again.

## Translate

Autospot in your language? You only need a GitHub account and a browser: see **[TRANSLATING.md](TRANSLATING.md)**. New languages show up automatically in the app's language picker.

## Build

Requirements: JDK 17+ and the Android SDK (platform 35).

```bash
./gradlew assembleDebug      # development APK, includes the adb test commands
./gradlew assembleRelease    # signed only if keystore.properties exists
```

`keystore.properties` (not in the repository):

```properties
storeFile=/path/to/autospot-release.jks
storePassword=...
keyAlias=autospot
keyPassword=...
```

Release builds are [reproducible](https://f-droid.org/docs/Reproducible_Builds/): building a tag gives the same APK as the signed release, apart from the signature. Releases are tagged `vX.Y.Z` and the APK is named `autospot-X.Y.Z.apk`.

### Test commands (debug build only)

```bash
P=io.github.lorisilbagnino.autospot
adb shell am broadcast -n $P/.service.DebugReceiver -a $P.debug.ON           # turn the hotspot on
adb shell am broadcast -n $P/.service.DebugReceiver -a $P.debug.OFF
adb shell am broadcast -n $P/.service.DebugReceiver -a $P.debug.CONNECT --es address AA:BB:CC:DD:EE:FF --es name Car
adb shell am broadcast -n $P/.service.DebugReceiver -a $P.debug.DISCONNECT --es address AA:BB:CC:DD:EE:FF
adb shell am broadcast -n $P/.service.DebugReceiver -a $P.debug.FIRE_TIMER --es timer disable   # skip the delay
adb shell am broadcast -n $P/.service.DebugReceiver -a $P.debug.FEEDBACK --es channel MEDIA --es sound up --ei minvol 60
```

## Project structure

| Component | Role |
|---|---|
| `bt/BluetoothReceiver` | ACL/A2DP/HFP events, even when the app is closed |
| `service/AutomationService` | Foreground service during the car session: delays (AlarmManager), retries, watchdog, unlock handling |
| `hotspot/HotspotController` | Tethering API + fallback |
| `hotspot/HotspotAccessibilityService` | Quick Settings tile / Settings page, connected-device count |
| `feedback/` | Synthesized or system sounds, vibrations, audio channel and volume |
| `ui/` | Jetpack Compose, Material 3, palette generator from the accent color |

## License

[GPL-3.0-or-later](LICENSE). You can use, study, modify and redistribute Autospot; modified versions you distribute must stay open source under the same license.

If you find it useful: [☕ Ko-fi](https://ko-fi.com/lorisilbagnino)

---

### Italiano

Autospot accende l'hotspot del telefono quando ti colleghi al Bluetooth dell'auto e lo spegne quando scendi. L'app è disponibile in italiano e in inglese, con la lingua selezionabile nelle impostazioni. Scarica l'APK dalle [Release](https://github.com/lorisilbagnino/autospot/releases/latest). Vuoi tradurla in un'altra lingua? Leggi [TRANSLATING.md](TRANSLATING.md).
