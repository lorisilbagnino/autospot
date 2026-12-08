package io.github.lorisilbagnino.autospot.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.lorisilbagnino.autospot.AppLinks
import io.github.lorisilbagnino.autospot.R
import io.github.lorisilbagnino.autospot.ui.Language
import io.github.lorisilbagnino.autospot.ui.SystemIntents
import io.github.lorisilbagnino.autospot.ui.startSafely
import java.util.Locale

@Composable
fun LanguageSettings() {
    val ctx = LocalContext.current
    var current by remember { mutableStateOf(Language.current(ctx)) }
    var dialog by remember { mutableStateOf(false) }
    val systemName = Locale.getDefault().let { it.getDisplayLanguage(it).replaceFirstChar { c -> c.titlecase(it) } }

    SettingsGroup {
        if (Language.supported) {
            LinkSetting(
                title = stringResource(R.string.app_language),
                summary = current?.let { Language.displayName(it) } ?: stringResource(R.string.language_system),
                icon = Icons.Rounded.Language,
                onClick = { dialog = true },
            )
        } else {
            LinkSetting(
                title = stringResource(R.string.app_language),
                summary = stringResource(R.string.language_unsupported),
                icon = Icons.Rounded.Language,
                onClick = {},
                trailing = {},
            )
        }
        LinkSetting(
            title = stringResource(R.string.help_translate),
            summary = stringResource(R.string.help_translate_desc),
            icon = Icons.Rounded.Translate,
            onClick = { ctx.startSafely(SystemIntents.web(AppLinks.TRANSLATE)) },
            trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
        )
    }

    if (dialog) {
        val options = listOf<String?>(null) + Language.available(ctx).sortedBy { Language.displayName(it) }
        var selected by remember { mutableStateOf(current) }
        AlertDialog(
            onDismissRequest = { dialog = false },
            icon = { Icon(Icons.Rounded.Language, null) },
            title = { Text(stringResource(R.string.app_language)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(options) { tag ->
                        Row(
                            Modifier.fillMaxWidth().clickable { selected = tag }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected == tag, onClick = { selected = tag })
                            Text(
                                tag?.let { Language.displayName(it) }
                                    ?: stringResource(R.string.language_system_current, systemName),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = false
                    if (selected != current) {
                        current = selected
                        Language.set(ctx, selected) // il sistema ricrea l'activity nella nuova lingua
                    }
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}
