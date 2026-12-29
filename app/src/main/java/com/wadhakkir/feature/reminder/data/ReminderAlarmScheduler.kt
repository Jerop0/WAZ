package com.wadhakkir.feature.reminder.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.feature.reminder.domain.DailyPost
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.reminder.domain.DailyPostDue
import com.wadhakkir.feature.reminder.domain.DailyPosts
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.ZoneId

/**
 * One alarm for the next notification of sunrise or of the night ([DailyPosts]). Exact when the user allowed it, approximate
 * otherwise. Setting it again replaces the earlier one, the hourly alarm of an older version included.
 */
class ReminderAlarmScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = AppPrefs(appContext)
    private val places = PrayerLocationPrefs(appContext)
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    @Synchronized
    fun scheduleNext(zone: ZoneId = ZoneId.systemDefault()) {
        if (!NotificationGate.masterEnabled) {
            cancel()
            return
        }
        val due = runBlocking {
            val s = prefs.settings.first()
            val bySun = setOfNotNull(DailyPost.MORNING.takeIf { s.morningAtSunrise }, DailyPost.EVENING.takeIf { s.eveningAtQiyam })
            DailyPosts.next(System.currentTimeMillis(), zone, chosen(), bySun, places.location.first())
        }
        if (due == null) {
            cancel()
            return
        }
        val atMs = due.atMs
        val alarm = pendingIntent(due)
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

    /** Whoever never switched them follows the mode: on in «معتاد», off in «هادئ». */
    suspend fun chosen(): Set<DailyPost> = prefs.settings.first().let { s ->
        val usual = places.location.first().dailyByMode
        setOfNotNull(DailyPost.MORNING.takeIf { s.morningPost ?: usual }, DailyPost.EVENING.takeIf { s.eveningPost ?: usual })
    }

    fun cancel() = alarmManager.cancel(pendingIntent(null))

    fun canScheduleExactAlarms(): Boolean = NotificationAccess.canScheduleExactAlarms(appContext)

    private fun pendingIntent(due: DailyPostDue?): PendingIntent = PendingIntent.getBroadcast(
        appContext, REQUEST_CODE,
        Intent(appContext, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_REMINDER
            putExtra(ReminderAlarmReceiver.EXTRA_DUE, due?.atMs ?: 0L)
            // Sunrise moves every day, so the alarm says itself what it is.
            putExtra(ReminderAlarmReceiver.EXTRA_KIND, due?.post?.name)
            putExtra(ReminderAlarmReceiver.EXTRA_BY_SUN, due?.bySun == true)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val REQUEST_CODE = 0x0450
    }
}
