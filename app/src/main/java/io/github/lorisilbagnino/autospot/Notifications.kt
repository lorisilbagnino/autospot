package io.github.lorisilbagnino.autospot

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.lorisilbagnino.autospot.location.MapLinks
import io.github.lorisilbagnino.autospot.location.Trip
import io.github.lorisilbagnino.autospot.ui.MainActivity

object Notifications {
    const val CHANNEL_SERVICE = "service"
    const val CHANNEL_EVENTS = "events"
    const val ID_SERVICE = 1
    private const val ID_EVENT = 2
    private const val ID_PARKING = 3

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SERVICE, Graph.str(R.string.channel_service), NotificationManager.IMPORTANCE_LOW).apply {
                description = Graph.str(R.string.channel_service_desc)
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_EVENTS, Graph.str(R.string.channel_events), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = Graph.str(R.string.channel_events_desc)
            }
        )
    }

    fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun canNotify(context: Context): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= 33)
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        else NotificationManagerCompat.from(context).areNotificationsEnabled()

    @android.annotation.SuppressLint("MissingPermission") // verificato da canNotify()
    fun event(context: Context, title: String, text: String, error: Boolean = false) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL_EVENTS)
            .setSmallIcon(R.drawable.ic_autospot)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .setTimeoutAfter(if (error) 0 else 60_000)
            .setPriority(if (error) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ID_EVENT, n)
        } catch (_: SecurityException) {
        }
    }

    /** "Auto parcheggiata qui", con il pulsante per aprire la posizione nell'app di mappe preferita. */
    @android.annotation.SuppressLint("MissingPermission") // verificato da canNotify()
    fun parking(context: Context, trip: Trip) {
        val end = trip.end ?: return
        if (!canNotify(context)) return
        val label = Graph.str(R.string.loc_my_car, trip.deviceName)
        val open = PendingIntent.getActivity(
            context, ID_PARKING, MapLinks.chooser(end, label),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = end.accuracy?.let { Graph.str(R.string.notif_parking_text, trip.deviceName, it.toInt()) } ?: trip.deviceName
        val n = NotificationCompat.Builder(context, CHANNEL_EVENTS)
            .setSmallIcon(R.drawable.ic_autospot)
            .setContentTitle(Graph.str(R.string.notif_parking))
            .setContentText(text)
            .setContentIntent(openAppIntent(context))
            .addAction(0, Graph.str(R.string.loc_open_in), open)
            .setAutoCancel(true)
            .setSilent(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ID_PARKING, n)
        } catch (_: SecurityException) {
        }
    }
}
