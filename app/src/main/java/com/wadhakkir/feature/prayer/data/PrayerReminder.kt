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
import com.wadhakkir.core.notifications.DeliveryLogEntry
import com.wadhakkir.core.notifications.DeliveryOutcome
import com.wadhakkir.core.notifications.DeliveryPolicy
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.notifications.ReminderDeliveryLog
import com.wadhakkir.core.notifications.ReminderFamily
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerContextContent
import com.wadhakkir.feature.prayer.domain.PrayerContextLine
import com.wadhakkir.feature.prayer.domain.PrayerSchedule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId

/**
 * Simple pre-prayer (advance) reminder. A quiet local notification [advanceMinutes] before
 * each prayer, using the same AlarmManager approach as the editorial reminders (exact when
 * permitted, inexact fallback otherwise). The Adhan at the prayer time is a separate family: see [AdhanScheduler]. Honest about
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

    fun show(prayer: PrayerName, minutesBefore: Int, after: Boolean = false, fasting: String? = null): Boolean {
        if (!NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(appContext) ||
            !NotificationAccess.isChannelEnabled(appContext, CHANNEL)
        ) return false
        val deliveryId = java.util.UUID.randomUUID().hashCode() or Int.MIN_VALUE
        val open = PendingIntent.getActivity(
            appContext, deliveryId,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_ROUTE, if (after) "adhkar/hisn_25" else "prayer_tracker")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val day = WaDates.todayEpochDay()
        // Phase 1 worship library: a reviewed combination (or the debug preview) replaces the texts below;
        // without one, nothing changes. Sources and grades never appear in the notification.
        val worship = runCatching {
            com.wadhakkir.feature.worship.data.WorshipLibraryStore.pick(
                appContext,
                occasion = when { after -> "prayer_after"; minutesBefore == 0 -> "prayer_at"; else -> "prayer_before" },
                prayer = prayer.name.lowercase(), epochDay = day, prayerLabel = prayer.labelAr,
                minutesPhrase = com.wadhakkir.feature.worship.domain.WorshipTimes.minutesPhraseAr(minutesBefore, WaDates::formatNumber),
            )
        }.getOrNull()
        if (worship != null) return showWorship(prayer, after, fasting, worship, deliveryId)
        val lead = when {
            after -> PrayerContextContent.after(prayer, day)
            minutesBefore == 0 -> "حان وقت ${prayer.labelAr}."
            else -> PrayerContextContent.lead(prayer, WaDates.formatNumber(minutesBefore.toLong()))
        }
        val lines = runCatching {
            PrayerLearningRepository(appContext).lessons().flatMap { lesson ->
                lesson.items.filter { it.isNotBlank() }.map { PrayerContextLine(lesson.title, it, lesson.school, lesson.source) }
            }
        }.getOrDefault(emptyList())
        val line = PrayerContextContent.lineFor(
            lines, prayer, WaDates.epochDayOf(System.currentTimeMillis(), java.time.ZoneId.systemDefault()),
        )
        val big = buildString {
            append(lead)
            val contexts = when {
                !after -> setOf("prayer", "wudu", "mosque")
                prayer == PrayerName.FAJR -> setOf("after", "quran")
                else -> setOf("after")
            }
            val intention = com.wadhakkir.feature.worship.data.WorshipCatalog.state.value?.intention(contexts, day * 5 + prayer.ordinal)
            if (after && intention != null) append("\n\n").append(intention)
            if (!after) {
                append("\n\n").append(intention ?: PrayerContextContent.intention(prayer, day))
                if (line != null) append("\n\n").append(PrayerContextContent.lessonText(line))
            }
            if (fasting != null) append("\n\nغدًا $fasting بحسب التقويم. إن نويت الصيام فاحفظ لسانك وجوارحك. راجع تقويم بلدك.")
        }
        val n = NotificationCompat.Builder(appContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(when {
                after -> if (prayer == PrayerName.FAJR) "أذكار الفجر وورد القرآن" else "أذكار بعد ${prayer.labelAr}"
                minutesBefore == 0 -> "صلاة ${prayer.labelAr}"
                else -> PrayerContextContent.title(prayer)
            })
            .setContentText(lead)
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                com.wadhakkir.core.notifications.DivineNames.append(big, if (after) "بعد الصلاة" else PrayerContextContent.intention(prayer, day),
                    day * 5 + prayer.ordinal + if (after) 3 else 0),
            ))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .apply {
                if (after && prayer == PrayerName.FAJR) {
                    val read = Intent(appContext, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        action = "com.wadhakkir.READ_QURAN"
                        putExtra(MainActivity.EXTRA_OPEN_ROUTE, "quran_surahs")
                    }
                    addAction(R.drawable.ic_notification, "ورد القرآن", PendingIntent.getActivity(
                        appContext, deliveryId, read, PendingIntent.FLAG_IMMUTABLE,
                    ))
                }
            }
            .build()
        return try {
            NotificationManagerCompat.from(appContext).notify(deliveryId, n)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /** Same channel, id scheme and Quran action as before; the tap opens every item the text used. */
    private fun showWorship(
        prayer: PrayerName, after: Boolean, fasting: String?,
        w: com.wadhakkir.feature.worship.domain.RenderedWorship, deliveryId: Int,
    ): Boolean {
        val route = if (w.opens.size == 1) "worship/item/${w.opens.single()}" else "worship/bundle/${w.opens.joinToString(",")}"
        val open = PendingIntent.getActivity(
            appContext, deliveryId,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_ROUTE, route)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val big = buildString {
            append(w.expanded)
            if (fasting != null) append("\n\nغدًا $fasting بحسب التقويم. إن نويت الصيام فاحفظ لسانك وجوارحك. راجع تقويم بلدك.")
        }
        val n = NotificationCompat.Builder(appContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(w.title)
            .setContentText(w.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .apply {
                if (after && prayer == PrayerName.FAJR) {
                    val read = Intent(appContext, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        action = "com.wadhakkir.READ_QURAN"
                        putExtra(MainActivity.EXTRA_OPEN_ROUTE, "quran_surahs")
                    }
                    addAction(R.drawable.ic_notification, "ورد القرآن", PendingIntent.getActivity(appContext, deliveryId, read, PendingIntent.FLAG_IMMUTABLE))
                }
            }
            .build()
        return try {
            NotificationManagerCompat.from(appContext).notify(deliveryId, n)
            true
        } catch (_: SecurityException) {
            false
        }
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
    /** Read to avoid a second alert when the Adhan already sounds at the same minute. */
    private val adhanSettings: suspend () -> com.wadhakkir.feature.prayer.domain.AdhanSettings = { com.wadhakkir.feature.prayer.domain.AdhanSettings() },
) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun offsetHours(epochDay: Long, zone: ZoneId): Double {
        val instant = LocalDate.ofEpochDay(epochDay).atTime(12, 0).atZone(zone).toInstant()
        return zone.rules.getOffset(instant).totalSeconds / 3600.0
    }

    private data class PrayerDue(val prayer: PrayerName, val atMs: Long, val after: Boolean = false)

    private suspend fun nextDue(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): PrayerDue? {
        val loc = locationPrefs.location.first()
        if (!loc.remindersEnabled || !loc.isConfigured) return null
        val today = WaDates.epochDayOf(nowMs, zone)
        val adhan = adhanSettings()
        val candidates = mutableListOf<PrayerDue>()
        for (day in listOf(today, today + 1)) {
            repository.autofillTimes(day, loc, offsetHours(day, zone))
            val row = repository.getOrCreateToday(day)
            for (name in PrayerSchedule.all) {
                val minute = row.minuteOf(name) ?: continue
                val start = LocalDate.ofEpochDay(day).atTime(minute / 60, minute % 60).atZone(zone)
                val remindAt = start.minusMinutes(loc.advanceMinutes.toLong()).toInstant().toEpochMilli()
                val followUp = start.plusMinutes(20).toInstant().toEpochMilli()
                val merged = com.wadhakkir.feature.prayer.domain.AdhanPolicy
                    .mergesAdvanceReminder(loc.remindersEnabled, loc.advanceMinutes, adhan, name)
                if (remindAt > nowMs + 1000L && !merged) candidates += PrayerDue(name, remindAt)
                if (followUp > nowMs + 1000L) candidates += PrayerDue(name, followUp, true)
            }
            if (candidates.isNotEmpty()) break
        }
        return candidates.minByOrNull { it.atMs }
    }

    /** Next reminder wall-clock ms, or null when reminders are off/unconfigured. */
    suspend fun nextReminderMs(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long? =
        nextDue(nowMs, zone)?.atMs

    @Synchronized
    fun scheduleNext() {
        // Master switch (الإشعارات العامة): when off, cancel and schedule nothing.
        if (!NotificationGate.masterEnabled) { cancel(); return }
        val due = runBlocking { nextDue(System.currentTimeMillis()) }
        if (due == null) { cancel(); return }
        val pi = pendingIntent(due.prayer, due.after, due.atMs)
        val canExact = NotificationAccess.canScheduleExactAlarms(appContext)
        if (canExact) {
            try { alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due.atMs, pi); return }
            catch (_: SecurityException) { /* fall through */ }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due.atMs, pi)
    }

    fun cancel() { alarmManager.cancel(pendingIntent()) }

    private fun pendingIntent(prayer: PrayerName? = null, after: Boolean = false, due: Long = 0L): PendingIntent = PendingIntent.getBroadcast(
        appContext, REQUEST_CODE,
        Intent(appContext, PrayerReminderReceiver::class.java).apply {
            action = ACTION
            prayer?.let { putExtra(EXTRA_PRAYER, it.name) }
            putExtra("after", after)
            putExtra("due", due)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION = "com.wadhakkir.action.PRAYER_REMINDER"
        const val EXTRA_PRAYER = "prayer_name"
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

        val pendingResult = goAsync()
        prayerReceiverScope.launch {
            try {
                when (intent?.action) {
                    PrayerReminderScheduler.ACTION -> {
                        if (!NotificationGate.masterEnabled) {
                            scheduler.cancel()
                            return@launch
                        }
                        try {
                            val loc = prefs.location.first()
                            if (loc.remindersEnabled && loc.isConfigured) {
                                // Deliver the prayer carried by this alarm even if Android delayed
                                // the broadcast beyond the old minute-based inference window.
                                val explicitPrayer = intent.getStringExtra(PrayerReminderScheduler.EXTRA_PRAYER)
                                    ?.let { name -> runCatching { PrayerName.valueOf(name) }.getOrNull() }
                                if (explicitPrayer != null) {
                                    val after = intent.getBooleanExtra("after", false)
                                    val now = System.currentTimeMillis()
                                    val late = (now - intent.getLongExtra("due", now)).coerceAtLeast(0)
                                    // Voluntary fasting has its own reminders (feature/fasting): the Isha follow-up no
                                    // longer adds a fasting line, so the same day is never announced twice.
                                    val fasting: String? = null
                                    val remaining = (loc.advanceMinutes - (late / 60_000L).toInt()).coerceAtLeast(0)
                                    val slot = if (after) "${explicitPrayer.name}:after" else explicitPrayer.name
                                    val log = ReminderDeliveryLog.get(app)
                                    val outcome = when {
                                        late >= (if (after) 60L else loc.advanceMinutes + 15L) * 60_000L -> DeliveryOutcome.SKIPPED_LATE
                                        DeliveryPolicy.isDuplicate(log.entries(), ReminderFamily.PRAYER, slot, now) -> DeliveryOutcome.SKIPPED_DUPLICATE
                                        PrayerNotifier(app).show(explicitPrayer, remaining, after, fasting) -> DeliveryOutcome.POSTED
                                        else -> DeliveryOutcome.BLOCKED
                                    }
                                    log.record(
                                        DeliveryLogEntry(
                                            ReminderFamily.PRAYER, slot, intent.getLongExtra("due", now), now,
                                            System.currentTimeMillis(), outcome, NotificationAccess.canScheduleExactAlarms(app),
                                        ),
                                    )
                                } else {
                                    // Compatibility with an alarm persisted by an older app version.
                                    val zone = ZoneId.systemDefault()
                                    val today = WaDates.todayEpochDay(zone)
                                    val row = repo.getOrCreateToday(today)
                                    val nowMinute = java.time.LocalTime.now(zone).let { it.hour * 60 + it.minute }
                                    val upcoming = PrayerSchedule.all.firstOrNull { name ->
                                        val m = row.minuteOf(name) ?: return@firstOrNull false
                                        m - loc.advanceMinutes <= nowMinute && nowMinute < m
                                    }
                                    if (upcoming != null) PrayerNotifier(app).show(upcoming, loc.advanceMinutes)
                                }
                            }
                        } finally {
                            scheduler.scheduleNext()
                        }
                    }
                    else -> scheduler.scheduleNext() // Boot, update, date, time and time-zone changes.
                }
            } catch (_: Exception) {
                runCatching { scheduler.scheduleNext() }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val prayerReceiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
