package io.github.lorisilbagnino.autospot.ui.theme

import androidx.annotation.StringRes
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.R
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Famiglia di colori: colore standard e sue sfumature (ARGB). */
data class AccentFamily(val id: String, @StringRes val name: Int, val base: Int, val variants: List<Pair<Int, Int>>)

object Accents {
    private val bases = listOf(
        Triple("red", R.string.color_red, 0xFFE53935),
        Triple("orange", R.string.color_orange, 0xFFFB8C00),
        Triple("yellow", R.string.color_yellow, 0xFFFDD835),
        Triple("green", R.string.color_green, 0xFF43A047),
        Triple("teal", R.string.color_teal, 0xFF00897B),
        Triple("light_blue", R.string.color_light_blue, 0xFF039BE5),
        Triple("blue", R.string.color_blue, 0xFF1E5EE5),
        Triple("indigo", R.string.color_indigo, 0xFF3949AB),
        Triple("purple", R.string.color_purple, 0xFF8E24AA),
        Triple("pink", R.string.color_pink, 0xFFD81B60),
        Triple("brown", R.string.color_brown, 0xFF795548),
        Triple("grey", R.string.color_grey, 0xFF757575),
    )

    val families: List<AccentFamily> by lazy {
        bases.map { (id, name, hex) ->
            val base = hex.toInt()
            AccentFamily(id, name, base, SeedScheme.variants(Color(base)).map { (n, c) -> n to c.toArgb() })
        }
    }

    fun familyOf(argb: Int): AccentFamily? =
        families.firstOrNull { f -> f.base == argb || f.variants.any { it.second == argb } }

    fun describe(argb: Int): String? = familyOf(argb)?.let { f ->
        val v = f.variants.firstOrNull { it.second == argb }?.first ?: R.string.shade_standard
        if (v == R.string.shade_standard) Graph.str(f.name)
        else Graph.str(R.string.color_with_shade, Graph.str(f.name), Graph.str(v).lowercase())
    }
}

const val THEME_SYSTEM = 0
const val THEME_LIGHT = 1
const val THEME_DARK = 2

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

private val base = Typography()
private val AppTypography = base.copy(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

@Composable
fun isAppInDarkTheme(themeMode: Int): Boolean = when (themeMode) {
    THEME_LIGHT -> false
    THEME_DARK -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun AutospotTheme(accentColor: Int = 0, themeMode: Int = THEME_SYSTEM, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = isAppInDarkTheme(themeMode)
    val colors = remember(accentColor, dark) {
        if (accentColor == 0) {
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        } else {
            SeedScheme.scheme(Color(accentColor), dark)
        }
    }
    MaterialTheme(colorScheme = colors, typography = AppTypography, shapes = AppShapes, content = content)
}
