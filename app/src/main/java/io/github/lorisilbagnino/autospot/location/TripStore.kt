package io.github.lorisilbagnino.autospot.location

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.location.Location
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** Una posizione salvata (partenza o parcheggio). */
data class Fix(val lat: Double, val lon: Double, val accuracy: Float?, val time: Long) {
    companion object {
        fun of(l: Location) = Fix(l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy else null, l.time)
    }
}

data class TrackPoint(
    val time: Long,
    val lat: Double,
    val lon: Double,
    val accuracy: Float?,
    val altitude: Double? = null,
    val speed: Float? = null,
    val bearing: Float? = null,
)

data class Trip(
    val id: Long,
    val deviceAddress: String,
    val deviceName: String,
    val status: Int,
    val startTime: Long,
    val endTime: Long?,
    val start: Fix?,
    val end: Fix?,
    val distanceM: Double,
    val pointCount: Int,
    val pinned: Boolean,
) {
    val closed get() = status == STATUS_CLOSED

    companion object {
        const val STATUS_OPEN = 0
        /** Auto scollegata: parcheggio in attesa di conferma. */
        const val STATUS_PENDING = 1
        const val STATUS_CLOSED = 2
    }
}

/**
 * Archivio locale delle posizioni (SQLite). Il file sta in [Context.getNoBackupFilesDir], che Android
 * non copia mai nei backup, oppure, se l'utente lo sceglie, nella cartella normale dei database.
 * Nessun dato esce dal dispositivo: l'app non ha nemmeno il permesso INTERNET.
 */
class TripStore(context: Context) {
    private val ctx = context.applicationContext
    private var helper: Helper? = null

    private val _version = MutableStateFlow(0L)
    /** Cambia a ogni modifica: le schermate lo usano per ricaricare i dati. */
    val version: StateFlow<Long> = _version.asStateFlow()
    private fun changed() { _version.value++ }

    private fun backupFile() = ctx.getDatabasePath(NAME)
    private fun privateFile() = File(ctx.noBackupFilesDir, NAME)

    /** Il file attuale: quello esistente, altrimenti escluso dai backup (scelta predefinita). */
    private fun currentFile(): File = if (backupFile().exists() && !privateFile().exists()) backupFile() else privateFile()

    @Synchronized
    private fun db(): SQLiteDatabase {
        val h = helper ?: Helper(ctx, currentFile().absolutePath).also { helper = it }
        return h.writableDatabase
    }

    /** Sposta l'archivio dentro o fuori dai backup di Android. */
    @Synchronized
    fun setIncludedInBackup(include: Boolean) {
        val from = currentFile()
        val to = if (include) backupFile() else privateFile()
        if (from == to) return
        helper?.close()
        helper = null
        if (from.exists()) {
            to.parentFile?.mkdirs()
            from.copyTo(to, overwrite = true)
            listOf("", "-journal", "-wal", "-shm").forEach { File(from.path + it).delete() }
        }
        changed()
    }

    fun sizeBytes(): Long = listOf("", "-journal", "-wal").sumOf { File(currentFile().path + it).length() }

    // -------------------------------------------------------------------------------------------
    // Scrittura
    // -------------------------------------------------------------------------------------------

    fun createTrip(address: String, name: String, time: Long): Long {
        val id = db().insert("trips", null, ContentValues().apply {
            put("device_address", address.uppercase())
            put("device_name", name)
            put("status", Trip.STATUS_OPEN)
            put("start_time", time)
            put("last_time", time)
        })
        changed()
        return id
    }

    fun setStart(id: Long, fix: Fix) {
        db().update("trips", ContentValues().apply {
            put("start_lat", fix.lat); put("start_lon", fix.lon); putNullable("start_acc", fix.accuracy)
        }, "id = ?", arrayOf(id.toString()))
        changed()
    }

    fun addPoints(id: Long, points: List<TrackPoint>, distanceDeltaM: Double) {
        if (points.isEmpty()) return
        val db = db()
        db.beginTransaction()
        try {
            for (p in points) {
                db.insert("points", null, ContentValues().apply {
                    put("trip_id", id); put("time", p.time); put("lat", p.lat); put("lon", p.lon)
                    putNullable("acc", p.accuracy)
                    p.altitude?.let { put("alt", it) }
                    p.speed?.let { put("speed", it) }
                    p.bearing?.let { put("bearing", it) }
                })
            }
            db.execSQL(
                "UPDATE trips SET point_count = point_count + ?, distance = distance + ?, last_time = ? WHERE id = ?",
                arrayOf<Any>(points.size, distanceDeltaM, points.last().time, id)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changed()
    }

    /** Auto scollegata: salva la posizione di parcheggio, da confermare. */
    fun setPendingEnd(id: Long, fix: Fix?, time: Long) {
        db().update("trips", ContentValues().apply {
            put("status", Trip.STATUS_PENDING)
            put("end_time", time)
            if (fix != null) {
                put("end_lat", fix.lat); put("end_lon", fix.lon); putNullable("end_acc", fix.accuracy)
            } else {
                putNull("end_lat"); putNull("end_lon"); putNull("end_acc")
            }
        }, "id = ?", arrayOf(id.toString()))
        changed()
    }

    /** L'auto si è ricollegata prima della conferma: il tragitto continua. */
    fun reopen(id: Long) {
        db().update("trips", ContentValues().apply {
            put("status", Trip.STATUS_OPEN)
            putNull("end_time"); putNull("end_lat"); putNull("end_lon"); putNull("end_acc")
        }, "id = ?", arrayOf(id.toString()))
        changed()
    }

    fun close(id: Long) {
        db().update("trips", ContentValues().apply { put("status", Trip.STATUS_CLOSED) }, "id = ?", arrayOf(id.toString()))
        changed()
    }

    /**
     * Chiude i tragitti rimasti a metà (app chiusa dal sistema, telefono riavviato):
     * parcheggi in attesa da più di [confirmMs] e tragitti aperti fermi da più di [idleMs].
     * Un tragitto aperto senza parcheggio prende come fine l'ultimo punto registrato.
     */
    fun closeStale(now: Long, confirmMs: Long, idleMs: Long, exceptId: Long? = null) {
        val db = db()
        db.execSQL(
            "UPDATE trips SET status = ${Trip.STATUS_CLOSED} WHERE status = ${Trip.STATUS_PENDING} AND end_time < ? AND id != ?",
            arrayOf<Any>(now - confirmMs, exceptId ?: -1)
        )
        // Numeri scritti nella query: rawQuery passa i parametri come testo e SQLite confronterebbe male
        val stale = db.rawQuery(
            "SELECT id, last_time FROM trips WHERE status = ${Trip.STATUS_OPEN} AND last_time < ${now - idleMs} AND id != ${exceptId ?: -1}",
            null
        ).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0) to c.getLong(1)) } }
        for ((id, last) in stale) {
            val lastPoint = db.rawQuery(
                "SELECT lat, lon, acc FROM points WHERE trip_id = ? ORDER BY time DESC LIMIT 1", arrayOf(id.toString())
            ).use { c -> if (c.moveToFirst()) Triple(c.getDouble(0), c.getDouble(1), c.floatOrNull(2)) else null }
            db.update("trips", ContentValues().apply {
                put("status", Trip.STATUS_CLOSED)
                put("end_time", last)
                lastPoint?.let { (lat, lon, acc) -> put("end_lat", lat); put("end_lon", lon); putNullable("end_acc", acc) }
            }, "id = ?", arrayOf(id.toString()))
        }
        changed()
    }

    fun setPinned(id: Long, pinned: Boolean) {
        db().update("trips", ContentValues().apply { put("pinned", if (pinned) 1 else 0) }, "id = ?", arrayOf(id.toString()))
        changed()
    }

    fun deleteTrip(id: Long) {
        val db = db()
        db.delete("points", "trip_id = ?", arrayOf(id.toString()))
        db.delete("trips", "id = ?", arrayOf(id.toString()))
        changed()
    }

    @Synchronized
    fun deleteAll() {
        helper?.close()
        helper = null
        listOf(privateFile(), backupFile()).forEach { f ->
            listOf("", "-journal", "-wal", "-shm").forEach { File(f.path + it).delete() }
        }
        changed()
    }

    /** Cancella i tragitti più vecchi oltre i limiti di tempo e spazio (esclusi i preferiti e quelli in corso). */
    fun applyRetention(retentionDays: Int, maxMb: Int, now: Long = System.currentTimeMillis()) {
        val db = db()
        var deleted = 0
        if (retentionDays > 0) {
            val cutoff = now - retentionDays * 86_400_000L
            val ids = idsWhere("status = ${Trip.STATUS_CLOSED} AND pinned = 0 AND COALESCE(end_time, start_time) < $cutoff")
            ids.forEach { deleteTrip(it) }
            deleted += ids.size
        }
        if (deleted > 0) db.execSQL("VACUUM")
        if (maxMb > 0) {
            val max = maxMb * 1024L * 1024L
            while (sizeBytes() > max) {
                val oldest = idsWhere("status = ${Trip.STATUS_CLOSED} AND pinned = 0 ORDER BY start_time ASC LIMIT 5")
                if (oldest.isEmpty()) break
                oldest.forEach { deleteTrip(it) }
                db.execSQL("VACUUM")
            }
        }
    }

    private fun idsWhere(where: String, vararg args: String): List<Long> =
        db().rawQuery("SELECT id FROM trips WHERE $where", args).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }

    // -------------------------------------------------------------------------------------------
    // Lettura
    // -------------------------------------------------------------------------------------------

    fun trips(): List<Trip> = query("1 ORDER BY start_time DESC")

    fun trip(id: Long): Trip? = query("id = ?", id.toString()).firstOrNull()

    /** Tragitto aperto o in attesa per il dispositivo, attivo negli ultimi [maxIdleMs]. */
    fun resumable(address: String, now: Long, maxIdleMs: Long): Trip? =
        query(
            "device_address = ? AND status != ${Trip.STATUS_CLOSED} AND COALESCE(end_time, last_time) > ${now - maxIdleMs} ORDER BY start_time DESC LIMIT 1",
            address.uppercase()
        ).firstOrNull()

    /** Ultimo parcheggio confermato. */
    fun lastParking(): Trip? =
        query("status = ${Trip.STATUS_CLOSED} AND end_lat IS NOT NULL ORDER BY end_time DESC LIMIT 1").firstOrNull()

    fun points(id: Long): List<TrackPoint> =
        db().rawQuery(
            "SELECT time, lat, lon, acc, alt, speed, bearing FROM points WHERE trip_id = ? ORDER BY time", arrayOf(id.toString())
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    TrackPoint(
                        c.getLong(0), c.getDouble(1), c.getDouble(2), c.floatOrNull(3),
                        if (c.isNull(4)) null else c.getDouble(4), c.floatOrNull(5), c.floatOrNull(6)
                    )
                )
            }
        }

    private fun query(where: String, vararg args: String): List<Trip> =
        db().rawQuery(
            "SELECT id, device_address, device_name, status, start_time, end_time, start_lat, start_lon, start_acc, " +
                "end_lat, end_lon, end_acc, distance, point_count, pinned, last_time FROM trips WHERE $where", args
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val endTime = if (c.isNull(5)) null else c.getLong(5)
                    add(
                        Trip(
                            id = c.getLong(0),
                            deviceAddress = c.getString(1),
                            deviceName = c.getString(2),
                            status = c.getInt(3),
                            startTime = c.getLong(4),
                            endTime = endTime,
                            start = if (c.isNull(6)) null else Fix(c.getDouble(6), c.getDouble(7), c.floatOrNull(8), c.getLong(4)),
                            end = if (c.isNull(9)) null else Fix(c.getDouble(9), c.getDouble(10), c.floatOrNull(11), endTime ?: c.getLong(15)),
                            distanceM = c.getDouble(12),
                            pointCount = c.getInt(13),
                            pinned = c.getInt(14) != 0,
                        )
                    )
                }
            }
        }

    private class Helper(context: Context, path: String) : SQLiteOpenHelper(context, path, null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE trips (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    device_address TEXT NOT NULL,
                    device_name TEXT NOT NULL,
                    status INTEGER NOT NULL,
                    start_time INTEGER NOT NULL,
                    end_time INTEGER,
                    last_time INTEGER NOT NULL,
                    start_lat REAL, start_lon REAL, start_acc REAL,
                    end_lat REAL, end_lon REAL, end_acc REAL,
                    distance REAL NOT NULL DEFAULT 0,
                    point_count INTEGER NOT NULL DEFAULT 0,
                    pinned INTEGER NOT NULL DEFAULT 0
                )"""
            )
            db.execSQL(
                """CREATE TABLE points (
                    trip_id INTEGER NOT NULL,
                    time INTEGER NOT NULL,
                    lat REAL NOT NULL, lon REAL NOT NULL, acc REAL,
                    alt REAL, speed REAL, bearing REAL
                )"""
            )
            db.execSQL("CREATE INDEX points_trip ON points (trip_id, time)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    }

    companion object {
        private const val NAME = "locations.db"
    }
}

private fun ContentValues.putNullable(key: String, value: Float?) = if (value == null) putNull(key) else put(key, value)
private fun Cursor.floatOrNull(i: Int): Float? = if (isNull(i)) null else getFloat(i)
