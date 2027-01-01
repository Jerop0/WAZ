package com.wadhakkir.feature.prayer.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wadhakkir.R
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.core.notifications.AlertChannel
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.core.notifications.DeliveryLogEntry
import com.wadhakkir.core.notifications.DeliveryOutcome
import com.wadhakkir.core.notifications.DeliveryPolicy
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.notifications.ReminderDeliveryLog
import com.wadhakkir.core.notifications.ReminderFamily
import com.wadhakkir.core.notifications.failed
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerSchedule
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.prayer.domain.SoundMoment
import com.wadhakkir.feature.notice.data.NoticeMessage
import com.wadhakkir.feature.notice.data.Notices
import com.wadhakkir.feature.notice.domain.NoticeSlot
import com.wadhakkir.feature.notice.domain.PageButton
import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.feature.worship.domain.WorshipTimes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId

/**
 * The reminders around each prayer: [PrayerLocation.advanceMinutes] before it and [PrayerLocation.afterMinutes] after it, using
 * the same AlarmManager approach as the daily posts (exact when permitted, inexact otherwise). The alert at the prayer time
 * itself is a separate family: see [AdhanScheduler]. Rescheduled on reboot, time and time-zone changes.
 */
class PrayerNotifier(context: Context) {
    private val appContext = context.applicationContext

    fun ensureChannel() = AlertChannels.ensure(appContext)

    /** The reminder before a prayer, with the sound the user chose for it. */
    suspend fun showBefore(prayer: PrayerName, minutesBefore: Int, prefs: AdhanPrefs, quiet: QuietAlert): Boolean {
        val moment = if (minutesBefore == 0) Moment.AT else Moment.BEFORE
        val message = PrayerNotice.of(appContext, prayer, moment, minutesBefore)
        return AdhanNotifier.send(appContext, SoundMoment.BEFORE, prayer, prefs.settings.first(), prefs.catalog, quiet, message)
    }

    /** The reminder after a prayer, only for whoever chose it. It never has a sound. */
    suspend fun showAfter(prayer: PrayerName): Boolean {
        AlertChannels.ensure(appContext)
        if (!AdhanNotifier.canPost(appContext, AlertChannel.AFTER.id)) return false
        val message = PrayerNotice.of(appContext, prayer, Moment.AFTER, 0)
        val deliveryId = java.util.UUID.randomUUID().hashCode() or Int.MIN_VALUE
        // Android shows three buttons: «عرض المنشور» and two more. The others are inside the window.
        val actions = PrayerNotice.buttons(prayer, Moment.AFTER).map {
            NotificationCompat.Action(R.drawable.ic_notification, it.label, Notices.openApp(appContext, deliveryId, it.route))
        }
        val n = Notices.builder(appContext, AlertChannel.AFTER.id, deliveryId, message, actions = actions).build()
        return try {
            NotificationManagerCompat.from(appContext).notify(deliveryId, n)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}

/** The title, the buttons and the lines of the notifications around one prayer. */
object PrayerNotice {
    fun title(prayer: PrayerName, moment: Moment, minutesBefore: Int): String = when (moment) {
        Moment.BEFORE -> "بعد ${WorshipTimes.minutesPhraseAr(minutesBefore, WaDates::formatNumber)} صلاة ${prayer.labelAr}"
        Moment.AFTER -> "بعد صلاة ${prayer.labelAr}"
        else -> "حان وقت صلاة ${prayer.labelAr}"
    }

    /** The morning adhkar follow Fajr and the evening adhkar follow Asr: they open from here, without an alert of their own. */
    fun buttons(prayer: PrayerName, moment: Moment): List<PageButton> = if (moment != Moment.AFTER) emptyList() else listOfNotNull(
        PageButton("أذكار الصلاة", "adhkar/hisn_25"),
        PageButton("أذكار الصباح", "adhkar/morning").takeIf { prayer == PrayerName.FAJR },
        PageButton("ورد القرآن", "quran_surahs").takeIf { prayer == PrayerName.FAJR },
        PageButton("أذكار المساء", "adhkar/evening").takeIf { prayer == PrayerName.ASR },
    )

    suspend fun of(context: Context, prayer: PrayerName, moment: Moment, minutesBefore: Int): NoticeMessage {
        val title = title(prayer, moment, minutesBefore)
        var message: NoticeMessage? = null
        keepRunning("WaPrayer", "the text of the alert") { message = Notices.compose(context, NoticeSlot(moment, prayer.name.lowercase()), title, buttons(prayer, moment)) }
        // Only when the library cannot be read at all: the alert itself must never be lost.
        return message ?: NoticeMessage.plain(title, "حيّ على الصلاة")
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
                val remindAt = start.minusMinutes(loc.minutesBefore(name).toLong()).toInstant().toEpochMilli()
                val followUp = start.plusMinutes(loc.afterMinutes.toLong()).toInstant().toEpochMilli()
                val merged = com.wadhakkir.feature.prayer.domain.AdhanPolicy
                    .mergesAdvanceReminder(loc.remindersEnabled, loc.minutesBefore(name), adhan, name)
                if (remindAt > nowMs + 1000L && !merged && name !in loc.beforeOff) candidates += PrayerDue(name, remindAt)
                if (followUp > nowMs + 1000L && name !in loc.afterOff) candidates += PrayerDue(name, followUp, true)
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
                                val adhanPrefs = (app as WaDhakkirApp).container.adhanPrefs
                                // Deliver the prayer carried by this alarm even if Android delayed
                                // the broadcast beyond the old minute-based inference window.
                                val explicitPrayer = intent.getStringExtra(PrayerReminderScheduler.EXTRA_PRAYER)
                                    ?.let { name -> runCatching { PrayerName.valueOf(name) }.getOrNull() }
                                if (explicitPrayer != null) {
                                    val after = intent.getBooleanExtra("after", false)
                                    val now = System.currentTimeMillis()
                                    val late = (now - intent.getLongExtra("due", now)).coerceAtLeast(0)
                                    val before = loc.minutesBefore(explicitPrayer)
                                    val remaining = (before - (late / 60_000L).toInt()).coerceAtLeast(0)
                                    val slot = if (after) "${explicitPrayer.name}:after" else explicitPrayer.name
                                    val log = ReminderDeliveryLog.get(app)
                                    val stillOn = explicitPrayer !in (if (after) loc.afterOff else loc.beforeOff)
                                    if (!stillOn) return@launch // switched off after this alarm was set
                                    val outcome = when {
                                        late >= (if (after) 60L else before + 15L) * 60_000L -> DeliveryOutcome.SKIPPED_LATE
                                        DeliveryPolicy.isDuplicate(log.entries(), ReminderFamily.PRAYER, slot, now) -> DeliveryOutcome.SKIPPED_DUPLICATE
                                        (if (after) PrayerNotifier(app).showAfter(explicitPrayer)
                                            else PrayerNotifier(app).showBefore(explicitPrayer, remaining, adhanPrefs, loc.quietAlert)) -> DeliveryOutcome.POSTED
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
                                        m - loc.minutesBefore(name) <= nowMinute && nowMinute < m
                                    }
                                    if (upcoming != null) PrayerNotifier(app).showBefore(upcoming, loc.minutesBefore(upcoming), adhanPrefs, loc.quietAlert)
                                }
                            }
                        } finally {
                            scheduler.scheduleNext()
                        }
                    }
                    else -> scheduler.scheduleNext() // Boot, update, date, time and time-zone changes.
                }
            } catch (e: Exception) {
                failed("WaPrayer", "the reminder", e)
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
