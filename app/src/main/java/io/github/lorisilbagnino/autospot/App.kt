package io.github.lorisilbagnino.autospot

import android.app.Application
import android.content.Context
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

    fun init(context: Context) {
        settings = SettingsRepository(context.applicationContext)
        log = EventLog(context.applicationContext)
    }
}
