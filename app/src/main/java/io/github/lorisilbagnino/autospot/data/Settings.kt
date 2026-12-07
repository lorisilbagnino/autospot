package io.github.lorisilbagnino.autospot.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.lorisilbagnino.autospot.feedback.AudioChannel
import io.github.lorisilbagnino.autospot.feedback.EventFeedback
import io.github.lorisilbagnino.autospot.feedback.FeedbackEvent
import io.github.lorisilbagnino.autospot.feedback.FeedbackGlobal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class AppSettings(
    /** Interruttore generale dell'automazione. */
    val automationEnabled: Boolean = true,
    /** Se true qualunque dispositivo Bluetooth attiva l'hotspot. */
    val anyDevice: Boolean = false,
    /** Indirizzi MAC dei dispositivi (auto) che attivano l'hotspot. */
    val targetDevices: Set<String> = emptySet(),
    /** Nomi memorizzati dei dispositivi scelti (per mostrarli anche se non più associati). */
    val targetNames: Map<String, String> = emptyMap(),

    val enableDelaySec: Int = 0,
    val retryCount: Int = 3,
    val retryIntervalSec: Int = 5,

    val disableOnDisconnect: Boolean = true,
    val disableDelaySec: Int = 30,
    val onlyDisableIfStartedByApp: Boolean = true,
    /** Spegne l'hotspot anche se altri dispositivi vi sono ancora connessi. */
    val disableWithClients: Boolean = false,

    val watchdogEnabled: Boolean = true,
    val watchdogIntervalSec: Int = 30,
    val useAccessibilityFallback: Boolean = true,
    val checkOnBoot: Boolean = true,

    val notifyOnAction: Boolean = true,
    val notifyOnError: Boolean = true,

    /** Colore d'accento ARGB; 0 = colori dinamici dallo sfondo (Material You). */
    val accentColor: Int = 0,
    /** 0 = segue il sistema, 1 = chiaro, 2 = scuro. */
    val themeMode: Int = 0,

    /** Suoni e vibrazioni per evento. */
    val feedback: Map<FeedbackEvent, EventFeedback> = FeedbackEvent.entries.associateWith { EventFeedback.default(it) },
    val feedbackGlobal: FeedbackGlobal = FeedbackGlobal(),
) {
    fun feedbackFor(event: FeedbackEvent): EventFeedback = feedback[event] ?: EventFeedback.default(event)

    fun matches(address: String?): Boolean =
        anyDevice || (address != null && targetDevices.contains(address.uppercase()))

    val hasTargets: Boolean get() = anyDevice || targetDevices.isNotEmpty()
}

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object K {
        val automationEnabled = booleanPreferencesKey("automation_enabled")
        val anyDevice = booleanPreferencesKey("any_device")
        val targetDevices = stringSetPreferencesKey("target_devices")
        val targetNames = stringSetPreferencesKey("target_names") // "MAC\tNome"
        val enableDelay = intPreferencesKey("enable_delay")
        val retryCount = intPreferencesKey("retry_count")
        val retryInterval = intPreferencesKey("retry_interval")
        val disableOnDisconnect = booleanPreferencesKey("disable_on_disconnect")
        val disableDelay = intPreferencesKey("disable_delay")
        val onlyIfStartedByApp = booleanPreferencesKey("only_if_started_by_app")
        val disableWithClients = booleanPreferencesKey("disable_with_clients")
        val watchdog = booleanPreferencesKey("watchdog")
        val watchdogInterval = intPreferencesKey("watchdog_interval")
        val accessibilityFallback = booleanPreferencesKey("accessibility_fallback")
        val checkOnBoot = booleanPreferencesKey("check_on_boot")
        val notifyOnAction = booleanPreferencesKey("notify_on_action")
        val notifyOnError = booleanPreferencesKey("notify_on_error")
        val accentColor = intPreferencesKey("accent_color")
        val themeMode = intPreferencesKey("theme_mode")
        val fbVolume = intPreferencesKey("fb_volume")
        val fbBypassSilent = booleanPreferencesKey("fb_bypass_silent")
        val fbChannel = stringPreferencesKey("fb_channel")
        val fbMinVolumeEnabled = booleanPreferencesKey("fb_min_volume_enabled")
        val fbMinVolume = intPreferencesKey("fb_min_volume")
        val fbOnlyImmediate = booleanPreferencesKey("fb_only_immediate")
        fun fb(event: FeedbackEvent) = stringPreferencesKey("fb_${event.key}")

        // Stato di runtime
        val startedByApp = booleanPreferencesKey("state_started_by_app")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val lastDevice = stringPreferencesKey("state_last_device")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }

    val onboardingDone: Flow<Boolean> = context.dataStore.data.map { it[K.onboardingDone] ?: false }

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p ->
            val s = transform(p.toSettings())
            p[K.automationEnabled] = s.automationEnabled
            p[K.anyDevice] = s.anyDevice
            p[K.targetDevices] = s.targetDevices.map { it.uppercase() }.toSet()
            p[K.targetNames] = s.targetNames.map { (mac, name) -> "${mac.uppercase()}\t$name" }.toSet()
            p[K.enableDelay] = s.enableDelaySec
            p[K.retryCount] = s.retryCount
            p[K.retryInterval] = s.retryIntervalSec
            p[K.disableOnDisconnect] = s.disableOnDisconnect
            p[K.disableDelay] = s.disableDelaySec
            p[K.onlyIfStartedByApp] = s.onlyDisableIfStartedByApp
            p[K.disableWithClients] = s.disableWithClients
            p[K.watchdog] = s.watchdogEnabled
            p[K.watchdogInterval] = s.watchdogIntervalSec
            p[K.accessibilityFallback] = s.useAccessibilityFallback
            p[K.checkOnBoot] = s.checkOnBoot
            p[K.notifyOnAction] = s.notifyOnAction
            p[K.notifyOnError] = s.notifyOnError
            p[K.accentColor] = s.accentColor
            p[K.themeMode] = s.themeMode
            p[K.fbVolume] = s.feedbackGlobal.volume
            p[K.fbChannel] = s.feedbackGlobal.channel.name
            p[K.fbMinVolumeEnabled] = s.feedbackGlobal.minVolumeEnabled
            p[K.fbMinVolume] = s.feedbackGlobal.minVolume
            p[K.fbOnlyImmediate] = s.feedbackGlobal.hotspotOnlyImmediate
            FeedbackEvent.entries.forEach { e -> p[K.fb(e)] = s.feedbackFor(e).encode() }
        }
    }

    suspend fun setOnboardingDone() {
        context.dataStore.edit { it[K.onboardingDone] = true }
    }

    suspend fun startedByApp(): Boolean = context.dataStore.data.first()[K.startedByApp] ?: false

    suspend fun setStartedByApp(value: Boolean) {
        context.dataStore.edit { it[K.startedByApp] = value }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            automationEnabled = this[K.automationEnabled] ?: d.automationEnabled,
            anyDevice = this[K.anyDevice] ?: d.anyDevice,
            targetDevices = this[K.targetDevices] ?: d.targetDevices,
            targetNames = (this[K.targetNames] ?: emptySet()).mapNotNull {
                val i = it.indexOf('\t')
                if (i > 0) it.substring(0, i) to it.substring(i + 1) else null
            }.toMap(),
            enableDelaySec = this[K.enableDelay] ?: d.enableDelaySec,
            retryCount = this[K.retryCount] ?: d.retryCount,
            retryIntervalSec = this[K.retryInterval] ?: d.retryIntervalSec,
            disableOnDisconnect = this[K.disableOnDisconnect] ?: d.disableOnDisconnect,
            disableDelaySec = this[K.disableDelay] ?: d.disableDelaySec,
            onlyDisableIfStartedByApp = this[K.onlyIfStartedByApp] ?: d.onlyDisableIfStartedByApp,
            disableWithClients = this[K.disableWithClients] ?: d.disableWithClients,
            watchdogEnabled = this[K.watchdog] ?: d.watchdogEnabled,
            watchdogIntervalSec = this[K.watchdogInterval] ?: d.watchdogIntervalSec,
            useAccessibilityFallback = this[K.accessibilityFallback] ?: d.useAccessibilityFallback,
            checkOnBoot = this[K.checkOnBoot] ?: d.checkOnBoot,
            notifyOnAction = this[K.notifyOnAction] ?: d.notifyOnAction,
            notifyOnError = this[K.notifyOnError] ?: d.notifyOnError,
            accentColor = this[K.accentColor] ?: d.accentColor,
            themeMode = this[K.themeMode] ?: d.themeMode,
            feedback = FeedbackEvent.entries.associateWith { e -> EventFeedback.decode(this[K.fb(e)], EventFeedback.default(e)) },
            feedbackGlobal = FeedbackGlobal(
                volume = this[K.fbVolume] ?: d.feedbackGlobal.volume,
                // Compatibilità: il vecchio "suona anche in silenzioso" corrisponde al canale sveglia
                channel = this[K.fbChannel]?.let { runCatching { AudioChannel.valueOf(it) }.getOrNull() }
                    ?: if (this[K.fbBypassSilent] == true) AudioChannel.ALARM else d.feedbackGlobal.channel,
                minVolumeEnabled = this[K.fbMinVolumeEnabled] ?: d.feedbackGlobal.minVolumeEnabled,
                minVolume = this[K.fbMinVolume] ?: d.feedbackGlobal.minVolume,
                hotspotOnlyImmediate = this[K.fbOnlyImmediate] ?: d.feedbackGlobal.hotspotOnlyImmediate,
            ),
        )
    }
}
