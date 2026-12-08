package io.github.lorisilbagnino.autospot.feedback

import androidx.annotation.StringRes
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.R

/** Eventi che possono generare un avviso sonoro/vibrazione. */
enum class FeedbackEvent(val key: String, @StringRes val title: Int, @StringRes val description: Int) {
    BT_CONNECTED("bt_on", R.string.ev_bt_on, R.string.ev_bt_on_desc),
    BT_DISCONNECTED("bt_off", R.string.notif_car_disconnected, R.string.ev_bt_off_desc),
    HOTSPOT_ON("hs_on", R.string.notif_hotspot_on, R.string.ev_hs_on_desc),
    HOTSPOT_OFF("hs_off", R.string.notif_hotspot_off, R.string.ev_hs_off_desc),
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
enum class AudioChannel(@StringRes val title: Int, @StringRes val description: Int) {
    NOTIFICATION(R.string.perm_notifications, R.string.ch_notif_desc),
    ALARM(R.string.ch_alarm, R.string.ch_alarm_desc),
    MEDIA(R.string.ch_media, R.string.ch_media_desc),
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

class VibrationPreset(val id: String, @StringRes val name: Int, val timings: LongArray, val amplitudes: IntArray)

object VibrationPresets {
    const val NONE = "none"
    const val CUSTOM = "custom"

    val all = listOf(
        VibrationPreset("short", R.string.vib_short, longArrayOf(0, 80), intArrayOf(0, 255)),
        VibrationPreset("double", R.string.vib_double, longArrayOf(0, 70, 90, 70), intArrayOf(0, 255, 0, 255)),
        VibrationPreset("triple", R.string.vib_triple, longArrayOf(0, 60, 80, 60, 80, 60), intArrayOf(0, 255, 0, 255, 0, 255)),
        VibrationPreset("long", R.string.vib_long, longArrayOf(0, 500), intArrayOf(0, 255)),
        VibrationPreset("heartbeat", R.string.vib_heartbeat, longArrayOf(0, 60, 100, 160, 400, 60, 100, 160), intArrayOf(0, 160, 0, 255, 0, 160, 0, 255)),
        VibrationPreset("rising", R.string.vib_rising, longArrayOf(0, 100, 80, 150, 80, 250), intArrayOf(0, 90, 0, 170, 0, 255)),
        VibrationPreset("alarm", R.string.vib_insistent, longArrayOf(0, 400, 200, 400, 200, 400, 200, 800), intArrayOf(0, 255, 0, 255, 0, 255, 0, 255)),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    fun label(id: String, cfg: EventFeedback? = null): String = when (id) {
        NONE -> Graph.str(R.string.none_f)
        CUSTOM -> cfg?.let { Graph.str(R.string.vib_custom_detail, it.customPulses, it.customPulseMs) } ?: Graph.str(R.string.vib_custom)
        else -> byId(id)?.let { Graph.str(it.name) } ?: Graph.str(R.string.none_f)
    }
}

/** Suono generato dall'app: sequenza di (frequenza Hz, durata ms); frequenza 0 = pausa. */
class SoundPreset(val id: String, @StringRes val name: Int, val tones: List<Pair<Int, Int>>) {
    companion object {
        const val NONE = "none"
        fun isSystemUri(id: String) = id.contains("://")
    }
}

object SoundPresets {
    val all = listOf(
        SoundPreset("beep", R.string.snd_beep, listOf(1000 to 120)),
        SoundPreset("double", R.string.snd_double, listOf(1000 to 100, 0 to 80, 1000 to 100)),
        SoundPreset("up", R.string.snd_up, listOf(660 to 110, 0 to 30, 880 to 110, 0 to 30, 1320 to 170)),
        SoundPreset("down", R.string.snd_down, listOf(1320 to 110, 0 to 30, 880 to 110, 0 to 30, 660 to 170)),
        SoundPreset("confirm", R.string.snd_confirm, listOf(880 to 90, 0 to 40, 1760 to 140)),
        SoundPreset("chime", R.string.snd_chime, listOf(1568 to 200, 0 to 20, 1175 to 300)),
        SoundPreset("alarm", R.string.snd_alarm, listOf(1000 to 200, 0 to 100, 1000 to 200, 0 to 100, 1000 to 200, 0 to 100, 1400 to 450)),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }
}
