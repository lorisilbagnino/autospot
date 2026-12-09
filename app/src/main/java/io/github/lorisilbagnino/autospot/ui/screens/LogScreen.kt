package io.github.lorisilbagnino.autospot.ui.screens

import io.github.lorisilbagnino.autospot.Graph
import android.text.format.DateFormat
import androidx.compose.ui.res.stringResource
import io.github.lorisilbagnino.autospot.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import android.content.Intent
import io.github.lorisilbagnino.autospot.data.Diagnostics
import io.github.lorisilbagnino.autospot.ui.startSafely
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lorisilbagnino.autospot.data.LogEvent
import io.github.lorisilbagnino.autospot.data.LogLevel
import io.github.lorisilbagnino.autospot.ui.MainViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val all by vm.events.collectAsStateWithLifecycle()
    var showDetails by rememberSaveable { mutableStateOf(true) }
    val events = if (showDetails) all else all.filter { it.level != LogLevel.DEBUG }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.event_log)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = { showDetails = !showDetails }) {
                        Icon(
                            if (showDetails) Icons.Rounded.UnfoldLess else Icons.Rounded.UnfoldMore,
                            stringResource(if (showDetails) R.string.log_hide_details else R.string.log_show_details)
                        )
                    }
                    if (all.isNotEmpty()) {
                        IconButton(onClick = {
                            val text = Diagnostics.header(ctx, vm.settings.value)
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_SUBJECT, "Autospot log")
                                .putExtra(Intent.EXTRA_TEXT, text)
                            ctx.startSafely(Intent.createChooser(send, ctx.getString(R.string.log_share)))
                        }) { Icon(Icons.Rounded.Share, stringResource(R.string.log_share)) }
                        IconButton(onClick = vm::clearLog) { Icon(Icons.Rounded.DeleteSweep, stringResource(R.string.clear)) }
                    }
                },
                scrollBehavior = scroll
            )
        }
    ) { padding ->
        if (events.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconBadge(Icons.Rounded.History, size = 72)
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.no_events), style = MaterialTheme.typography.titleMedium)
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding).navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                items(events, key = { "${it.time}-${it.message.hashCode()}" }) { EventRow(it, showDate = true) }
            }
        }
    }
}

@Composable
fun EventRow(event: LogEvent, showDate: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    if (event.level == LogLevel.DEBUG) {
        // Riga tecnica: compatta e in tono minore
        Row(Modifier.fillMaxWidth().padding(start = 58.dp, end = 16.dp, top = 2.dp, bottom = 2.dp)) {
            Text(
                "${formatTime(event.time, showDate)}  ${event.message}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = cs.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
        return
    }
    val (icon, tint) = when (event.level) {
        LogLevel.SUCCESS -> Icons.Rounded.CheckCircle to cs.primary
        LogLevel.WARNING -> Icons.Rounded.Warning to cs.tertiary
        LogLevel.ERROR -> Icons.Rounded.Error to cs.error
        else -> Icons.Rounded.Info to cs.onSurfaceVariant
    }
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)) },
        headlineContent = { Text(event.message, style = MaterialTheme.typography.bodyMedium) },
        supportingContent = { Text(formatTime(event.time, showDate), style = MaterialTheme.typography.labelSmall) },
    )
}

private fun formatTime(time: Long, showDate: Boolean): String {
    val today = Calendar.getInstance()
    val cal = Calendar.getInstance().apply { timeInMillis = time }
    val sameDay = today.get(Calendar.YEAR) == cal.get(Calendar.YEAR) && today.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
    val locale = Locale.getDefault()
    val skeleton = if (sameDay || !showDate) "HHmmss" else "dMMMHHmmss"
    val text = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(Date(time))
    return if (sameDay && showDate) Graph.str(R.string.today_at, text) else text
}
