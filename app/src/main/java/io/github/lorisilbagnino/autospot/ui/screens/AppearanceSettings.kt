package io.github.lorisilbagnino.autospot.ui.screens

import androidx.compose.ui.res.stringResource
import io.github.lorisilbagnino.autospot.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lorisilbagnino.autospot.data.AppSettings
import io.github.lorisilbagnino.autospot.ui.theme.AccentFamily
import io.github.lorisilbagnino.autospot.ui.theme.Accents
import io.github.lorisilbagnino.autospot.ui.theme.SeedScheme
import io.github.lorisilbagnino.autospot.ui.theme.THEME_DARK
import io.github.lorisilbagnino.autospot.ui.theme.THEME_LIGHT
import io.github.lorisilbagnino.autospot.ui.theme.THEME_SYSTEM
import io.github.lorisilbagnino.autospot.ui.theme.isAppInDarkTheme

private const val CUSTOM = "custom"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettings(s: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val ctx = LocalContext.current
    val dark = isAppInDarkTheme(s.themeMode)
    val currentFamily = remember(s.accentColor) { Accents.familyOf(s.accentColor) }
    val isCustom = s.accentColor != 0 && currentFamily == null
    // Pannello aperto sotto i colori: sfumature di una famiglia o tinta personalizzata
    var expanded by remember { mutableStateOf(if (isCustom) CUSTOM else currentFamily?.id) }

    SettingsGroup {
        // ---- Tema ----
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { IconBadge(Icons.Rounded.SettingsBrightness) },
            headlineContent = { Text(stringResource(R.string.theme)) },
        )
        val modes = listOf(
            Triple(THEME_SYSTEM, stringResource(R.string.system), Icons.Rounded.SettingsBrightness),
            Triple(THEME_LIGHT, stringResource(R.string.theme_light), Icons.Rounded.LightMode),
            Triple(THEME_DARK, stringResource(R.string.theme_dark), Icons.Rounded.DarkMode),
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
            modes.forEachIndexed { i, (mode, label, icon) ->
                SegmentedButton(
                    selected = s.themeMode == mode,
                    onClick = { onUpdate { it.copy(themeMode = mode) } },
                    shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                    icon = { SegmentedButtonDefaults.Icon(s.themeMode == mode) { Icon(icon, null, Modifier.size(18.dp)) } },
                ) { Text(label) }
            }
        }

        // ---- Colore d'accento ----
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { IconBadge(Icons.Rounded.Palette) },
            headlineContent = { Text(stringResource(R.string.accent_color)) },
            supportingContent = {
                Text(
                    when {
                        s.accentColor == 0 -> stringResource(R.string.accent_dynamic_desc)
                        isCustom -> stringResource(R.string.custom_m)
                        else -> Accents.describe(s.accentColor) ?: ""
                    }
                )
            },
        )
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val dynamicPrimary = remember(dark) {
                (if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)).primary
            }
            Swatch(
                fill = SolidBrush(dynamicPrimary), base = dynamicPrimary,
                selected = s.accentColor == 0, label = stringResource(R.string.dynamic), icon = Icons.Rounded.AutoAwesome,
                onClick = { expanded = null; onUpdate { it.copy(accentColor = 0) } },
            )
            Accents.families.forEach { f ->
                val c = Color(f.base)
                Swatch(
                    fill = SolidBrush(c), base = c,
                    selected = currentFamily == f, label = stringResource(f.name),
                    onClick = {
                        expanded = f.id
                        // Al primo tocco applica il colore standard; le sfumature si scelgono sotto
                        if (currentFamily != f) onUpdate { it.copy(accentColor = f.base) }
                    },
                )
            }
            Swatch(
                fill = Brush.sweepGradient(hueStops), base = Color.DarkGray,
                selected = isCustom, label = stringResource(R.string.custom_m), icon = Icons.Rounded.Colorize,
                onClick = { expanded = CUSTOM },
            )
        }

        AnimatedContent(
            targetState = expanded,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "accentPanel",
        ) { panel ->
            when (panel) {
                null -> Box(Modifier.height(0.dp))
                CUSTOM -> HuePicker(
                    initialHue = if (isCustom) SeedScheme.hueOf(Color(s.accentColor)) else 210f,
                    onPick = { argb -> onUpdate { it.copy(accentColor = argb) } },
                )
                else -> Accents.families.firstOrNull { it.id == panel }?.let { f ->
                    ShadeRow(f, selected = s.accentColor) { argb -> onUpdate { it.copy(accentColor = argb) } }
                }
            }
        }
    }
}

@Composable
private fun ShadeRow(family: AccentFamily, selected: Int, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
        Text(
            stringResource(R.string.shades_of, stringResource(family.name).lowercase()),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            family.variants.forEach { (name, argb) ->
                val c = Color(argb)
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(60.dp)) {
                    Swatch(
                        fill = SolidBrush(c), base = c, size = 44.dp,
                        selected = selected == argb, label = stringResource(R.string.color_with_shade, stringResource(family.name), stringResource(name)),
                        onClick = { onPick(argb) },
                    )
                    Text(
                        stringResource(name),
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

/** Selettore di tinta: traccia arcobaleno e cursore disegnati insieme, quindi allineati. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HuePicker(initialHue: Float, onPick: (Int) -> Unit) {
    var hue by remember { mutableFloatStateOf(initialHue) }
    val thumbSize = 28.dp
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
        Text(stringResource(R.string.custom_hue), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = hue,
            onValueChange = { hue = it },
            onValueChangeFinished = { onPick(SeedScheme.fromHue(hue).toArgb()) },
            valueRange = 0f..360f,
            thumb = {
                val c = SeedScheme.fromHue(hue)
                Box(
                    Modifier.size(thumbSize)
                        .border(3.dp, Color.White, CircleShape)
                        .padding(3.dp)
                        .background(c, CircleShape)
                )
            },
            track = {
                // La traccia è rientrata di metà cursore: il centro del cursore cade sulla tinta giusta
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = thumbSize / 2).height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Brush.horizontalGradient(hueStops))
                )
            },
        )
    }
}

private val hueStops: List<Color> by lazy { (0..24).map { SeedScheme.fromHue(it * 15f) } }

private fun SolidBrush(c: Color) = Brush.linearGradient(listOf(c, c))

@Composable
private fun Swatch(
    fill: Brush,
    base: Color,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    size: Dp = 48.dp,
) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .border(if (selected) 3.dp else 0.dp, if (selected) cs.onSurface else Color.Transparent, CircleShape)
            .padding(if (selected) 5.dp else 0.dp)
            .clip(CircleShape)
            .background(fill)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        // Icona chiara su colori scuri e viceversa
        val tint = if (base.luminance() > 0.4f) Color.Black.copy(alpha = 0.8f) else Color.White
        when {
            selected -> Icon(Icons.Rounded.Check, null, tint = tint, modifier = Modifier.size(22.dp))
            icon != null -> Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}
