package io.github.lorisilbagnino.autospot.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Riproduce vibrazioni e suoni degli avvisi. */
object FeedbackPlayer {

    private const val SAMPLE_RATE = 44_100
    private const val GAP_BETWEEN_REPEATS_MS = 600L

    /** Scope indipendente dal servizio: l'avviso finisce anche se il servizio si chiude. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun launch(context: Context, cfg: EventFeedback, global: FeedbackGlobal): Job =
        scope.launch { runCatching { play(context.applicationContext, cfg, global) } }

    suspend fun play(context: Context, cfg: EventFeedback, global: FeedbackGlobal) {
        repeat(cfg.repeat.coerceIn(1, 3)) { i ->
            if (i > 0) delay(GAP_BETWEEN_REPEATS_MS)
            val vibMs = vibrate(context, cfg, global)
            val soundMs = playSound(context, cfg.sound, global) // attende la fine del suono
            delay((vibMs - soundMs).coerceAtLeast(0))
        }
    }

    // ---- Vibrazione ----------------------------------------------------------------------

    /** Avvia la vibrazione e ritorna la sua durata in ms. */
    fun vibrate(context: Context, cfg: EventFeedback, global: FeedbackGlobal): Long {
        val (timings, amplitudes) = when (cfg.vibration) {
            VibrationPresets.NONE -> return 0
            VibrationPresets.CUSTOM -> customWaveform(cfg.customPulses, cfg.customPulseMs)
            else -> VibrationPresets.byId(cfg.vibration)?.let { it.timings to it.amplitudes } ?: return 0
        }
        return try {
            val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
            if (!vibrator.hasVibrator()) return 0
            val effect = if (vibrator.hasAmplitudeControl()) VibrationEffect.createWaveform(timings, amplitudes, -1)
            else VibrationEffect.createWaveform(timings, -1)
            val asAlarm = global.channel != AudioChannel.NOTIFICATION // vibra anche in silenzioso
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                vibrator.vibrate(
                    effect,
                    VibrationAttributes.createForUsage(
                        if (asAlarm) VibrationAttributes.USAGE_ALARM else VibrationAttributes.USAGE_NOTIFICATION
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(
                    effect,
                    AudioAttributes.Builder()
                        .setUsage(if (asAlarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                )
            }
            timings.sum()
        } catch (e: Exception) {
            Log.w("AutospotFeedback", "Vibration failed", e)
            0
        }
    }

    private fun customWaveform(pulses: Int, pulseMs: Int): Pair<LongArray, IntArray> {
        val gap = (pulseMs * 0.8).toLong().coerceIn(60, 400)
        val t = mutableListOf(0L)
        val a = mutableListOf(0)
        repeat(pulses) { i ->
            if (i > 0) { t += gap; a += 0 }
            t += pulseMs.toLong(); a += 255
        }
        return t.toLongArray() to a.toIntArray()
    }

    // ---- Suono ---------------------------------------------------------------------------

    /** Un avviso alla volta: evita che due regolazioni di volume si sovrappongano. */
    private val audioMutex = Mutex()

    /** Riproduce il suono, attende che finisca e ritorna la durata in ms. */
    suspend fun playSound(context: Context, sound: String, global: FeedbackGlobal): Long {
        if (sound == SoundPreset.NONE || global.volume <= 0) return 0
        val am = context.getSystemService(AudioManager::class.java)
        if (global.channel == AudioChannel.NOTIFICATION && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return 0
        val (usage, stream) = when (global.channel) {
            AudioChannel.NOTIFICATION -> AudioAttributes.USAGE_NOTIFICATION_EVENT to AudioManager.STREAM_NOTIFICATION
            AudioChannel.ALARM -> AudioAttributes.USAGE_ALARM to AudioManager.STREAM_ALARM
            AudioChannel.MEDIA -> AudioAttributes.USAGE_MEDIA to AudioManager.STREAM_MUSIC
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val volume = global.volume / 100f
        return audioMutex.withLock {
            val restore = if (global.minVolumeEnabled) raiseVolume(am, stream, global.minVolume) else null
            try {
                if (SoundPreset.isSystemUri(sound)) playSystemSound(context, Uri.parse(sound), attrs, volume)
                else SoundPresets.byId(sound)?.let { playTones(it.tones, attrs, volume) } ?: 0
            } finally {
                restore?.invoke()
            }
        }
    }

    /**
     * Porta il volume del canale almeno a [percent]% del massimo, solo se è più basso.
     * Ritorna la funzione che ripristina il valore originale (null se non è cambiato nulla).
     */
    private fun raiseVolume(am: AudioManager, stream: Int, percent: Int): (() -> Unit)? {
        val current = am.getStreamVolume(stream)
        val max = am.getStreamMaxVolume(stream)
        val target = ceil(max * percent / 100.0).toInt().coerceIn(1, max)
        if (current >= target) return null
        return try {
            am.setStreamVolume(stream, target, 0)
            val restore: () -> Unit = {
                // Ripristina solo se nel frattempo l'utente non ha cambiato volume
                if (am.getStreamVolume(stream) == target) runCatching { am.setStreamVolume(stream, current, 0) }
            }
            restore
        } catch (e: SecurityException) {
            Log.w("AutospotFeedback", "Cannot change volume (Do Not Disturb?)", e)
            null
        }
    }

    private suspend fun playSystemSound(context: Context, uri: Uri, attrs: AudioAttributes, volume: Float): Long {
        val r = try {
            RingtoneManager.getRingtone(context, uri)?.apply {
                audioAttributes = attrs
                this.volume = volume
                isLooping = false
                play()
            }
        } catch (e: Exception) {
            Log.w("AutospotFeedback", "Cannot play system sound", e)
            null
        } ?: return 0
        val start = System.currentTimeMillis()
        delay(300)
        while (r.isPlaying && System.currentTimeMillis() - start < 8_000) delay(100)
        r.stop()
        return System.currentTimeMillis() - start
    }

    private suspend fun playTones(tones: List<Pair<Int, Int>>, attrs: AudioAttributes, volume: Float): Long =
        withContext(Dispatchers.Default) {
            val pcm = synthesize(tones)
            val track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            try {
                track.write(pcm, 0, pcm.size)
                track.setVolume(volume)
                track.play()
                val ms = pcm.size * 1000L / SAMPLE_RATE
                delay(ms + 150)
                ms
            } finally {
                runCatching { track.stop() }
                track.release()
            }
        }

    /** Sinusoidi con breve attacco/rilascio per evitare "click". */
    private fun synthesize(tones: List<Pair<Int, Int>>): ShortArray {
        val total = tones.sumOf { it.second } * SAMPLE_RATE / 1000
        val out = ShortArray(total + SAMPLE_RATE / 20) // coda di silenzio
        var pos = 0
        for ((freq, ms) in tones) {
            val n = ms * SAMPLE_RATE / 1000
            val ramp = min(n / 4, SAMPLE_RATE * 8 / 1000)
            for (i in 0 until n) {
                if (freq > 0) {
                    val env = when {
                        i < ramp -> i.toDouble() / ramp
                        i > n - ramp -> (n - i).toDouble() / ramp
                        else -> 1.0
                    }
                    val v = sin(2 * PI * freq * i / SAMPLE_RATE) * env * 0.8
                    out[pos + i] = (v * Short.MAX_VALUE).toInt().toShort()
                }
            }
            pos += n
        }
        return out
    }
}
