package com.wadhakkir.feature.prayer.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wadhakkir.MainActivity
import com.wadhakkir.R
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerSchedule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId

/**
 * Simple pre-prayer (advance) reminder. A quiet local notification [advanceMinutes] before
 * each prayer, using the same AlarmManager approach as the editorial reminders (exact when
 * permitted, inexact fallback otherwise). No Adhan audio (no approved asset). Honest about
 * Doze/OEM delays. Reschedules on reboot / time / time-zone change.
 */
class PrayerNotifier(context: Context) {
    private val appContext = context.applicationContext

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "تنبيهات الصلاة", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "تذكير قبل دخول وقت كل صلاة" },
        )
    }

    fun show(prayer: PrayerName, minutesBefore: Int) {
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return
        val open = PendingIntent.getActivity(
            appContext, 0x0461,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = "بعد ${WaDates.formatNumber(minutesBefore.toLong())} دقيقة يدخل وقت ${prayer.labelAr}."
        val n = NotificationCompat.Builder(appContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("اقترب وقت ${prayer.labelAr}")
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, n)
    }

    companion object {
        const val CHANNEL = "prayer_reminder"
        const val NOTIFICATION_ID = 2001
    }
}

/** Holds prayer runtime deps so the receiver can reach them without constructor injection. */
object PrayerDependencies {
    @Volatile var repository: PrayerRepository? = null
    @Volatile var locationPrefs: PrayerLocationPrefs? = null
    @Volatile var scheduler: PrayerReminderScheduler? = null

    fun init(repository: PrayerRepository, locationPrefs: PrayerLocationPrefs, scheduler: PrayerReminderScheduler) {
        if (this.repository == null) {
            this.repository = repository
            this.locationPrefs = locationPrefs
            this.scheduler = scheduler
        }
    }
}

class PrayerReminderScheduler(
    context: Context,
    private val repository: PrayerRepository,
    private val locationPrefs: PrayerLocationPrefs,
) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun offsetHours(epochDay: Long, zone: ZoneId): Double {
        val instant = LocalDate.ofEpochDay(epochDay).atTime(12, 0).atZone(zone).toInstant()
        return zone.rules.getOffset(instant).totalSeconds / 3600.0
    }

    /** Next reminder wall-clock ms, or null when reminders are off/unconfigured. */
    suspend fun nextReminderMs(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val loc = locationPrefs.location.first()
        if (!loc.remindersEnabled || !loc.isConfigured) return null
        val today = WaDates.epochDayOf(nowMs, zone)
        val candidates = mutableListOf<Long>()
        for (day in listOf(today, today + 1)) {
            repository.autofillTimes(day, loc, offsetHours(day, zone))
            val row = repository.getOrCreateToday(day)
            for (name in PrayerSchedule.all) {
                val minute = row.minuteOf(name) ?: continue
                val remindAt = LocalDate.ofEpochDay(day).atStartOfDay(zone)
                    .plusMinutes((minute - loc.advanceMinutes).toLong())
                    .toInstant().toEpochMilli()
                if (remindAt > nowMs + 1000L) candidates.add(remindAt)
            }
            if (candidates.isNotEmpty()) break
        }
        return candidates.minOrNull()
    }

    fun scheduleNext() {
        // Master switch (الإشعارات العامة): when off, cancel and schedule nothing.
        if (!NotificationGate.masterEnabled) { cancel(); return }
        val nextMs = runBlocking { nextReminderMs(System.currentTimeMillis()) }
        if (nextMs == null) { cancel(); return }
        val pi = pendingIntent()
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            try { alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMs, pi); return }
            catch (_: SecurityException) { /* fall through */ }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMs, pi)
    }

    fun cancel() { alarmManager.cancel(pendingIntent()) }

    private fun pendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        appContext, REQUEST_CODE,
        Intent(appContext, PrayerReminderReceiver::class.java).apply { action = ACTION },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION = "com.wadhakkir.action.PRAYER_REMINDER"
        private const val REQUEST_CODE = 0x0460
    }
}

/** Fires the advance reminder, then reschedules. Also handles boot / time / zone changes. */
class PrayerReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext
        val repo = PrayerDependencies.repository ?: return
        val prefs = PrayerDependencies.locationPrefs ?: return
        val scheduler = PrayerDependencies.scheduler ?: PrayerReminderScheduler(app, repo, prefs)
        PrayerNotifier(app).ensureChannel()

        when (intent?.action) {
            PrayerReminderScheduler.ACTION -> runBlocking {
                // Master switch off: do not post, leave no alarm pending.
                if (!NotificationGate.masterEnabled) { scheduler.cancel(); return@runBlocking }
                val loc = prefs.location.first()
                if (loc.remindersEnabled && loc.isConfigured) {
                    val zone = ZoneId.systemDefault()
                    val today = WaDates.todayEpochDay(zone)
                    val row = repo.getOrCreateToday(today)
                    val nowMinute = java.time.LocalTime.now(zone).let { it.hour * 60 + it.minute }
                    // The prayer whose reminder just elapsed is the next upcoming one.
                    val upcoming = PrayerSchedule.all.firstOrNull { name ->
                        val m = row.minuteOf(name) ?: return@firstOrNull false
                        m - loc.advanceMinutes <= nowMinute && nowMinute < m
                    }
                    if (upcoming != null) PrayerNotifier(app).show(upcoming, loc.advanceMinutes)
                }
                scheduler.scheduleNext()
            }
            else -> runBlocking { scheduler.scheduleNext() } // BOOT_COMPLETED / TIME_SET / TIMEZONE_CHANGED
        }
    }
}
