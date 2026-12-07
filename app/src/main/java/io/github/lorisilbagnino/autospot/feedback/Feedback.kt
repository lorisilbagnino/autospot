package io.github.lorisilbagnino.autospot.feedback

/** Eventi che possono generare un avviso sonoro/vibrazione. */
enum class FeedbackEvent(val key: String, val title: String, val description: String) {
    BT_CONNECTED("bt_on", "Auto collegata", "Quando il telefono si collega al Bluetooth dell'auto"),
    BT_DISCONNECTED("bt_off", "Auto scollegata", "Utile come promemoria per non dimenticare il telefono in auto"),
    HOTSPOT_ON("hs_on", "Hotspot attivato", "Quando l'automazione accende l'hotspot"),
    HOTSPOT_OFF("hs_off", "Hotspot disattivato", "Quando l'automazione spegne l'hotspot"),
}

/** Configurazione di un singolo evento. */
data class EventFeedback(
    val enabled: Boolean,
    /** Id di [VibrationPreset] oppure "custom". */
    val vibration: String,
    /** Id di [SoundPreset] oppure URI di un suono di sistema. */
    val sound: String,
    val repeat: Int = 1,
    /** Vibrazione personalizzata: numero di impulsi e durata di ciascuno. */
    val customPulses: Int = 3,
    val customPulseMs: Int = 150,
) {
    fun encode(): String = listOf(
        if (enabled) "1" else "0", vibration, sound, repeat.toString(), customPulses.toString(), customPulseMs.toString()
    ).joinToString(SEP)

    companion object {
        private const val SEP = "\u001F"

        fun decode(raw: String?, fallback: EventFeedback): EventFeedback {
            val p = raw?.split(SEP) ?: return fallback
            if (p.size < 4) return fallback
            return EventFeedback(
                enabled = p[0] == "1",
                vibration = p[1],
                sound = p[2],
                repeat = p[3].toIntOrNull()?.coerceIn(1, 3) ?: 1,
                customPulses = p.getOrNull(4)?.toIntOrNull()?.coerceIn(1, 8) ?: fallback.customPulses,
                customPulseMs = p.getOrNull(5)?.toIntOrNull()?.coerceIn(40, 1000) ?: fallback.customPulseMs,
            )
        }

        fun default(event: FeedbackEvent) = when (event) {
            FeedbackEvent.BT_CONNECTED -> EventFeedback(true, "double", SoundPreset.NONE)
            FeedbackEvent.BT_DISCONNECTED -> EventFeedback(true, "alarm", "down")
            FeedbackEvent.HOTSPOT_ON -> EventFeedback(true, "short", SoundPreset.NONE)
            FeedbackEvent.HOTSPOT_OFF -> EventFeedback(false, "short", SoundPreset.NONE)
        }
    }
}

/** Canale audio degli avvisi. */
enum class AudioChannel(val title: String, val description: String) {
    NOTIFICATION("Notifiche", "Segue suoneria e modalità silenziosa"),
    ALARM("Sveglia", "Suona anche in silenzioso e in Non disturbare"),
    MEDIA("Multimediale", "Suona anche in silenzioso; esce dalle casse dell'auto se collegate in Bluetooth"),
}

/** Impostazioni comuni a tutti gli avvisi. */
data class FeedbackGlobal(
    /** Volume dei suoni 0–100 (relativo al volume del canale). */
    val volume: Int = 70,
    val channel: AudioChannel = AudioChannel.NOTIFICATION,
    /** Se il volume del canale è più basso di [minVolume]%, lo alza solo durante l'avviso. */
    val minVolumeEnabled: Boolean = false,
    val minVolume: Int = 50,
    /** Avvisi dell'hotspot solo se l'azione è immediata (nessun ritardo configurato). */
    val hotspotOnlyImmediate: Boolean = true,
)

class VibrationPreset(val id: String, val name: String, val timings: LongArray, val amplitudes: IntArray)

object VibrationPresets {
    const val NONE = "none"
    const val CUSTOM = "custom"

    val all = listOf(
        VibrationPreset("short", "Breve", longArrayOf(0, 80), intArrayOf(0, 255)),
        VibrationPreset("double", "Doppia", longArrayOf(0, 70, 90, 70), intArrayOf(0, 255, 0, 255)),
        VibrationPreset("triple", "Tripla", longArrayOf(0, 60, 80, 60, 80, 60), intArrayOf(0, 255, 0, 255, 0, 255)),
        VibrationPreset("long", "Lunga", longArrayOf(0, 500), intArrayOf(0, 255)),
        VibrationPreset("heartbeat", "Battito", longArrayOf(0, 60, 100, 160, 400, 60, 100, 160), intArrayOf(0, 160, 0, 255, 0, 160, 0, 255)),
        VibrationPreset("rising", "Crescente", longArrayOf(0, 100, 80, 150, 80, 250), intArrayOf(0, 90, 0, 170, 0, 255)),
        VibrationPreset("alarm", "Insistente", longArrayOf(0, 400, 200, 400, 200, 400, 200, 800), intArrayOf(0, 255, 0, 255, 0, 255, 0, 255)),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    fun label(id: String, cfg: EventFeedback? = null): String = when (id) {
        NONE -> "Nessuna"
        CUSTOM -> cfg?.let { "Personalizzata · ${it.customPulses} × ${it.customPulseMs} ms" } ?: "Personalizzata"
        else -> byId(id)?.name ?: "Nessuna"
    }
}

/** Suono generato dall'app: sequenza di (frequenza Hz, durata ms); frequenza 0 = pausa. */
class SoundPreset(val id: String, val name: String, val tones: List<Pair<Int, Int>>) {
    companion object {
        const val NONE = "none"
        fun isSystemUri(id: String) = id.contains("://")
    }
}

object SoundPresets {
    val all = listOf(
        SoundPreset("beep", "Bip", listOf(1000 to 120)),
        SoundPreset("double", "Doppio bip", listOf(1000 to 100, 0 to 80, 1000 to 100)),
        SoundPreset("up", "Salita", listOf(660 to 110, 0 to 30, 880 to 110, 0 to 30, 1320 to 170)),
        SoundPreset("down", "Discesa", listOf(1320 to 110, 0 to 30, 880 to 110, 0 to 30, 660 to 170)),
        SoundPreset("confirm", "Conferma", listOf(880 to 90, 0 to 40, 1760 to 140)),
        SoundPreset("chime", "Campanello", listOf(1568 to 200, 0 to 20, 1175 to 300)),
        SoundPreset("alarm", "Allarme", listOf(1000 to 200, 0 to 100, 1000 to 200, 0 to 100, 1000 to 200, 0 to 100, 1400 to 450)),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }
}
