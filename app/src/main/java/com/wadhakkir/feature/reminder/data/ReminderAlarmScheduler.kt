package com.wadhakkir.feature.reminder.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.feature.reminder.domain.DailyPost
import com.wadhakkir.feature.reminder.domain.DailyPosts
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.ZoneId

/**
 * One alarm for the next morning or evening post ([DailyPosts]). Exact when the user allowed it, approximate
 * otherwise. Setting it again replaces the earlier one, the hourly alarm of an older version included.
 */
class ReminderAlarmScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = AppPrefs(appContext)
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    @Synchronized
    fun scheduleNext(zone: ZoneId = ZoneId.systemDefault()) {
        if (!NotificationGate.masterEnabled) {
            cancel()
            return
        }
        val atMs = DailyPosts.next(System.currentTimeMillis(), zone, runBlocking { chosen() })?.atMs
        if (atMs == null) {
            cancel()
            return
        }
        val alarm = pendingIntent(atMs)
        if (canScheduleExactAlarms()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, alarm)
                return
            } catch (_: SecurityException) {
                // Access was revoked in between: use the approximate alarm below.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, alarm)
    }

    suspend fun chosen(): Set<DailyPost> = prefs.settings.first().let { s ->
        setOfNotNull(DailyPost.MORNING.takeIf { s.morningPost }, DailyPost.EVENING.takeIf { s.eveningPost })
    }

    fun cancel() = alarmManager.cancel(pendingIntent(0L))

    fun canScheduleExactAlarms(): Boolean = NotificationAccess.canScheduleExactAlarms(appContext)

    private fun pendingIntent(dueMs: Long): PendingIntent = PendingIntent.getBroadcast(
        appContext, REQUEST_CODE,
        Intent(appContext, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_REMINDER
            putExtra(ReminderAlarmReceiver.EXTRA_DUE, dueMs)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val REQUEST_CODE = 0x0450
    }
}
