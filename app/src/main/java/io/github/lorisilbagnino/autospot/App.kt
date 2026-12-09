package io.github.lorisilbagnino.autospot

import android.app.Application
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import io.github.lorisilbagnino.autospot.data.EventLog
import io.github.lorisilbagnino.autospot.data.SettingsRepository
import io.github.lorisilbagnino.autospot.location.TripStore
import org.lsposed.hiddenapibypass.HiddenApiBypass

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Consente l'accesso a TetheringManager / WifiManager#isWifiApEnabled (API di sistema non pubbliche).
        runCatching { HiddenApiBypass.addHiddenApiExemptions("L") }
        Graph.init(this)
        Notifications.createChannels(this)
    }
}

/** Dipendenze condivise dell'app (singleton semplici, un solo processo). */
object Graph {
    lateinit var settings: SettingsRepository
        private set
    lateinit var log: EventLog
        private set
    /** Archivio locale delle posizioni dell'auto. */
    lateinit var trips: TripStore
        private set
    private lateinit var app: Context

    /** Testo localizzato per codice senza un Context a portata di mano (registro, errori, notifiche). */
    fun str(@StringRes id: Int, vararg args: Any): String = localized().getString(id, *args)
    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        localized().resources.getQuantityString(id, count, *args)

    /** Contesto con la lingua scelta per l'app (date e numeri formattati in modo coerente). */
    fun localeContext(): Context = localized()

    private var localizedFor: LocaleList? = null
    private var localizedContext: Context? = null

    /**
     * Il contesto dell'applicazione non segue sempre la lingua scelta per l'app (Android 13+):
     * si crea un contesto con la lingua effettiva (quella dell'app, altrimenti quella di sistema).
     */
    @Synchronized
    private fun localized(): Context {
        val locales = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.getSystemService(LocaleManager::class.java).applicationLocales
                .takeUnless { it.isEmpty } ?: Resources.getSystem().configuration.locales
        } else {
            Resources.getSystem().configuration.locales
        }
        if (locales != localizedFor || localizedContext == null) {
            val config = Configuration(app.resources.configuration).apply { setLocales(locales) }
            localizedContext = app.createConfigurationContext(config)
            localizedFor = locales
        }
        return localizedContext!!
    }

    fun init(context: Context) {
        app = context.applicationContext
        settings = SettingsRepository(context.applicationContext)
        log = EventLog(context.applicationContext)
        trips = TripStore(context.applicationContext)
    }
}
