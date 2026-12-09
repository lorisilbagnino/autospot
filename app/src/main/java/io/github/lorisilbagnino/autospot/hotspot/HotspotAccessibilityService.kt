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
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.R
import io.github.lorisilbagnino.autospot.data.Diagnostics
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Normalizer
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Metodo via accessibilità (lo stesso principio dell'app originale):
 *  1. apre le Impostazioni rapide e preme il riquadro "Hotspot";
 *  2. se non lo trova, apre la pagina "Hotspot Wi‑Fi" delle Impostazioni e preme l'interruttore
 *     (solo a telefono sbloccato).
 * Se il telefono è bloccato ma senza PIN (Smart Lock con l'auto come dispositivo attendibile),
 * toglie la schermata di blocco, riprova e poi blocca di nuovo il telefono.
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

    /** Blocco che chiede PIN/sequenza/impronta: le app non possono toglierlo. */
    private val isSecurelyLocked: Boolean
        get() = getSystemService(KeyguardManager::class.java)?.isDeviceLocked == true

    /**
     * Etichette del riquadro/pagina Hotspot: i nomi noti dei vari produttori più quelli tradotti letti
     * da SystemUI e Impostazioni (es. "Personal hotspot" su realme, "Router Wi-Fi" su Samsung in italiano).
     */
    private val labels: List<String> by lazy {
        val found = KNOWN_LABELS.map(::normalize).toMutableSet()
        for ((pkg, names) in LABEL_RESOURCES) {
            val res = runCatching { packageManager.getResourcesForApplication(pkg) }.getOrNull() ?: continue
            for (name in names) {
                val id = res.getIdentifier(name, "string", pkg)
                if (id != 0) runCatching { res.getString(id) }.getOrNull()
                    ?.let(::normalize)?.takeIf { it.length in 3..25 }?.let(found::add)
            }
        }
        Log.i(TAG, "Hotspot labels: $found")
        found.toList()
    }

    /**
     * Minuscolo, senza accenti, spazi, trattini e apostrofi: "Wi‑Fi", "Wi-Fi" e "WiFi" coincidono,
     * come "Point d'accès" e "Point d’acces".
     */
    private fun normalize(s: CharSequence) =
        Normalizer.normalize(s.toString().lowercase(), Normalizer.Form.NFD)
            .filterNot { Character.getType(it) == Character.NON_SPACING_MARK.toInt() || it.isWhitespace() || it in "-\u2010\u2011\u2012\u2013'\u2019" }

    private fun matchesLabel(text: String) = labels.any { text.contains(it) }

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

    /** Riga tecnica nel registro eventi (visibile nel registro completo e nel log condiviso). */
    private fun d(msg: String) = Graph.log.detail("A11y: $msg")

    /** Etichette brevi visibili nel pannello: per capire come si chiama il riquadro su telefoni sconosciuti. */
    private fun visibleLabels(): List<String> {
        val nodes = mutableListOf<AccessibilityNodeInfo>()
        roots(SYSTEMUI_PKG).forEach { r -> collect(r, nodes) { n -> n.isVisibleToUser && (n.text != null || n.contentDescription != null) } }
        return nodes.mapNotNull { (it.contentDescription ?: it.text)?.toString()?.trim() }
            .filter { it.length in 2..40 }.distinct().take(40)
    }

    private fun windowPackages(): String =
        runCatching { windows.mapNotNull { it.root?.packageName?.toString() }.distinct().joinToString() }.getOrDefault("?")

    private fun label(n: AccessibilityNodeInfo) =
        (n.contentDescription ?: n.text)?.let(::normalize).orEmpty()

    /** Riquadro Hotspot nelle Impostazioni rapide. */
    private fun findQsTile(): Toggle? {
        val matches = mutableListOf<AccessibilityNodeInfo>()
        roots(SYSTEMUI_PKG).forEach { root ->
            collect(root, matches) { matchesLabel(label(it)) }
        }
        // Prima i nodi con un antenato "checkable" (stato leggibile), poi quelli solo cliccabili
        var clickableFallback: AccessibilityNodeInfo? = null
        for (m in matches) {
            var n: AccessibilityNodeInfo? = m
            var depth = 0
            while (n != null && depth < 4) {
                if (n.isCheckable && n.isClickable) return Toggle(n, n.isChecked)
                // Etichette lunghe = probabilmente una notifica, non un riquadro
                if (n.isClickable && clickableFallback == null && label(m).length <= 40) clickableFallback = n
                n = n.parent; depth++
            }
        }
        return clickableFallback?.let { Toggle(it, null) }
    }

    /** Interruttore principale della pagina Hotspot nelle Impostazioni. */
    private fun findSettingsSwitch(): Toggle? {
        // La pagina può stare in un'app diversa da com.android.settings (es. ColorOS)
        val candidates = (roots(SETTINGS_PKG) + listOfNotNull(rootInActiveWindow))
            .filter { it.packageName != SYSTEMUI_PKG && it.packageName != packageName }
        for (root in candidates) {
            val titled = mutableListOf<AccessibilityNodeInfo>()
            collect(root, titled) { matchesLabel(label(it)) }
            if (titled.isEmpty()) continue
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
        d("found ${tileTexts(t.node).take(4)} checked=${t.checked ?: "unknown"}")
        if (t.checked == enable) { d("already in the requested state"); return true }
        if (t.checked == null && HotspotController.isEnabled(this) == enable) { d("hotspot already in the requested state"); return true }
        // Il controllo può annullare il tocco (es. dispositivi ancora connessi all'hotspot)
        if (beforeClick != null && !beforeClick(t)) return false
        val clicked = t.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        d("click ${if (clicked) "sent" else "REFUSED"} · ${Diagnostics.phoneState(this)}")
        val end = System.currentTimeMillis() + 4_000
        while (System.currentTimeMillis() < end) {
            delay(250)
            val now = find()
            if (now?.checked == enable) { d("confirmed by the tile"); return true }
            if (HotspotController.isEnabled(this) == enable) { d("confirmed by the hotspot state"); return true }
        }
        d("no change after the click (tile=${find()?.checked}, hotspot=${HotspotController.isEnabled(this)})")
        return false
    }

    /** Dispositivi connessi all'hotspot letti dal riquadro (es. "2 dispositivi"); -1 = annullato per client. */
    private var blockedByClients = 0

    private fun clientGuard(keepIfClients: Boolean): ((Toggle) -> Boolean)? =
        if (!keepIfClients) null else { t ->
            val n = clientCount(t.node)
            Log.i(TAG, "Hotspot tile: ${tileTexts(t.node)} -> $n clients")
            d("connected clients read from the tile: $n")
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
        val opened = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        delay(400)
        d("Quick Settings ${if (opened) "opened" else "NOT opened"} · windows: ${windowPackages()}")
        val guard = clientGuard(keepIfClients)
        try {
            if (toggle(enable, ::findQsTile, guard)) return true
            if (blockedByClients > 0) return false
            // Riquadro su un'altra pagina: scorre il pannello e riprova
            repeat(3) { page ->
                val scrollables = mutableListOf<AccessibilityNodeInfo>()
                roots(SYSTEMUI_PKG).forEach { r -> collect(r, scrollables) { it.isScrollable } }
                if (scrollables.none { it.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) }) {
                    d("tile not found, no other page · visible: ${visibleLabels()}")
                    return false
                }
                delay(400)
                d("scrolled to page ${page + 2}")
                if (toggle(enable, ::findQsTile, guard)) return true
                if (blockedByClients > 0) return false
            }
            d("tile not found · visible: ${visibleLabels()}")
            return false
        } finally {
            delay(300)
            performGlobalAction(GLOBAL_ACTION_BACK)
            delay(200)
        }
    }

    private suspend fun viaSettingsPage(enable: Boolean): Boolean {
        if (!openHotspotSettings()) {
            d("hotspot settings page: no known screen on this phone")
            return false
        }
        try {
            delay(300)
            d("hotspot settings page opened · active app: ${rootInActiveWindow?.packageName}")
            return toggle(enable, ::findSettingsSwitch).also { if (!it) d("switch not found or not confirmed on the settings page") }
        } finally {
            delay(400)
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun openHotspotSettings(): Boolean {
        val candidates = listOf(
            Intent().setComponent(ComponentName(SETTINGS_PKG, "$SETTINGS_PKG.Settings\$WifiTetherSettingsActivity")),
            Intent().setComponent(ComponentName(SETTINGS_PKG, "$SETTINGS_PKG.TetherSettings")),
            Intent("android.settings.TETHER_SETTINGS"),
        )
        for (intent in candidates) {
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
                d("opening ${intent.component?.shortClassName ?: intent.action}")
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    /** Riquadro, poi pagina delle Impostazioni (solo se sbloccato). null = telefono bloccato. */
    private suspend fun attempt(enable: Boolean, keepIfClients: Boolean): AccessibilityResult? {
        blockedByClients = 0
        if (viaQuickSettings(enable, keepIfClients && !enable)) return AccessibilityResult.OK
        if (blockedByClients > 0) {
            lastClientCount = blockedByClients
            return AccessibilityResult.CLIENTS_CONNECTED
        }
        if (isLocked) {
            d("tile not usable and phone locked · ${Diagnostics.phoneState(this)}")
            return null
        }
        if (viaSettingsPage(enable)) return AccessibilityResult.OK
        return AccessibilityResult.FAILED
    }

    /** Toglie la schermata di blocco senza PIN (Smart Lock / solo scorrimento). */
    private suspend fun dismissKeyguard(): Boolean {
        if (isSecurelyLocked) {
            d("lock screen needs PIN/fingerprint/face: Smart Lock not active, waiting for the user")
            return false
        }
        d("lock screen without PIN (Smart Lock/swipe): dismissing it")
        val result = CompletableDeferred<Boolean>()
        KeyguardDismissActivity.pending = result
        try {
            startActivity(
                Intent(this, KeyguardDismissActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Cannot start keyguard dismiss activity", e)
            KeyguardDismissActivity.pending = null
            return false
        }
        val ok = withTimeoutOrNull(5_000) { result.await() } ?: false
        if (KeyguardDismissActivity.pending === result) KeyguardDismissActivity.pending = null
        delay(500)
        d("lock screen dismiss: ${if (ok) "accepted" else "refused/timeout"} · ${Diagnostics.phoneState(this)}")
        return ok && !isLocked
    }

    private suspend fun perform(enable: Boolean, keepIfClients: Boolean): AccessibilityResult = withContext(Dispatchers.Main) {
        d("${if (enable) "turn ON" else "turn OFF"} · ${Diagnostics.phoneState(this@HotspotAccessibilityService)}")
        if (!labelsLogged) {
            labelsLogged = true
            d("known tile names: $labels")
        }
        performInner(enable, keepIfClients).also { d("result $it · ${Diagnostics.phoneState(this@HotspotAccessibilityService)}") }
    }

    private var labelsLogged = false

    private suspend fun performInner(enable: Boolean, keepIfClients: Boolean): AccessibilityResult {
        attempt(enable, keepIfClients)?.let { return it }
        if (dismissKeyguard()) {
            Graph.log.info(Graph.str(R.string.log_trusted_unlock))
            try {
                attempt(enable, keepIfClients)?.let { return it }
            } finally {
                // Il telefono era bloccato: lo si riporta com'era
                delay(300)
                if (!isLocked) {
                    performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                    d("phone locked again")
                }
            }
        }
        Log.w(TAG, "Hotspot tile not usable while the phone is locked")
        return AccessibilityResult.LOCKED
    }

    enum class AccessibilityResult { OK, LOCKED, FAILED, UNAVAILABLE, CLIENTS_CONNECTED }

    companion object {
        private const val TAG = "AutoHotspotA11y"
        private const val SETTINGS_PKG = "com.android.settings"
        private const val SYSTEMUI_PKG = "com.android.systemui"
        /**
         * Nomi del riquadro/pagina sui telefoni più diffusi, quando non contengono "hotspot".
         * Basta che il nome li contenga: "point d'accès" vale anche per "Point d'accès mobile".
         * Esclusi i termini generici di "tethering", che indicano anche USB e Bluetooth.
         */
        private val KNOWN_LABELS = listOf(
            // AOSP/Pixel, Xiaomi, Motorola, Nothing, Sony, Huawei/Honor, OPPO/realme/OnePlus, vivo;
            // Samsung in inglese, tedesco, olandese, turco ("Mobile/Mobiler/Mobiele/Mobil Hotspot")
            "hotspot",
            "router wi-fi",                 // Samsung: IT, PL, RO
            "roteador wi-fi",               // Samsung: PT-BR
            "pa móvel",                     // Samsung: PT-PT ("PA móvel")
            "ponto de acesso",              // PT (AOSP)
            "zona wi-fi",                   // ES (Samsung, Xiaomi meno recenti)
            "punto de acceso",              // ES (AOSP, Xiaomi "Punto de acceso portátil")
            "point d'accès", "pt accès",    // FR (Samsung abbrevia in "Pt accès mobile")
            "точка доступа", "точка доступу", // RU / UK
            "erişim noktası",               // TR (AOSP)
            "điểm truy cập",                // VI (Samsung "Điểm truy cập di động")
            "نقطة اتصال", "نقطة الاتصال",   // AR (AOSP / Samsung)
            "热点", "熱點",                  // ZH
            "핫스팟",                        // KO
            "アクセスポイント",                // JA (Pixel "アクセスポイント")
        )
        private val LABEL_RESOURCES = mapOf(
            SYSTEMUI_PKG to listOf("quick_settings_hotspot_label"),
            SETTINGS_PKG to listOf("wifi_hotspot_checkbox_text", "wifi_tether_checkbox_text", "tether_settings_title_wifi"),
        )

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
