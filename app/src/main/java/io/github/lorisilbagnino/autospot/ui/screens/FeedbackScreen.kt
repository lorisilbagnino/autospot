package io.github.lorisilbagnino.autospot.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.WifiTetheringOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lorisilbagnino.autospot.data.AppSettings
import io.github.lorisilbagnino.autospot.feedback.AudioChannel
import io.github.lorisilbagnino.autospot.feedback.EventFeedback
import io.github.lorisilbagnino.autospot.feedback.FeedbackEvent
import io.github.lorisilbagnino.autospot.feedback.FeedbackPlayer
import io.github.lorisilbagnino.autospot.feedback.SoundPreset
import io.github.lorisilbagnino.autospot.feedback.SoundPresets
import io.github.lorisilbagnino.autospot.feedback.VibrationPresets
import io.github.lorisilbagnino.autospot.ui.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackScreen(vm: MainViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    fun updateEvent(e: FeedbackEvent, f: (EventFeedback) -> EventFeedback) =
        vm.update { it.copy(feedback = it.feedback + (e to f(it.feedbackFor(e)))) }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeTopAppBar(
                title = { Text("Suoni e vibrazione") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Indietro") } },
                scrollBehavior = scroll
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item { SectionHeader("Generali") }
            item {
                SettingsGroup {
                    SliderSetting(
                        title = "Intensità dei suoni",
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        value = s.feedbackGlobal.volume, range = 0..100, step = 5,
                        format = { "$it%" },
                        onChange = { v -> vm.update { it.copy(feedbackGlobal = it.feedbackGlobal.copy(volume = v)) } }
                    )
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { IconBadge(Icons.Rounded.Speaker) },
                        headlineContent = { Text("Canale audio") },
                        supportingContent = { Text(s.feedbackGlobal.channel.description) },
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
                        AudioChannel.entries.forEachIndexed { i, ch ->
                            SegmentedButton(
                                selected = s.feedbackGlobal.channel == ch,
                                onClick = { vm.update { it.copy(feedbackGlobal = it.feedbackGlobal.copy(channel = ch)) } },
                                shape = SegmentedButtonDefaults.itemShape(i, AudioChannel.entries.size),
                            ) { Text(ch.title, maxLines = 1) }
                        }
                    }
                    SwitchSetting(
                        title = "Volume minimo garantito",
                        summary = if (s.feedbackGlobal.channel == AudioChannel.NOTIFICATION)
                            "Se il volume del canale è troppo basso lo alza solo durante l'avviso. In silenzioso il canale Notifiche resta muto: scegli Sveglia o Multimediale"
                        else "Se il volume del canale è al minimo o troppo basso, lo alza solo durante l'avviso e poi lo ripristina",
                        icon = Icons.AutoMirrored.Rounded.VolumeDown,
                        checked = s.feedbackGlobal.minVolumeEnabled,
                        onChange = { v -> vm.update { it.copy(feedbackGlobal = it.feedbackGlobal.copy(minVolumeEnabled = v)) } }
                    )
                    if (s.feedbackGlobal.minVolumeEnabled) {
                        SliderSetting(
                            title = "Volume minimo",
                            value = s.feedbackGlobal.minVolume, range = 10..100, step = 10,
                            format = { "$it%" },
                            onChange = { v -> vm.update { it.copy(feedbackGlobal = it.feedbackGlobal.copy(minVolume = v)) } }
                        )
                    }
                    SwitchSetting(
                        title = "Avvisi hotspot solo se immediati",
                        summary = "Niente avviso se l'hotspot si accende o si spegne dopo un ritardo (eviterebbe suoni fuori contesto)",
                        icon = Icons.Rounded.Timer,
                        checked = s.feedbackGlobal.hotspotOnlyImmediate,
                        onChange = { v -> vm.update { it.copy(feedbackGlobal = it.feedbackGlobal.copy(hotspotOnlyImmediate = v)) } }
                    )
                }
            }
            FeedbackEvent.entries.forEach { event ->
                item { SectionHeader(event.title) }
                item { EventCard(event, s) { f -> updateEvent(event, f) } }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventCard(event: FeedbackEvent, s: AppSettings, onUpdate: ((EventFeedback) -> EventFeedback) -> Unit) {
    val ctx = LocalContext.current
    val cfg = s.feedbackFor(event)
    var vibDialog by remember { mutableStateOf(false) }
    var soundDialog by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val uri = res.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
            onUpdate { it.copy(sound = uri?.toString() ?: SoundPreset.NONE) }
        }
    }

    val muted = s.feedbackGlobal.hotspotOnlyImmediate && when (event) {
        FeedbackEvent.HOTSPOT_ON -> s.enableDelaySec > 0
        FeedbackEvent.HOTSPOT_OFF -> s.disableDelaySec > 0
        else -> false
    }

    SettingsGroup {
        SwitchSetting(
            title = "Avviso attivo",
            summary = event.description,
            icon = event.icon(),
            checked = cfg.enabled,
            onChange = { v -> onUpdate { it.copy(enabled = v) } }
        )
        if (!cfg.enabled) return@SettingsGroup
        if (muted) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.tertiary) },
                headlineContent = {
                    Text(
                        "In pausa: è impostato un ritardo. Disattiva \"Avvisi hotspot solo se immediati\" per sentirlo comunque.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
            )
        }
        LinkSetting(
            title = "Vibrazione",
            summary = VibrationPresets.label(cfg.vibration, cfg),
            icon = Icons.Rounded.Vibration,
            onClick = { vibDialog = true }
        )
        if (cfg.vibration == VibrationPresets.CUSTOM) {
            SliderSetting(
                title = "Numero di impulsi",
                value = cfg.customPulses, range = 1..8, step = 1,
                format = { "$it" },
                onChange = { v -> onUpdate { it.copy(customPulses = v) } }
            )
            SliderSetting(
                title = "Durata di ogni impulso",
                value = cfg.customPulseMs, range = 40..1000, step = 20,
                format = { "$it ms" },
                onChange = { v -> onUpdate { it.copy(customPulseMs = v) } }
            )
        }
        LinkSetting(
            title = "Suono",
            summary = soundLabel(ctx, cfg.sound),
            icon = Icons.Rounded.MusicNote,
            onClick = { soundDialog = true }
        )
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { IconBadge(Icons.Rounded.Repeat) },
            headlineContent = { Text("Ripetizioni") },
            trailingContent = {
                SingleChoiceSegmentedButtonRow(Modifier.width(156.dp)) {
                    (1..3).forEach { n ->
                        SegmentedButton(
                            selected = cfg.repeat == n,
                            onClick = { onUpdate { it.copy(repeat = n) } },
                            shape = SegmentedButtonDefaults.itemShape(n - 1, 3),
                            icon = {},
                        ) { Text("$n") }
                    }
                }
            }
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
            FilledTonalButton(onClick = { FeedbackPlayer.launch(ctx, cfg, s.feedbackGlobal) }) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Prova")
            }
        }
    }

    if (vibDialog) {
        val options = listOf(VibrationPresets.NONE to "Nessuna") +
            VibrationPresets.all.map { it.id to it.name } +
            (VibrationPresets.CUSTOM to "Personalizzata")
        ChoiceDialog(
            title = "Vibrazione",
            options = options,
            selected = cfg.vibration,
            onPreview = { id -> FeedbackPlayer.vibrate(ctx, cfg.copy(vibration = id), s.feedbackGlobal) },
            onConfirm = { id -> onUpdate { it.copy(vibration = id) }; vibDialog = false },
            onDismiss = { vibDialog = false },
        )
    }
    if (soundDialog) {
        val system = SoundPreset.isSystemUri(cfg.sound)
        val options = listOf(SoundPreset.NONE to "Nessuno") +
            SoundPresets.all.map { it.id to it.name } +
            ((if (system) cfg.sound else SYSTEM_PICK) to (if (system) soundLabel(ctx, cfg.sound) else "Suono di sistema…"))
        ChoiceDialog(
            title = "Suono",
            options = options,
            selected = cfg.sound,
            onPreview = { id ->
                if (id != SYSTEM_PICK) FeedbackPlayer.launch(ctx, cfg.copy(sound = id, vibration = VibrationPresets.NONE, repeat = 1), s.feedbackGlobal)
            },
            onConfirm = { id ->
                soundDialog = false
                if (id == SYSTEM_PICK) picker.launch(ringtonePicker(cfg.sound))
                else onUpdate { it.copy(sound = id) }
            },
            onDismiss = { soundDialog = false },
            extra = {
                TextButton(onClick = { soundDialog = false; picker.launch(ringtonePicker(cfg.sound)) }) {
                    Icon(Icons.Rounded.LibraryMusic, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scegli dai suoni di sistema")
                }
            }
        )
    }
}

private const val SYSTEM_PICK = "__system_pick__"

private fun ringtonePicker(current: String) = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_ALARM)
    putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Suono avviso")
    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
    if (SoundPreset.isSystemUri(current)) putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(current))
}

private fun soundLabel(ctx: Context, sound: String): String = when {
    sound == SoundPreset.NONE -> "Nessuno"
    SoundPreset.isSystemUri(sound) ->
        runCatching { RingtoneManager.getRingtone(ctx, Uri.parse(sound))?.getTitle(ctx) }.getOrNull() ?: "Suono di sistema"
    else -> SoundPresets.byId(sound)?.name ?: "Nessuno"
}

private fun FeedbackEvent.icon(): ImageVector = when (this) {
    FeedbackEvent.BT_CONNECTED -> Icons.Rounded.Bluetooth
    FeedbackEvent.BT_DISCONNECTED -> Icons.Rounded.BluetoothDisabled
    FeedbackEvent.HOTSPOT_ON -> Icons.Rounded.WifiTethering
    FeedbackEvent.HOTSPOT_OFF -> Icons.Rounded.WifiTetheringOff
}

/** Dialog a scelta singola con anteprima a ogni selezione. */
@Composable
private fun ChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onPreview: (String) -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
) {
    var current by remember { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(options, key = { it.first }) { (id, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { current = id; onPreview(id) }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = current == id, onClick = { current = id; onPreview(id) })
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (extra != null) item { extra() }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(current) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}
