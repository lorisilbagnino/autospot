package io.github.lorisilbagnino.autospot

import android.app.Application
import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import io.github.lorisilbagnino.autospot.data.EventLog
import io.github.lorisilbagnino.autospot.data.SettingsRepository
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
    private lateinit var app: Context

    /** Testo localizzato per codice senza un Context a portata di mano (registro, errori). */
    fun str(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)
    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        app.resources.getQuantityString(id, count, *args)

    fun init(context: Context) {
        app = context.applicationContext
        settings = SettingsRepository(context.applicationContext)
        log = EventLog(context.applicationContext)
    }
}
