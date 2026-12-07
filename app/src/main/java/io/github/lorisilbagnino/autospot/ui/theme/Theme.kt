package io.github.lorisilbagnino.autospot.ui.theme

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
data class AccentFamily(val name: String, val base: Int, val variants: List<Pair<String, Int>>)

object Accents {
    private val bases = listOf(
        "Rosso" to 0xFFE53935,
        "Arancione" to 0xFFFB8C00,
        "Giallo" to 0xFFFDD835,
        "Verde" to 0xFF43A047,
        "Verde acqua" to 0xFF00897B,
        "Azzurro" to 0xFF039BE5,
        "Blu" to 0xFF1E5EE5,
        "Indaco" to 0xFF3949AB,
        "Viola" to 0xFF8E24AA,
        "Rosa" to 0xFFD81B60,
        "Marrone" to 0xFF795548,
        "Grigio" to 0xFF757575,
    )

    val families: List<AccentFamily> by lazy {
        bases.map { (name, hex) ->
            val base = hex.toInt()
            AccentFamily(name, base, SeedScheme.variants(Color(base)).map { (n, c) -> n to c.toArgb() })
        }
    }

    fun familyOf(argb: Int): AccentFamily? =
        families.firstOrNull { f -> f.base == argb || f.variants.any { it.second == argb } }

    fun describe(argb: Int): String? = familyOf(argb)?.let { f ->
        val v = f.variants.firstOrNull { it.second == argb }?.first ?: "Standard"
        if (v == "Standard") f.name else "${f.name} · ${v.lowercase()}"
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
