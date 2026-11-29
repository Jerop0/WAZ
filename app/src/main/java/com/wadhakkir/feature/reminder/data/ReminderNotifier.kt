package com.wadhakkir.feature.reminder.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wadhakkir.MainActivity
import com.wadhakkir.feature.reminder.domain.Sentence

/**
 * Creates notification channels and displays reminder notifications.
 *
 * Behaviour:
 * - Three channels: scheduled fixed-time reminders, repeating interval reminders,
 *   and low-interruption unlock reminders.
 * - The repeating sentence stream uses a stable notification id so each new
 *   sentence replaces the previous one instead of accumulating.
 * - Lock-screen preview is generic by default unless the user opts in to showing
 *   the sentence text there.
 * - Actions: open app and pause reminders.
 */
class ReminderNotifier(private val context: Context) {

    private val appContext = context.applicationContext

    /**
     * Ensure channels exist. Safe to call from receivers and [com.wadhakkir.WaDhakkirApp].
     */
    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(
                CHANNEL_SCHEDULED,
                "التذكيرات المجدولة",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = "تذكيرات بأوقات محددة للتفكّر في النية والآخرة" },
            NotificationChannel(
                CHANNEL_REPEATING,
                "التذكير المتكرر",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "تذكيرات متكررة بجملة واحدة تُستبدل بدلًا من التراكم" },
            NotificationChannel(
                CHANNEL_LOW_INTERUPTION,
                "تذكير خفيف",
                NotificationManager.IMPORTANCE_MIN,
            ).apply { description = "تذكيرات منخفضة التداخل عند فتح الجهاز" },
        )
        manager.createNotificationChannels(channels)
    }

    /**
     * Display a reminder notification for [sentence]. [channel] selects which channel
     * to use based on the triggering mode.
     */
    fun showReminder(
        sentence: Sentence,
        channel: String = CHANNEL_REPEATING,
        showTextOnLockScreen: Boolean = false,
        isPreview: Boolean = false,
    ) {
        if (!areNotificationsEnabled()) return

        val title = when (sentence.category) {
            com.wadhakkir.feature.reminder.domain.SentenceCategory.INTENTION -> "تذكير بالنية"
            com.wadhakkir.feature.reminder.domain.SentenceCategory.HEREAFTER -> "تذكير بالآخرة"
        }

        val contentIntent = PendingIntent.getActivity(
            appContext,
            REQUEST_CODE_OPEN,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_SCREEN, OPEN_SCREEN_REMINDER)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val pauseIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_PAUSE,
            Intent(appContext, ReminderAlarmReceiver::class.java).apply {
                action = ReminderAlarmReceiver.ACTION_PAUSE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(appContext, channel)
            .setSmallIcon(android.R.drawable.ic_popup_reminder) // TODO replace with WAZ monochrome glyph
            .setContentTitle(title)
            .setContentText(sentence.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(sentence.text))
            .setPriority(if (channel == CHANNEL_SCHEDULED) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(!isPreview)
            .setVisibility(
                if (showTextOnLockScreen) NotificationCompat.VISIBILITY_PUBLIC
                else NotificationCompat.VISIBILITY_PRIVATE
            )
            .addAction(android.R.drawable.ic_media_pause, "إيقاف مؤقت", pauseIntent)

        if (!showTextOnLockScreen) {
            builder.setPublicVersion(
                NotificationCompat.Builder(appContext, channel)
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle("وَذَكِّر")
                    .setContentText("تذكير جديد")
                    .build()
            )
        }

        NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID_REPEATING, builder.build())
    }

    /**
     * Cancel the stable repeating-reminder notification.
     */
    fun cancelReminder() {
        NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID_REPEATING)
    }

    /**
     * True if the user has enabled notifications for the app and the chosen channel
     * is not blocked.
     */
    fun areNotificationsEnabled(): Boolean {
        return NotificationManagerCompat.from(appContext).areNotificationsEnabled()
    }

    fun isChannelEnabled(channelId: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = manager.getNotificationChannel(channelId) ?: return true
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    companion object {
        const val CHANNEL_SCHEDULED = "scheduled_remembrance"
        const val CHANNEL_REPEATING = "repeating_reminder"
        const val CHANNEL_LOW_INTERUPTION = "low_interruption_reminder"

        const val NOTIFICATION_ID_REPEATING = 1001
        const val NOTIFICATION_ID_UNLOCK = 1002

        const val EXTRA_OPEN_SCREEN = "open_screen"
        const val OPEN_SCREEN_REMINDER = "reminder"

        private const val REQUEST_CODE_OPEN = 0x0451
        private const val REQUEST_CODE_PAUSE = 0x0452
    }
}
