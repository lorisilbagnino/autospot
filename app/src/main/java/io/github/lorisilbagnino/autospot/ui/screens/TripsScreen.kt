package io.github.lorisilbagnino.autospot.ui.screens

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.R
import io.github.lorisilbagnino.autospot.location.Fix
import io.github.lorisilbagnino.autospot.location.GpxExporter
import io.github.lorisilbagnino.autospot.location.MapLinks
import io.github.lorisilbagnino.autospot.location.TrackPoint
import io.github.lorisilbagnino.autospot.location.Trip
import io.github.lorisilbagnino.autospot.ui.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos

/** Esporta in GPX i tragitti scelti (null = tutti) nel file indicato dall'utente. */
@Composable
private fun rememberGpxExport(vm: MainViewModel, tripId: Long?): (String) -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val trips = tripId?.let { listOfNotNull(Graph.trips.trip(it)) } ?: Graph.trips.trips()
                    ctx.contentResolver.openOutputStream(uri)?.use { GpxExporter.write(it, trips, Graph.trips) } != null
                }.getOrDefault(false)
            }
            vm.message(Graph.str(if (ok) R.string.loc_export_done else R.string.loc_export_failed))
        }
    }
    return { name -> launcher.launch(name) }
}

/**
 * Scheda "Tragitti": ultimo parcheggio e tragitti registrati.
 * @param onBack null quando è una scheda della barra in basso (niente freccia indietro).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripsScreen(vm: MainViewModel, onBack: (() -> Unit)?, onOpenTrip: (Long) -> Unit, onOpenSettings: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val version by Graph.trips.version.collectAsStateWithLifecycle()
    val data by produceState<Pair<List<Trip>, Trip?>?>(null, version) {
        value = withContext(Dispatchers.IO) { Graph.trips.trips() to Graph.trips.lastParking() }
    }
    val export = rememberGpxExport(vm, null)
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val trips = data?.first

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.loc_trips)) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    if (!trips.isNullOrEmpty()) {
                        IconButton(onClick = { export(GpxExporter.fileName(null)) }) {
                            Icon(Icons.Rounded.FileDownload, stringResource(R.string.loc_export_all))
                        }
                    }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, stringResource(R.string.loc_title)) }
                },
                scrollBehavior = scroll,
            )
        }
    ) { padding ->
        val (list, lastParking) = data ?: return@Scaffold
        val enabled = settings.location.enabled
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).let { if (onBack != null) it.navigationBarsPadding() else it },
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!enabled) {
                item { RecordingOffCard(onOpenSettings) }
            }
            if (enabled || lastParking != null) {
                item { ParkingCard(lastParking, onOpenTrips = null, onError = { vm.message(it) }) }
            }
            if (list.isEmpty()) {
                if (enabled) item {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        IconBadge(Icons.Rounded.Route, size = 72)
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.loc_no_trips), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.loc_no_trips_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                item { SectionHeader(stringResource(R.string.loc_history)) }
                items(list, key = { it.id }) { t ->
                    ListItem(
                        modifier = Modifier.clickable { onOpenTrip(t.id) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { IconBadge(if (t.pointCount > 1) Icons.Rounded.Route else Icons.Rounded.LocalParking) },
                        headlineContent = { Text("${formatDateTime(t.startTime)} · ${t.deviceName}") },
                        supportingContent = { Text(tripSummary(t)) },
                        trailingContent = if (t.pinned) { { Icon(Icons.Rounded.PushPin, stringResource(R.string.loc_pinned)) } } else null,
                    )
                }
            }
        }
    }
}

/** Registrazione spenta: spiega la funzione e porta alle impostazioni per attivarla. */
@Composable
private fun RecordingOffCard(onOpenSettings: () -> Unit) {
    SettingsGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { IconBadge(Icons.Rounded.LocationOff) },
            headlineContent = { Text(stringResource(R.string.loc_off_title)) },
            supportingContent = { Text(stringResource(R.string.loc_off_desc)) },
        )
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.End) {
            FilledTonalButton(onClick = onOpenSettings) { Text(stringResource(R.string.loc_turn_on)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailScreen(vm: MainViewModel, tripId: Long, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by Graph.trips.version.collectAsStateWithLifecycle()
    val data by produceState<Pair<Trip, List<TrackPoint>>?>(null, version, tripId) {
        value = withContext(Dispatchers.IO) { Graph.trips.trip(tripId)?.let { it to Graph.trips.points(tripId) } }
    }
    val export = rememberGpxExport(vm, tripId)
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val trip = data?.first

    fun openInMaps(fix: Fix, label: String) {
        if (!MapLinks.open(ctx, fix, label)) vm.message(Graph.str(R.string.loc_no_map_app))
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeTopAppBar(
                title = { Text(trip?.let { formatDateTime(it.startTime) } ?: "") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    if (trip != null) {
                        IconButton(onClick = { scope.launch(Dispatchers.IO) { Graph.trips.setPinned(trip.id, !trip.pinned) } }) {
                            Icon(
                                if (trip.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                stringResource(if (trip.pinned) R.string.loc_unpin else R.string.loc_pin)
                            )
                        }
                        IconButton(onClick = { export(GpxExporter.fileName(trip)) }) {
                            Icon(Icons.Rounded.FileDownload, stringResource(R.string.loc_export))
                        }
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, stringResource(R.string.loc_delete)) }
                    }
                },
                scrollBehavior = scroll,
            )
        }
    ) { padding ->
        val (t, points) = data ?: return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (points.size > 1) {
                item { SettingsGroup { TrackCanvas(points, t.start, t.end) } }
            }
            item {
                SettingsGroup {
                    InfoRow(stringResource(R.string.loc_device), t.deviceName)
                    InfoRow(stringResource(R.string.loc_duration), t.endTime?.let { formatDuration(it - t.startTime) } ?: stringResource(R.string.loc_in_progress))
                    if (t.pointCount > 0) {
                        InfoRow(stringResource(R.string.loc_distance), stringResource(R.string.loc_km, t.distanceM / 1000))
                        t.endTime?.let { end ->
                            val h = (end - t.startTime) / 3_600_000.0
                            if (h > 0.01 && t.distanceM > 0) InfoRow(stringResource(R.string.loc_avg_speed), stringResource(R.string.loc_kmh, t.distanceM / 1000 / h))
                        }
                        InfoRow(stringResource(R.string.loc_points), t.pointCount.toString())
                    }
                }
            }
            item {
                SettingsGroup {
                    PlaceRow(
                        Icons.Rounded.Flag, stringResource(R.string.loc_departure), t.start, formatTime(t.startTime),
                        onOpen = { openInMaps(it, Graph.str(R.string.loc_departure_of, t.deviceName)) }
                    )
                    PlaceRow(
                        Icons.Rounded.LocalParking, stringResource(R.string.loc_parking), t.end, t.endTime?.let { formatTime(it) },
                        onOpen = { openInMaps(it, Graph.str(R.string.loc_my_car, t.deviceName)) }
                    )
                }
            }
        }
    }

    if (confirmDelete && trip != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.Delete, null) },
            title = { Text(stringResource(R.string.loc_delete_trip)) },
            text = { Text(stringResource(R.string.loc_delete_trip_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        withContext(Dispatchers.IO) { Graph.trips.deleteTrip(trip.id) }
                        onBack()
                    }
                }) { Text(stringResource(R.string.loc_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(label, style = MaterialTheme.typography.bodyMedium) },
        trailingContent = { Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) },
    )
}

@Composable
private fun PlaceRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, fix: Fix?, time: String?, onOpen: (Fix) -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { IconBadge(icon) },
        headlineContent = { Text(title) },
        supportingContent = {
            Text(
                when {
                    fix == null -> stringResource(R.string.loc_not_recorded)
                    fix.accuracy != null -> listOfNotNull(time, stringResource(R.string.loc_accuracy, fix.accuracy.toInt())).joinToString(" · ")
                    else -> time.orEmpty()
                }
            )
        },
        trailingContent = fix?.let {
            {
                FilledTonalButton(onClick = { onOpen(it) }) {
                    Icon(Icons.Rounded.Map, null)
                    Spacer(Modifier.padding(start = 4.dp))
                    Text(stringResource(R.string.loc_open_in))
                }
            }
        },
    )
}

/** Tracciato disegnato senza mappa di sfondo (l'app non scarica mappe: niente permesso INTERNET). */
@Composable
private fun TrackCanvas(points: List<TrackPoint>, start: Fix?, end: Fix?) {
    val line = MaterialTheme.colorScheme.primary
    val startColor = MaterialTheme.colorScheme.tertiary
    val endColor = MaterialTheme.colorScheme.error
    Canvas(Modifier.fillMaxWidth().aspectRatio(1.3f).padding(20.dp)) {
        val lats = points.map { it.lat } + listOfNotNull(start?.lat, end?.lat)
        val lons = points.map { it.lon } + listOfNotNull(start?.lon, end?.lon)
        val minLat = lats.min(); val maxLat = lats.max()
        val minLon = lons.min(); val maxLon = lons.max()
        val k = cos(Math.toRadians((minLat + maxLat) / 2))
        val w = (maxLon - minLon) * k
        val h = maxLat - minLat
        // Area minima di ~150 m: da fermi le piccole oscillazioni del GPS non sembrano un percorso
        val scale = minOf(size.width / maxOf(w, MIN_SPAN_DEG), size.height / maxOf(h, MIN_SPAN_DEG)).toFloat()
        val ox = (size.width - (w * scale).toFloat()) / 2
        val oy = (size.height - (h * scale).toFloat()) / 2
        fun p(lat: Double, lon: Double) = Offset(
            ox + ((lon - minLon) * k * scale).toFloat(),
            oy + ((maxLat - lat) * scale).toFloat()
        )
        val path = Path()
        points.forEachIndexed { i, pt ->
            val o = p(pt.lat, pt.lon)
            if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
        }
        drawPath(path, line, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        (start ?: points.first().let { Fix(it.lat, it.lon, null, it.time) }).let { drawCircle(startColor, 7.dp.toPx(), p(it.lat, it.lon)) }
        (end ?: points.last().let { Fix(it.lat, it.lon, null, it.time) }).let { drawCircle(endColor, 7.dp.toPx(), p(it.lat, it.lon)) }
    }
}

private const val MIN_SPAN_DEG = 0.0014

fun tripSummary(t: Trip): String = listOfNotNull(
    t.endTime?.let { formatDuration(it - t.startTime) } ?: Graph.str(R.string.loc_in_progress),
    if (t.pointCount > 0) Graph.str(R.string.loc_km, t.distanceM / 1000) else null,
    if (t.end != null) Graph.str(R.string.loc_parking) else null,
).joinToString(" · ")

fun formatDateTime(time: Long): String = DateUtils.formatDateTime(
    Graph.localeContext(), time,
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY
)

fun formatTime(time: Long): String = DateUtils.formatDateTime(Graph.localeContext(), time, DateUtils.FORMAT_SHOW_TIME)

fun formatDuration(ms: Long): String {
    val min = (ms / 60_000).coerceAtLeast(0)
    return if (min < 60) Graph.str(R.string.duration_min, min.toInt()) else Graph.str(R.string.loc_hours_min, (min / 60).toInt(), (min % 60).toInt())
}
