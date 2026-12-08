package io.github.lorisilbagnino.autospot.ui.screens

import io.github.lorisilbagnino.autospot.R
import io.github.lorisilbagnino.autospot.Graph
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 8.dp)
    )
}

/** Gruppo di impostazioni in una card arrotondata (stile Impostazioni Android 16). */
@Composable
fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(vertical = 6.dp), content = content)
    }
}

@Composable
fun IconBadge(
    icon: ImageVector,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    size: Int = 40,
) {
    Box(
        Modifier.size(size.dp).background(container, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = content, modifier = Modifier.size((size * 0.55f).dp))
    }
}

private val transparentItem @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
fun SwitchSetting(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
    summary: String? = null,
    enabled: Boolean = true,
) {
    ListItem(
        modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
        colors = transparentItem,
        leadingContent = icon?.let { { IconBadge(it) } },
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
    )
}

@Composable
fun LinkSetting(
    title: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    summary: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = transparentItem,
        leadingContent = icon?.let { { IconBadge(it) } },
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        trailingContent = trailing ?: { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
    )
}

/** Slider a passi interi con etichetta del valore. Salva al rilascio. */
@Composable
fun SliderSetting(
    title: String,
    value: Int,
    range: IntRange,
    step: Int,
    format: (Int) -> String,
    onChange: (Int) -> Unit,
    icon: ImageVector? = null,
    summary: String? = null,
    enabled: Boolean = true,
) {
    var current by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        ListItem(
            colors = transparentItem,
            leadingContent = icon?.let { { IconBadge(it) } },
            headlineContent = { Text(title) },
            supportingContent = summary?.let { { Text(it) } },
            trailingContent = {
                Text(
                    format(current.roundToInt()),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            },
        )
        Row(Modifier.padding(start = if (icon != null) 72.dp else 16.dp, end = 20.dp)) {
            Slider(
                value = current,
                onValueChange = { current = it },
                onValueChangeFinished = { onChange(current.roundToInt()) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                steps = ((range.last - range.first) / step - 1).coerceAtLeast(0),
                enabled = enabled,
            )
        }
    }
}

/** Slider a scatti su una lista di valori (es. durate non lineari). */
@Composable
fun ChoiceSliderSetting(
    title: String,
    value: Int,
    choices: List<Int>,
    format: (Int) -> String,
    onChange: (Int) -> Unit,
    icon: ImageVector? = null,
    summary: String? = null,
    enabled: Boolean = true,
) {
    val startIndex = choices.indices.minByOrNull { kotlin.math.abs(choices[it] - value) } ?: 0
    var index by remember(value) { mutableFloatStateOf(startIndex.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        ListItem(
            colors = transparentItem,
            leadingContent = icon?.let { { IconBadge(it) } },
            headlineContent = { Text(title) },
            supportingContent = summary?.let { { Text(it) } },
            trailingContent = {
                Text(
                    format(choices[index.roundToInt()]),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            },
        )
        Row(Modifier.padding(start = if (icon != null) 72.dp else 16.dp, end = 20.dp)) {
            Slider(
                value = index,
                onValueChange = { index = it },
                onValueChangeFinished = { onChange(choices[index.roundToInt()]) },
                valueRange = 0f..(choices.size - 1).toFloat(),
                steps = (choices.size - 2).coerceAtLeast(0),
                enabled = enabled,
            )
        }
    }
}

@Composable
fun StatusPill(text: String, color: Color, onColor: Color, icon: ImageVector? = null) {
    Row(
        Modifier.background(color, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, null, tint = onColor, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = onColor)
    }
}

fun formatSeconds(sec: Int): String = when {
    sec == 0 -> Graph.str(R.string.duration_now)
    sec < 60 -> Graph.str(R.string.duration_sec, sec)
    sec % 60 == 0 -> Graph.str(R.string.duration_min, sec / 60)
    else -> Graph.str(R.string.duration_min_sec, sec / 60, sec % 60)
}
