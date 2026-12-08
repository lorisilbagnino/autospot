package io.github.lorisilbagnino.autospot.hotspot

import android.app.Activity
import android.app.KeyguardManager
import android.os.Bundle
import kotlinx.coroutines.CompletableDeferred

/**
 * Activity trasparente che toglie la schermata di blocco quando non serve il PIN
 * (Smart Lock con un dispositivo attendibile, o blocco solo a scorrimento).
 * Con un blocco sicuro non viene avviata: Android mostrerebbe la richiesta del PIN.
 */
class KeyguardDismissActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        val km = getSystemService(KeyguardManager::class.java)
        if (km == null || !km.isKeyguardLocked) {
            done(true)
            return
        }
        if (km.isDeviceLocked) {
            done(false)
            return
        }
        km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = done(true)
            override fun onDismissError() = done(false)
            override fun onDismissCancelled() = done(false)
        })
    }

    private fun done(ok: Boolean) {
        pending?.complete(ok)
        pending = null
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        @Volatile
        var pending: CompletableDeferred<Boolean>? = null
    }
}
