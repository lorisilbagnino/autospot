package io.github.lorisilbagnino.autospot.hotspot

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Metodo via accessibilità (lo stesso principio dell'app originale):
 *  1. apre le Impostazioni rapide e preme il riquadro "Hotspot";
 *  2. se non lo trova, apre la pagina "Hotspot Wi‑Fi" delle Impostazioni e preme l'interruttore
 *     (solo a telefono sbloccato).
 * Il servizio non reagisce agli eventi: legge lo schermo solo durante queste operazioni.
 */
class HotspotAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    private val isLocked: Boolean
        get() = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    // ---------------------------------------------------------------------------------------

    /** Un interruttore trovato sullo schermo: nodo da premere e stato (null se non leggibile). */
    private class Toggle(val node: AccessibilityNodeInfo, val checked: Boolean?)

    private fun roots(pkg: String): List<AccessibilityNodeInfo> {
        val list = mutableListOf<AccessibilityNodeInfo>()
        runCatching { windows.mapNotNullTo(list) { w -> w.root?.takeIf { it.packageName == pkg } } }
        rootInActiveWindow?.takeIf { it.packageName == pkg }?.let { list.add(it) }
        return list
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>, predicate: (AccessibilityNodeInfo) -> Boolean) {
        if (predicate(node)) out.add(node)
        for (i in 0 until node.childCount) node.getChild(i)?.let { collect(it, out, predicate) }
    }

    private fun label(n: AccessibilityNodeInfo) =
        (n.contentDescription ?: n.text)?.toString()?.trim()?.lowercase().orEmpty()

    /** Riquadro Hotspot nelle Impostazioni rapide. */
    private fun findQsTile(): Toggle? {
        val matches = mutableListOf<AccessibilityNodeInfo>()
        roots(SYSTEMUI_PKG).forEach { root ->
            collect(root, matches) { label(it).startsWith(TILE_LABEL) }
        }
        // Prima i nodi con un antenato "checkable" (stato leggibile), poi quelli solo cliccabili
        var clickableFallback: AccessibilityNodeInfo? = null
        for (m in matches) {
            var n: AccessibilityNodeInfo? = m
            var depth = 0
            while (n != null && depth < 4) {
                if (n.isCheckable && n.isClickable) return Toggle(n, n.isChecked)
                if (n.isClickable && clickableFallback == null) clickableFallback = n
                n = n.parent; depth++
            }
        }
        return clickableFallback?.let { Toggle(it, null) }
    }

    /** Interruttore principale della pagina Hotspot nelle Impostazioni. */
    private fun findSettingsSwitch(): Toggle? {
        for (root in roots(SETTINGS_PKG)) {
            if (root.findAccessibilityNodeInfosByText(TILE_LABEL).isNullOrEmpty()) continue
            val switches = mutableListOf<AccessibilityNodeInfo>()
            collect(root, switches) {
                val cls = it.className?.toString().orEmpty()
                it.isCheckable && it.isVisibleToUser && (cls.contains("Switch") || cls.contains("Toggle"))
            }
            val s = switches.firstOrNull() ?: continue
            var n: AccessibilityNodeInfo? = s
            while (n != null && !n.isClickable) n = n.parent
            return Toggle(n ?: s, s.isChecked)
        }
        return null
    }

    private suspend fun waitFor(timeoutMs: Long, find: () -> Toggle?): Toggle? {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            find()?.let { return it }
            delay(150)
        }
        return null
    }

    /** Preme l'interruttore se serve e attende la conferma (stato del riquadro o dell'hotspot). */
    private suspend fun toggle(enable: Boolean, find: () -> Toggle?, beforeClick: ((Toggle) -> Boolean)? = null): Boolean {
        val t = waitFor(3_000, find) ?: return false
        if (t.checked == enable) return true
        if (t.checked == null && HotspotController.isEnabled(this) == enable) return true
        // Il controllo può annullare il tocco (es. dispositivi ancora connessi all'hotspot)
        if (beforeClick != null && !beforeClick(t)) return false
        t.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val end = System.currentTimeMillis() + 4_000
        while (System.currentTimeMillis() < end) {
            delay(250)
            val now = find()
            if (now?.checked == enable) return true
            if (HotspotController.isEnabled(this) == enable) return true
        }
        return false
    }

    /** Dispositivi connessi all'hotspot letti dal riquadro (es. "2 dispositivi"); -1 = annullato per client. */
    private var blockedByClients = 0

    private fun clientGuard(keepIfClients: Boolean): ((Toggle) -> Boolean)? =
        if (!keepIfClients) null else { t ->
            val n = clientCount(t.node)
            Log.i(TAG, "Riquadro hotspot: ${tileTexts(t.node)} -> $n dispositivi")
            blockedByClients = n
            n == 0
        }

    /** Testi accessibili del riquadro e dei suoi figli (etichetta, stato, sottotitolo). */
    private fun tileTexts(node: AccessibilityNodeInfo): List<String> {
        val nodes = mutableListOf<AccessibilityNodeInfo>()
        collect(node, nodes) { true }
        return nodes.flatMap { listOfNotNull(it.text, it.contentDescription, it.stateDescription) }
            .map { it.toString() }.filter { it.isNotBlank() }
    }

    /** Il sottotitolo "N dispositivi" compare solo se ci sono client: qualsiasi numero è il conteggio. */
    private fun clientCount(node: AccessibilityNodeInfo): Int =
        tileTexts(node).firstNotNullOfOrNull { Regex("""(\d+)""").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: 0

    private suspend fun viaQuickSettings(enable: Boolean, keepIfClients: Boolean = false): Boolean {
        performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        delay(400)
        val guard = clientGuard(keepIfClients)
        try {
            if (toggle(enable, ::findQsTile, guard)) return true
            if (blockedByClients > 0) return false
            // Riquadro su un'altra pagina: scorre il pannello e riprova
            repeat(3) {
                val scrollables = mutableListOf<AccessibilityNodeInfo>()
                roots(SYSTEMUI_PKG).forEach { r -> collect(r, scrollables) { it.isScrollable } }
                if (scrollables.none { it.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) }) return false
                delay(400)
                if (toggle(enable, ::findQsTile, guard)) return true
                if (blockedByClients > 0) return false
            }
            return false
        } finally {
            delay(300)
            performGlobalAction(GLOBAL_ACTION_BACK)
            delay(200)
        }
    }

    private suspend fun viaSettingsPage(enable: Boolean): Boolean {
        if (!openHotspotSettings()) return false
        try {
            return toggle(enable, ::findSettingsSwitch)
        } finally {
            delay(400)
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun openHotspotSettings(): Boolean {
        val candidates = listOf(
            Intent().setComponent(ComponentName(SETTINGS_PKG, "$SETTINGS_PKG.Settings\$WifiTetherSettingsActivity")),
            Intent().setComponent(ComponentName(SETTINGS_PKG, "$SETTINGS_PKG.TetherSettings")),
        )
        for (intent in candidates) {
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    private suspend fun perform(enable: Boolean, keepIfClients: Boolean): AccessibilityResult = withContext(Dispatchers.Main) {
        blockedByClients = 0
        if (viaQuickSettings(enable, keepIfClients && !enable)) return@withContext AccessibilityResult.OK
        if (blockedByClients > 0) {
            lastClientCount = blockedByClients
            return@withContext AccessibilityResult.CLIENTS_CONNECTED
        }
        if (isLocked) {
            Log.w(TAG, "Riquadro hotspot non utilizzabile a telefono bloccato")
            return@withContext AccessibilityResult.LOCKED
        }
        if (viaSettingsPage(enable)) return@withContext AccessibilityResult.OK
        AccessibilityResult.FAILED
    }

    enum class AccessibilityResult { OK, LOCKED, FAILED, UNAVAILABLE, CLIENTS_CONNECTED }

    companion object {
        private const val TAG = "AutoHotspotA11y"
        private const val SETTINGS_PKG = "com.android.settings"
        private const val SYSTEMUI_PKG = "com.android.systemui"
        private const val TILE_LABEL = "hotspot"

        @Volatile
        private var instance: HotspotAccessibilityService? = null
        private val mutex = Mutex()

        val isRunning: Boolean get() = instance != null

        /** Numero di dispositivi letto all'ultimo spegnimento annullato. */
        @Volatile
        var lastClientCount = 0
            private set

        /** @param keepIfClients in spegnimento, non premere se il riquadro indica dispositivi connessi. */
        suspend fun setHotspot(enable: Boolean, keepIfClients: Boolean = false): AccessibilityResult = mutex.withLock {
            instance?.perform(enable, keepIfClients) ?: AccessibilityResult.UNAVAILABLE
        }

        fun isEnabledInSettings(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = ComponentName(context, HotspotAccessibilityService::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
