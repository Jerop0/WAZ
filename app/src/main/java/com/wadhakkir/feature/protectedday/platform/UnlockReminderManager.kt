package com.wadhakkir.feature.protectedday.platform

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.wadhakkir.MainActivity
import com.wadhakkir.R
import com.wadhakkir.feature.protectedday.data.ProtectedDayRepository
import com.wadhakkir.feature.protectedday.data.ProtectedDaySettings
import com.wadhakkir.feature.protectedday.domain.ProtectedDay
import com.wadhakkir.feature.protectedday.domain.ProtectedDayPlan
import kotlinx.coroutines.flow.first
import java.time.LocalTime

/**
 * One reminder per genuine lock→unlock cycle while today's required commitments remain.
 *
 * The reminder is updated (not accumulated) using a stable notification ID. It stops
 * when the day's gate releases, when the reminder is paused, or during quiet hours.
 */
class UnlockReminderManager(
    private val context: Context,
    private val protectedDayRepository: ProtectedDayRepository,
) {

    private val notificationManager: NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createChannel()
    }

    /**
     * Show or update the unlock reminder for [plan] and [settings].
     * Returns true if a notification was posted/updated.
     */
    suspend fun showIfNeeded(plan: ProtectedDayPlan, settings: ProtectedDaySettings): Boolean {
        if (settings.reminderPaused) return false
        if (!ProtectedDay.isRestricting(plan, currentMinute())) return false
        if (inQuietHours(settings)) return false
        if (!canPostReminder()) return false

        val remaining = ProtectedDay.requiredRemaining(plan)
        if (remaining.isEmpty()) return false

        val top = remaining.first()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("تذكّر غايتك")
            .setContentText("بقي لديك: ${top.title}")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("أكمل التزامك المتبقي لفتح التصفح: ${top.title}"),
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
        return true
    }

    /** Dismiss the reminder, e.g. after release or pause. */
    fun cancel() {
        notificationManager.cancel(NOTIFICATION_ID)
    }

    /** True when the notification channel and global permission allow posting. */
    fun canPostReminder(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPermission = context.checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!hasPermission) return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = notificationManager.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return notificationManager.areNotificationsEnabled()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "تذكير عند الفتح",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "تذكير واحد عند فتح الجهاز ما دامت التزامات اليوم المطلوبة لم تكتمل"
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun inQuietHours(settings: ProtectedDaySettings): Boolean {
        val now = currentMinute()
        val start = settings.reminderQuietStartMinute
        val end = settings.reminderQuietEndMinute
        return if (start < end) {
            now in start until end
        } else {
            now >= start || now < end
        }
    }

    private fun currentMinute(): Int {
        val now = LocalTime.now()
        return now.hour * 60 + now.minute
    }

    companion object {
        private const val CHANNEL_ID = "protected_day_unlock"
        const val NOTIFICATION_ID = 102
    }
}
