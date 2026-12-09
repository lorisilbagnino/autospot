package io.github.lorisilbagnino.autospot.location

import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.lorisilbagnino.autospot.Graph
import io.github.lorisilbagnino.autospot.R
import java.util.Locale

/**
 * Apre una posizione nell'app di mappe scelta dall'utente (OsmAnd, Organic Maps, Google Maps…)
 * con un intent geo: standard. Le coordinate escono dal telefono solo se lo fa l'app scelta.
 */
object MapLinks {
    private fun coord(v: Double) = String.format(Locale.ROOT, "%.6f", v)

    fun geoIntent(fix: Fix, label: String): Intent {
        val lat = coord(fix.lat)
        val lon = coord(fix.lon)
        return Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode(label)})"))
    }

    fun chooser(fix: Fix, label: String): Intent =
        Intent.createChooser(geoIntent(fix, label), Graph.str(R.string.loc_open_in))

    /** @return false se nessuna app sa aprire la posizione. */
    fun open(ctx: Context, fix: Fix, label: String): Boolean = try {
        ctx.startActivity(chooser(fix, label).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) {
        false
    }
}
