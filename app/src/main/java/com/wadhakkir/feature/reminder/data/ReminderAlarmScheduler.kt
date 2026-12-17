package com.wadhakkir.feature.reminder.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.feature.reminder.domain.ReminderSettings
import kotlinx.coroutines.runBlocking
import java.time.ZoneId

/**
 * Schedules the next reminder alarm using [AlarmManager].
 *
 * Platform truth:
 * - Exact alarms need [android.Manifest.permission.SCHEDULE_EXACT_ALARM] on API 33+.
 * - If the user denies exact alarms, we fall back to inexact [setAndAllowWhileIdle],
 *   which is honest about Doze/OEM limits.
 * - WorkManager periodic work has a 15-minute minimum, so it cannot deliver 1/5-minute
 *   reminders reliably; AlarmManager is the correct API here.
 */
class ReminderAlarmScheduler(
    context: Context,
    private val repository: ReminderRepository,
) {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /**
     * Schedule the next reminder based on current settings. Safe to call repeatedly:
     * each call cancels any previous reminder pending intent before setting a new one.
     */
    @Synchronized
    fun scheduleNext(zone: ZoneId = ZoneId.systemDefault()) {
        // Master switch (الإشعارات العامة): when off, silence everything and keep no pending alarm.
        if (!NotificationGate.masterEnabled) {
            cancel()
            return
        }
        val slot = runBlocking { repository.nextSlot(System.currentTimeMillis(), zone) }
        if (slot == null) {
            cancel()
            return
        }
        val nextMs = slot.atMs

        val intent = Intent(appContext, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_REMINDER
            putExtra("scheduled_ms", nextMs)
            putExtra(ReminderAlarmReceiver.EXTRA_KIND, slot.kind.name)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_REMINDER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val canExact = NotificationAccess.canScheduleExactAlarms(appContext)
        if (canExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMs, pendingIntent)
                return
            } catch (_: SecurityException) {
                // Fall through to inexact fallback if exact permission was revoked.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMs, pendingIntent)
    }

    /**
     * Cancel the currently scheduled reminder alarm.
     */
    fun cancel() {
        val intent = Intent(appContext, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_REMINDER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_REMINDER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    /**
     * True when the app can schedule exact alarms. UI uses this to show a settings
     * link on Android 12+.
     */
    fun canScheduleExactAlarms(): Boolean {
        return NotificationAccess.canScheduleExactAlarms(appContext)
    }

    /**
     * Apply updated settings: recompute next time and reschedule. Called from the UI
     * after the user changes mode, times, interval, quiet hours, etc.
     */
    suspend fun onSettingsChanged(settings: ReminderSettings, zone: ZoneId = ZoneId.systemDefault()) {
        repository.updateSettings { settings }
        repository.resetRotation(settings)
        scheduleNext(zone)
    }

    companion object {
        private const val REQUEST_CODE_REMINDER = 0x0450
    }
}
