package io.github.lorisilbagnino.autospot.location

import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.R
import java.io.OutputStream
import java.text.DateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

/**
 * Esportazione in GPX 1.1 (OsmAnd, Organic Maps, Google Earth, Strava, QGIS…):
 * partenza e parcheggio come punti (wpt), il tragitto come traccia (trk).
 */
object GpxExporter {

    fun write(out: OutputStream, trips: List<Trip>, store: TripStore) {
        val w = out.bufferedWriter(Charsets.UTF_8)
        w.write("""<?xml version="1.0" encoding="UTF-8"?>""")
        w.newLine()
        w.write("""<gpx version="1.1" creator="Autospot" xmlns="http://www.topografix.com/GPX/1/1">""")
        w.newLine()
        w.write("  <metadata><name>Autospot</name><time>${Instant.now()}</time></metadata>\n")
        for (t in trips) {
            val title = "${t.deviceName} – ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(t.startTime))}"
            t.start?.let { waypoint(w, it, Graph.str(R.string.loc_departure_of, title), "departure") }
            t.end?.let { waypoint(w, it, Graph.str(R.string.loc_parking_of, title), "parking") }
        }
        for (t in trips) {
            val points = store.points(t.id)
            if (points.isEmpty()) continue
            val title = "${t.deviceName} – ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(t.startTime))}"
            w.write("  <trk><name>${esc(title)}</name><trkseg>\n")
            for (p in points) {
                w.write("    <trkpt lat=\"${c(p.lat)}\" lon=\"${c(p.lon)}\">")
                p.altitude?.let { w.write("<ele>${String.format(Locale.ROOT, "%.1f", it)}</ele>") }
                w.write("<time>${Instant.ofEpochMilli(p.time)}</time></trkpt>\n")
            }
            w.write("  </trkseg></trk>\n")
        }
        w.write("</gpx>\n")
        w.flush()
    }

    private fun waypoint(w: java.io.Writer, f: Fix, name: String, type: String) {
        w.write("  <wpt lat=\"${c(f.lat)}\" lon=\"${c(f.lon)}\"><time>${Instant.ofEpochMilli(f.time)}</time>")
        w.write("<name>${esc(name)}</name><type>$type</type></wpt>\n")
    }

    private fun c(v: Double) = String.format(Locale.ROOT, "%.7f", v)

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun fileName(trip: Trip?): String {
        val time = trip?.startTime ?: System.currentTimeMillis()
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.ROOT).format(Date(time))
        return if (trip == null) "autospot-trips-$stamp.gpx" else "autospot-trip-$stamp.gpx"
    }
}
