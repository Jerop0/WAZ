package com.wadhakkir.feature.reminder.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wadhakkir.MainActivity
import com.wadhakkir.R
import com.wadhakkir.core.notifications.AlertChannel
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.feature.reminder.domain.DailyPost

/** What the morning or the evening notification shows. The tap and the first button open [route]. */
data class DailyPostNotification(
    val post: DailyPost,
    val title: String,
    val body: String,
    val expanded: String,
    val route: String,
    val actionLabel: String,
)

/** Shows the morning and evening posts, in the same shape, tone and importance as the prayer notifications. */
class ReminderNotifier(context: Context) {
    private val appContext = context.applicationContext

    /** Safe to call from receivers and from [com.wadhakkir.WaDhakkirApp]. */
    fun ensureChannels() = AlertChannels.ensure(appContext)

    fun show(n: DailyPostNotification): Boolean {
        if (n.title.isBlank() || n.body.isBlank() || n.route.isBlank()) return false
        if (!NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(appContext) ||
            !NotificationAccess.isChannelEnabled(appContext, AlertChannel.DAILY.id)
        ) return false
        // One id per slot: today's morning post takes the place of yesterday's.
        val id = NOTIFICATION_ID + n.post.ordinal
        val notification = NotificationCompat.Builder(appContext, AlertChannel.DAILY.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(n.title)
            .setContentText(n.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(n.expanded))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open(id, n.route, null))
            .addAction(R.drawable.ic_notification, n.actionLabel, open(id, n.route, null))
            .addAction(R.drawable.ic_notification, n.post.adhkarLabel, open(id, n.post.adhkarRoute, ACTION_ADHKAR))
            .build()
        return try {
            NotificationManagerCompat.from(appContext).notify(id, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /** SINGLE_TOP, so an app that is already open goes to the post instead of starting again. */
    private fun open(id: Int, route: String, intentAction: String?): PendingIntent = PendingIntent.getActivity(
        appContext, id,
        Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            action = intentAction // a different action keeps each button's own route
            putExtra(MainActivity.EXTRA_OPEN_ROUTE, route)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Removes the reminder that versions before the daily posts may have left in the tray. */
    fun cancelReminder() = NotificationManagerCompat.from(appContext).cancel(OLD_NOTIFICATION_ID)

    private companion object {
        const val OLD_NOTIFICATION_ID = 1001
        const val NOTIFICATION_ID = 1010
        const val ACTION_ADHKAR = "com.wadhakkir.READ_ADHKAR"
    }
}
