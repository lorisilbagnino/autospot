<p align="center"><img src="fastlane/metadata/android/it-IT/images/icon.png" width="112" alt="Autospot"></p>

<h1 align="center">Autospot</h1>

<p align="center">
Accende l'hotspot del telefono quando ti colleghi al Bluetooth dell'auto, e lo spegne quando scendi.<br>
<i>Turns on your phone's hotspot when you connect to your car's Bluetooth, and off when you leave.</i>
</p>

<p align="center">
<a href="https://ko-fi.com/lorisilbagnino"><img src="https://img.shields.io/badge/Ko--fi-Offrimi%20un%20caff%C3%A8-FF5E5B?logo=ko-fi&logoColor=white" alt="Ko-fi"></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/licenza-GPL--3.0-blue" alt="GPL-3.0"></a>
</p>

Pensata per le autoradio Android che non hanno una SIM: il telefono fa da ponte verso Internet senza dover ricordare di attivare l'hotspot a ogni viaggio.

## Funzioni

- Dispositivi Bluetooth che attivano l'hotspot a scelta (o qualsiasi dispositivo)
- Ritardo di attivazione, tentativi multipli, verifica dello stato reale
- Spegnimento alla disconnessione con ritardo fino a 60 minuti
- "Mantieni attivo": riaccende l'hotspot se si spegne mentre sei in auto
- Funziona a telefono bloccato e in Doze (allarmi esatti di sistema), riprova allo sblocco se serve
- Suoni e vibrazioni personalizzabili per collegamento, scollegamento (promemoria per il telefono) e hotspot
- Riquadro Impostazioni rapide, notifica con conto alla rovescia, registro eventi
- Material 3: colori dinamici, tema chiaro/scuro, colore d'accento con sfumature
- Nessuna pubblicità, nessun tracciamento, nessun permesso Internet

## Come accende l'hotspot

Android non ha un'API pubblica per l'hotspot. Autospot usa, in ordine:

1. **API di sistema** `TetheringManager#startTethering`, concessa alle app con il permesso *Modifica impostazioni di sistema* (rifiutata su Android 16/17 o se l'operatore richiede una verifica);
2. **Servizio di accessibilità**: apre le Impostazioni rapide e preme il riquadro *Hotspot* (deve essere presente nella tendina); in alternativa la pagina Hotspot delle Impostazioni. Legge lo schermo solo durante l'operazione e solo in System UI / Impostazioni.

## Compilare

Requisiti: JDK 17+ e Android SDK (platform 35).

```bash
./gradlew assembleDebug      # APK di sviluppo, include i comandi di test adb
./gradlew assembleRelease    # firmato solo se esiste keystore.properties
```

`keystore.properties` (escluso dal repository):

```properties
storeFile=/percorso/autospot-release.jks
storePassword=...
keyAlias=autospot
keyPassword=...
```

### Comandi di test (solo build debug)

```bash
P=io.github.lorisilbagnino.autospot
adb shell am broadcast -n $P/.service.DebugReceiver -a $P.debug.ON          # accende l'hotspot
adb shell am broadcast -n $P/.service.DebugReceiver -a $P.debug.OFF
adb shell am broadcast -n $P/.service.DebugReceiver -a $P.debug.CONNECT --es address AA:BB:CC:DD:EE:FF --es name Auto
adb shell am broadcast -n $P/.service.DebugReceiver -a $P.debug.DISCONNECT --es address AA:BB:CC:DD:EE:FF
```

## Struttura

| Componente | Ruolo |
|---|---|
| `bt/BluetoothReceiver` | Eventi ACL/A2DP/HFP anche ad app chiusa |
| `service/AutomationService` | Servizio in primo piano durante la sessione in auto: ritardi (AlarmManager), tentativi, watchdog, sblocco |
| `hotspot/HotspotController` | API di tethering + fallback |
| `hotspot/HotspotAccessibilityService` | Riquadro Impostazioni rapide / pagina Impostazioni |
| `feedback/` | Vibrazioni e suoni sintetizzati o di sistema |
| `ui/` | Jetpack Compose, Material 3, generatore di palette da colore d'accento |

## Licenza

[GPL-3.0-or-later](LICENSE). Puoi usare, studiare, modificare e ridistribuire Autospot; le versioni modificate distribuite devono restare open source con la stessa licenza.

Se l'app ti è utile: [☕ Ko-fi](https://ko-fi.com/lorisilbagnino)
