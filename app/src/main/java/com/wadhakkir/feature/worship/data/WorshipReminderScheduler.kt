package com.wadhakkir.feature.worship.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wadhakkir.MainActivity
import com.wadhakkir.R
import com.wadhakkir.core.notifications.AlertPlan
import com.wadhakkir.core.notifications.DeliveryLogEntry
import com.wadhakkir.core.notifications.DeliveryOutcome
import com.wadhakkir.core.notifications.DeliveryPolicy
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.notifications.ReminderDeliveryLog
import com.wadhakkir.core.notifications.ReminderFamily
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import com.wadhakkir.feature.reminder.domain.ReminderSchedule
import com.wadhakkir.feature.reminder.domain.ReminderSettings
import com.wadhakkir.feature.worship.domain.DayTimes
import com.wadhakkir.feature.worship.domain.NightAt
import com.wadhakkir.feature.worship.domain.WorshipDue
import com.wadhakkir.feature.worship.domain.WorshipEvent
import com.wadhakkir.feature.worship.domain.WorshipReminderSettings
import com.wadhakkir.feature.worship.domain.WorshipReminders
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Saved on this device only. Every reminder is off until the user turns it on. */
class WorshipReminderPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("worship_reminders", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: Flow<WorshipReminderSettings> = state.asStateFlow()

    fun current(): WorshipReminderSettings = state.value

    private fun read() = WorshipReminderSettings(
        sunrise = prefs.getBoolean("sunrise", false),
        duha = prefs.getBoolean("duha", false),
        duhaStartAfterSunrise = prefs.getInt("duha_start", 15),
        duhaEndBeforeDhuhr = prefs.getInt("duha_end", 10),
        night = prefs.getBoolean("night", false),
        nightAt = NightAt.entries.firstOrNull { it.name == prefs.getString("night_at", null) } ?: NightAt.FIXED,
        nightMinute = prefs.getInt("night_minute", 22 * 60 + 30),
        lastThird = prefs.getBoolean("last_third", false),
        witr = prefs.getBoolean("witr", false),
        witrMinute = prefs.getInt("witr_minute", 22 * 60),
        work = prefs.getBoolean("work", false),
        workMinute = prefs.getInt("work_minute", 8 * 60 + 30),
        workDays = prefs.getString("work_days", null)?.split(',')?.mapNotNull { d -> runCatching { DayOfWeek.valueOf(d) }.getOrNull() }?.toSet()
            ?: WorshipReminderSettings().workDays,
    )

    fun update(change: (WorshipReminderSettings) -> WorshipReminderSettings) {
        val s = change(state.value)
        prefs.edit()
            .putBoolean("sunrise", s.sunrise)
            .putBoolean("duha", s.duha).putInt("duha_start", s.duhaStartAfterSunrise).putInt("duha_end", s.duhaEndBeforeDhuhr)
            .putBoolean("night", s.night).putString("night_at", s.nightAt.name).putInt("night_minute", s.nightMinute)
            .putBoolean("last_third", s.lastThird)
            .putBoolean("witr", s.witr).putInt("witr_minute", s.witrMinute)
            .putBoolean("work", s.work).putInt("work_minute", s.workMinute)
            .putString("work_days", s.workDays.joinToString(",") { it.name })
            .apply()
        state.value = s
    }
}

/** Runtime dependencies for the receiver (set once by the application). */
object WorshipReminderDependencies {
    @Volatile var scheduler: WorshipReminderScheduler? = null
}

/**
 * One alarm for the next sunrise / Duha / night / last-third / Witr / work reminder, the same way as the prayer
 * reminders: exact when the user allowed it, inexact otherwise; re-armed after each delivery, on boot and
 * on time or time-zone changes, and cancelled when the master switch is off or nothing is enabled.
 * Not armed at all while [AlertPlan] keeps these alerts off.
 */
class WorshipReminderScheduler(
    context: Context,
    private val prefs: WorshipReminderPrefs,
    private val repository: PrayerRepository,
    private val locationPrefs: PrayerLocationPrefs,
    private val quietSettings: suspend () -> ReminderSettings?,
) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun offsetHours(epochDay: Long, zone: ZoneId): Double {
        val instant = LocalDate.ofEpochDay(epochDay).atTime(12, 0).atZone(zone).toInstant()
        return zone.rules.getOffset(instant).totalSeconds / 3600.0
    }

    suspend fun nextDue(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): WorshipDue? {
        val settings = prefs.current()
        if (!settings.anyEnabled) return null
        val loc = locationPrefs.location.first()
        val today = WaDates.epochDayOf(nowMs, zone)
        val cache = HashMap<Long, DayTimes>()
        // Prayer times exist only for a configured city; work, night and Witr times do not need them.
        for (day in today - 1..today + 3) {
            cache[day] = if (loc.isConfigured) {
                repository.autofillTimes(day, loc, offsetHours(day, zone))
                val row = repository.getOrCreateToday(day)
                DayTimes(
                    sunrise = PrayerTimes.sunrise(LocalDate.ofEpochDay(day), loc.lat!!, loc.lon!!, offsetHours(day, zone)),
                    dhuhr = row.minuteOf(PrayerName.DHUHR), maghrib = row.minuteOf(PrayerName.MAGHRIB),
                    isha = row.minuteOf(PrayerName.ISHA), fajr = row.minuteOf(PrayerName.FAJR),
                )
            } else DayTimes(null, null, null, null, null)
        }
        val quiet = quietSettings()
        return WorshipReminders.next(settings, nowMs, zone, { cache[it] ?: DayTimes(null, null, null, null, null) }) { ms ->
            quiet != null && ReminderSchedule.isQuiet(quiet, ms, zone)
        }
    }

    @Synchronized
    fun scheduleNext() {
        if (!NotificationGate.masterEnabled || !AlertPlan.SEPARATE_WORSHIP_ALERTS) { cancel(); return }
        val due = runBlocking { nextDue(System.currentTimeMillis()) }
        if (due == null) { cancel(); return }
        val pi = pendingIntent(due)
        if (NotificationAccess.canScheduleExactAlarms(appContext)) {
            try { alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due.atMs, pi); return }
            catch (_: SecurityException) { /* inexact below */ }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due.atMs, pi)
    }

    fun cancel() { alarmManager.cancel(pendingIntent(null)) }

    private fun pendingIntent(due: WorshipDue?): PendingIntent = PendingIntent.getBroadcast(
        appContext, REQUEST_CODE,
        Intent(appContext, WorshipReminderReceiver::class.java).apply {
            action = ACTION
            due?.let {
                putExtra(EXTRA_EVENT, it.event.name)
                putExtra(EXTRA_DUE, it.atMs)
                putExtra(EXTRA_DAY, it.epochDay)
            }
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION = "com.wadhakkir.action.WORSHIP_REMINDER"
        const val EXTRA_EVENT = "worship_event"
        const val EXTRA_DUE = "due"
        const val EXTRA_DAY = "day"
        private const val REQUEST_CODE = 0x0471
        /** A reminder that arrives this late is skipped (the moment has passed). */
        const val MAX_LATE_MS = 45 * 60_000L
    }
}

/** Posts on its own channel, with a full text from the worship library. */
object WorshipReminderNotifier {
    const val CHANNEL = "worship_reminders"

    fun ensureChannel(context: Context) {
        if (!AlertPlan.SEPARATE_WORSHIP_ALERTS) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "تذكيرات العبادات", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "الشروق والضحى وقيام الليل والثلث الأخير والوتر ونية العمل" },
        )
    }

    /** A plain time reminder, used only when the worship library cannot be read. */
    private fun fallback(event: WorshipEvent): Pair<String, String> = when (event) {
        WorshipEvent.SUNRISE -> "وقت الشروق" to "انتظر حتى ترتفع الشمس قليلًا، ثم صلِّ الضحى إن تيسّر لك."
        WorshipEvent.DUHA -> "حان وقت صلاة الضحى" to "إن تيسّر لك، فصلِّ ركعتين من الضحى."
        WorshipEvent.NIGHT -> "وقت قيام الليل" to "إن استطعت، فاجعل لك نصيبًا من الصلاة والدعاء الليلة."
        WorshipEvent.LAST_THIRD -> "الثلث الأخير من الليل" to "وقت للدعاء والاستغفار قبل الفجر."
        WorshipEvent.WITR -> "صلاة الوتر" to "تذكير بصلاة الوتر قبل أن تنام."
        WorshipEvent.WORK -> "جدد نيتك قبل العمل" to "انوِ بعملك الكسب الحلال ونفع الناس."
    }

    fun show(context: Context, event: WorshipEvent, epochDay: Long): Boolean {
        if (!NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(context) ||
            !NotificationAccess.isChannelEnabled(context, CHANNEL)
        ) return false
        val picked = runCatching {
            WorshipLibraryStore.pick(context, event.occasion, null, epochDay, "", "")
        }.getOrNull()
        val (title, body) = picked?.let { it.title to it.body } ?: fallback(event)
        val expanded = picked?.expanded ?: body
        val route = picked?.route ?: "worship_hub"
        val id = java.util.UUID.randomUUID().hashCode() or Int.MIN_VALUE
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_ROUTE, route)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(id, n)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}

/** Delivers the due reminder (unless late or already shown), then schedules the next one. */
class WorshipReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext
        val scheduler = WorshipReminderDependencies.scheduler ?: return
        WorshipReminderNotifier.ensureChannel(app)
        val pending = goAsync()
        scope.launch {
            try {
                if (intent?.action == WorshipReminderScheduler.ACTION && NotificationGate.masterEnabled && AlertPlan.SEPARATE_WORSHIP_ALERTS) {
                    val event = intent.getStringExtra(WorshipReminderScheduler.EXTRA_EVENT)
                        ?.let { runCatching { WorshipEvent.valueOf(it) }.getOrNull() }
                    if (event != null) {
                        val now = System.currentTimeMillis()
                        val due = intent.getLongExtra(WorshipReminderScheduler.EXTRA_DUE, now)
                        val day = intent.getLongExtra(WorshipReminderScheduler.EXTRA_DAY, WaDates.todayEpochDay())
                        val slot = "${event.occasion}:$day"
                        val log = ReminderDeliveryLog.get(app)
                        val outcome = when {
                            now - due > WorshipReminderScheduler.MAX_LATE_MS -> DeliveryOutcome.SKIPPED_LATE
                            DeliveryPolicy.isDuplicate(log.entries(), ReminderFamily.WORSHIP, slot, now) -> DeliveryOutcome.SKIPPED_DUPLICATE
                            WorshipReminderNotifier.show(app, event, day) -> DeliveryOutcome.POSTED
                            else -> DeliveryOutcome.BLOCKED
                        }
                        log.record(DeliveryLogEntry(ReminderFamily.WORSHIP, slot, due, now, System.currentTimeMillis(), outcome,
                            NotificationAccess.canScheduleExactAlarms(app)))
                    }
                }
            } catch (_: Exception) {
                // a failed delivery must never stop the next reminder from being scheduled
            } finally {
                runCatching { scheduler.scheduleNext() }
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
