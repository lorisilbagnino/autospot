package io.github.lorisilbagnino.autospot.ui.theme

import io.github.lorisilbagnino.autospot.R
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Genera uno schema colori Material 3 completo da un singolo colore d'accento.
 * Come in Material (HCT), il "tono" è la luminanza percettiva L* (CIELAB); tinta e croma
 * vengono dal colore scelto. Se un colore non è rappresentabile in sRGB si riduce il croma.
 */
object SeedScheme {

    /**
     * Schema "fedele" al colore scelto: il primario mantiene la saturazione del seed,
     * così un colore acceso produce un'interfaccia accesa e un pastello una morbida.
     */
    fun scheme(seed: Color, dark: Boolean): ColorScheme {
        val (hue, chroma, tone) = lch(seed)
        val neutral = chroma < 15.0
        val pc = if (neutral) max(chroma, 4.0) else max(chroma, 40.0)
        val p = Palette(hue, pc)
        val s = Palette(hue, if (neutral) 4.0 else (pc / 3.0).coerceIn(16.0, 36.0))
        val t = Palette((hue + 60.0) % 360.0, if (neutral) 8.0 else (pc / 2.5).coerceIn(24.0, 48.0))
        val n = Palette(hue, if (neutral) 2.0 else 6.0)
        val nv = Palette(hue, if (neutral) 4.0 else 10.0)
        val e = Palette(25.0, 84.0)
        val pt = primaryTone(tone, dark)

        return if (!dark) lightColorScheme(
            primary = p[pt], onPrimary = p[100], primaryContainer = p[90], onPrimaryContainer = p[10], inversePrimary = p[80],
            secondary = s[40], onSecondary = s[100], secondaryContainer = s[90], onSecondaryContainer = s[10],
            tertiary = t[40], onTertiary = t[100], tertiaryContainer = t[90], onTertiaryContainer = t[10],
            error = e[40], onError = e[100], errorContainer = e[90], onErrorContainer = e[10],
            background = n[98], onBackground = n[10],
            surface = n[98], onSurface = n[10], surfaceVariant = nv[90], onSurfaceVariant = nv[30],
            surfaceTint = p[pt], inverseSurface = n[20], inverseOnSurface = n[95],
            outline = nv[50], outlineVariant = nv[80], scrim = Color.Black,
            surfaceBright = n[98], surfaceDim = n[87],
            surfaceContainerLowest = n[100], surfaceContainerLow = n[96], surfaceContainer = n[94],
            surfaceContainerHigh = n[92], surfaceContainerHighest = n[90],
        ) else darkColorScheme(
            primary = p[pt], onPrimary = p[if (pt >= 75) 15 else 10], primaryContainer = p[30], onPrimaryContainer = p[90], inversePrimary = p[40],
            secondary = s[80], onSecondary = s[20], secondaryContainer = s[30], onSecondaryContainer = s[90],
            tertiary = t[80], onTertiary = t[20], tertiaryContainer = t[30], onTertiaryContainer = t[90],
            error = e[80], onError = e[20], errorContainer = e[30], onErrorContainer = e[90],
            background = n[6], onBackground = n[90],
            surface = n[6], onSurface = n[90], surfaceVariant = nv[30], onSurfaceVariant = nv[80],
            surfaceTint = p[pt], inverseSurface = n[90], inverseOnSurface = n[20],
            outline = nv[60], outlineVariant = nv[30], scrim = Color.Black,
            surfaceBright = n[24], surfaceDim = n[6],
            surfaceContainerLowest = n[4], surfaceContainerLow = n[10], surfaceContainer = n[12],
            surfaceContainerHigh = n[17], surfaceContainerHighest = n[22],
        )
    }

    /** Tono del primario: vicino a quello del seed, ma con contrasto sufficiente sullo sfondo. */
    private fun primaryTone(seedTone: Double, dark: Boolean): Int =
        if (dark) seedTone.coerceIn(65.0, 85.0).toInt() else seedTone.coerceIn(30.0, 50.0).toInt()

    /** Colore "primary" che lo schema avrebbe (per le anteprime). */
    fun primaryOf(seed: Color, dark: Boolean): Color = scheme(seed, dark).primary

    /** Colore acceso da una tinta (0–360), per la scelta personalizzata. */
    fun fromHue(hue: Float): Color = toneColor(hue.toDouble(), 200.0, vividTone(hue.toDouble()))

    fun hueOf(color: Color): Float = lch(color).first.toFloat()

    /** Sfumature di un colore base: nome -> colore. */
    fun variants(base: Color): List<Pair<Int, Color>> {
        val (h, c, _) = lch(base)
        return if (c < 15.0) listOf(
            R.string.shade_light to toneColor(h, c, 78.0),
            R.string.shade_medium to toneColor(h, c, 62.0),
            R.string.shade_standard to base,
            R.string.shade_dark to toneColor(h, c, 35.0),
            R.string.shade_charcoal to toneColor(h, c, 22.0),
        ) else listOf(
            R.string.shade_pastel to toneColor(h, min(c, 32.0), 84.0),
            R.string.shade_light to toneColor(h, min(c, 60.0), 72.0),
            R.string.shade_standard to base,
            R.string.shade_vivid to toneColor(h, 200.0, vividTone(h)),
            R.string.shade_dark to toneColor(h, max(c, 50.0), 34.0),
        )
    }

    /** Tono a cui la tinta raggiunge la saturazione massima in sRGB. */
    private fun vividTone(hue: Double): Double {
        var best = 50.0
        var bestC = -1.0
        var tone = 35.0
        while (tone <= 90.0) {
            val c = maxChroma(hue, tone)
            if (c > bestC + 2.0) { bestC = c; best = tone }
            tone += 2.5
        }
        return best
    }

    private fun maxChroma(hue: Double, tone: Double): Double {
        var c = 200.0
        while (c > 0 && labToColor(tone, c, hue) == null) c -= 2.0
        return c
    }

    private class Palette(val hue: Double, val chroma: Double) {
        private val cache = HashMap<Int, Color>()
        operator fun get(tone: Int): Color = cache.getOrPut(tone) { toneColor(hue, chroma, tone.toDouble()) }
    }

    // ---- Conversioni sRGB <-> CIELAB (D65) ------------------------------------------------

    private const val XN = 0.95047
    private const val YN = 1.0
    private const val ZN = 1.08883

    private fun toneColor(hue: Double, chroma: Double, tone: Double): Color {
        if (tone <= 0.0) return Color.Black
        if (tone >= 100.0) return Color.White
        var c = chroma
        while (c > 0.0) {
            labToColor(tone, c, hue)?.let { return it }
            c -= 1.0
        }
        return labToColor(tone, 0.0, hue) ?: Color.Gray
    }

    private fun labToColor(l: Double, c: Double, hDeg: Double): Color? {
        val h = Math.toRadians(hDeg)
        val a = c * cos(h)
        val b = c * sin(h)
        val fy = (l + 16.0) / 116.0
        val fx = fy + a / 500.0
        val fz = fy - b / 200.0
        val x = XN * finv(fx)
        val y = YN * finv(fy)
        val z = ZN * finv(fz)
        val rl = 3.2404542 * x - 1.5371385 * y - 0.4985314 * z
        val gl = -0.9692660 * x + 1.8760108 * y + 0.0415560 * z
        val bl = 0.0556434 * x - 0.2040259 * y + 1.0572252 * z
        val eps = 1e-4
        if (rl < -eps || gl < -eps || bl < -eps || rl > 1 + eps || gl > 1 + eps || bl > 1 + eps) return null
        return Color(gamma(rl).toFloat(), gamma(gl).toFloat(), gamma(bl).toFloat())
    }

    private fun lch(color: Color): Triple<Double, Double, Double> {
        val r = linear(color.red.toDouble())
        val g = linear(color.green.toDouble())
        val b = linear(color.blue.toDouble())
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / XN
        val y = (0.2126729 * r + 0.7151522 * g + 0.0721750 * b) / YN
        val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / ZN
        val fx = f(x)
        val fy = f(y)
        val fz = f(z)
        val a = 500.0 * (fx - fy)
        val bb = 200.0 * (fy - fz)
        val hue = (Math.toDegrees(atan2(bb, a)) + 360.0) % 360.0
        return Triple(hue, sqrt(a * a + bb * bb), 116.0 * fy - 16.0)
    }

    private fun f(t: Double) = if (t > 216.0 / 24389.0) cbrt(t) else (24389.0 / 27.0 * t + 16.0) / 116.0
    private fun finv(t: Double) = if (t * t * t > 216.0 / 24389.0) t * t * t else (116.0 * t - 16.0) / (24389.0 / 27.0)
    private fun linear(c: Double) = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun gamma(c: Double): Double {
        val v = c.coerceIn(0.0, 1.0)
        return if (v <= 0.0031308) v * 12.92 else 1.055 * v.pow(1.0 / 2.4) - 0.055
    }
}
