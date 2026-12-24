package com.wadhakkir.feature.prayer.data

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wadhakkir.MainActivity
import com.wadhakkir.R
import com.wadhakkir.core.notifications.AlertChannel
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.core.notifications.AlertTone
import com.wadhakkir.core.notifications.DeliveryLogEntry
import com.wadhakkir.core.notifications.DeliveryOutcome
import com.wadhakkir.core.notifications.DeliveryPolicy
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.notifications.ReminderDeliveryLog
import com.wadhakkir.core.notifications.ReminderFamily
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.domain.BeforeAdhanAlert
import com.wadhakkir.feature.prayer.domain.PrayerContextContent
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerSchedule
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.prayer.domain.QuietAlertPolicy
import com.wadhakkir.feature.prayer.domain.RingMode
import com.wadhakkir.feature.worship.data.WorshipLibraryStore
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
 * The reminders around each prayer: [PrayerLocation.advanceMinutes] before it and
 * [PrayerLocation.afterMinutes] after it, using the same AlarmManager approach as the editorial reminders (exact when
 * permitted, inexact fallback otherwise). The Adhan at the prayer time is a separate family: see [AdhanScheduler]. Honest about
 * Doze/OEM delays. Reschedules on reboot / time / time-zone change.
 */
class PrayerNotifier(context: Context) {
    private val appContext = context.applicationContext

    fun ensureChannel() = AlertChannels.ensure(appContext)

    /**
     * The reminder before ([minutesBefore] > 0) or after a prayer; the tap opens every item its text used.
     * [quiet] is what the user wants before the Adhan while the phone is silent.
     */
    fun show(prayer: PrayerName, minutesBefore: Int, after: Boolean = false, quiet: QuietAlert = QuietAlert.NONE): Boolean {
        val alert = if (after) BeforeAdhanAlert.ORDINARY else QuietAlertPolicy.choose(quiet, ringMode(), doNotDisturb())
        // The loud channel can be switched off on its own in the phone's settings: the ordinary one is used then.
        val channel = AlertChannel.PRAYER_LOUD.id.takeIf {
            alert == BeforeAdhanAlert.ALARM_TONE && NotificationAccess.isChannelEnabled(appContext, it)
        } ?: AlertChannel.PRAYER.id
        if (!NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(appContext) ||
            !NotificationAccess.isChannelEnabled(appContext, channel)
        ) return false
        val occasion = when { after -> "prayer_after"; minutesBefore == 0 -> "prayer_at"; else -> "prayer_before" }
        val message = PrayerMessage.of(appContext, prayer, occasion, minutesBefore)
        val deliveryId = java.util.UUID.randomUUID().hashCode() or Int.MIN_VALUE
        val n = NotificationCompat.Builder(appContext, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(message.title)
            .setContentText(message.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.expanded))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open(deliveryId, message.route))
            .apply {
                if (after) addAction(R.drawable.ic_notification, "أذكار الصلاة", open(deliveryId, "adhkar/hisn_25", "com.wadhakkir.READ_ADHKAR"))
                // The morning adhkar follow Fajr and the evening adhkar follow Asr: they open from here, without an alert of their own.
                if (after && prayer == PrayerName.FAJR) {
                    addAction(R.drawable.ic_notification, "أذكار الصباح", open(deliveryId, "adhkar/morning", "com.wadhakkir.READ_MORNING"))
                    addAction(R.drawable.ic_notification, "ورد القرآن", open(deliveryId, "quran_surahs", "com.wadhakkir.READ_QURAN"))
                }
                if (after && prayer == PrayerName.ASR) {
                    addAction(R.drawable.ic_notification, "أذكار المساء", open(deliveryId, "adhkar/evening", "com.wadhakkir.READ_EVENING"))
                }
            }
            .build()
        return try {
            NotificationManagerCompat.from(appContext).notify(deliveryId, n)
            if (alert == BeforeAdhanAlert.ORDINARY_AND_VIBRATE) vibrate()
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun ringMode(): RingMode = when (appContext.getSystemService(AudioManager::class.java)?.ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> RingMode.SILENT
        AudioManager.RINGER_MODE_VIBRATE -> RingMode.VIBRATE
        else -> RingMode.NORMAL
    }

    private fun doNotDisturb(): Boolean =
        when (appContext.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter) {
            null, NotificationManager.INTERRUPTION_FILTER_ALL, NotificationManager.INTERRUPTION_FILTER_UNKNOWN -> false
            else -> true
        }

    /** Two short pulses, sent as an alarm: Android drops a notification's own vibration while the phone is silent. */
    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        val pulses = VibrationEffect.createWaveform(longArrayOf(0, 300, 200, 300), -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(pulses, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pulses, AlertChannels.attributes(AlertTone.CHIME_AS_ALARM))
        }
    }

    private fun open(id: Int, route: String, intentAction: String? = null): PendingIntent = PendingIntent.getActivity(
        appContext, id,
        Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            action = intentAction // a different action keeps each button's own route
            putExtra(MainActivity.EXTRA_OPEN_ROUTE, route)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** The full text around one prayer: intention, preparation, a name of Allah with its ayah, dhikr and its benefit. */
data class PrayerMessage(val title: String, val body: String, val expanded: String, val route: String) {
    fun putInto(intent: Intent) {
        intent.putExtra("title", title).putExtra("body", body).putExtra("expanded", expanded).putExtra("route", route)
    }

    companion object {
        fun from(intent: Intent): PrayerMessage? {
            return PrayerMessage(
                title = intent.getStringExtra("title") ?: return null,
                body = intent.getStringExtra("body") ?: return null,
                expanded = intent.getStringExtra("expanded") ?: return null,
                route = intent.getStringExtra("route") ?: return null,
            )
        }

        fun of(context: Context, prayer: PrayerName, occasion: String, minutesBefore: Int): PrayerMessage {
            val day = WaDates.todayEpochDay()
            val picked = runCatching {
                WorshipLibraryStore.pick(
                    context, occasion, prayer.name.lowercase(), day, prayer.labelAr,
                    WorshipTimes.minutesPhraseAr(minutesBefore, WaDates::formatNumber),
                )
            }.getOrNull()
            if (picked != null) return PrayerMessage(picked.title, picked.body, picked.expanded, picked.route)
            // Only when the library cannot be read at all: the alert itself must never be lost.
            val body = when (occasion) {
                "prayer_after" -> PrayerContextContent.after(prayer, day)
                "prayer_at" -> "حان وقت صلاة ${prayer.labelAr}."
                else -> PrayerContextContent.lead(prayer, WaDates.formatNumber(minutesBefore.toLong()))
            }
            val title = when (occasion) {
                "prayer_after" -> "أذكار بعد ${prayer.labelAr}"
                "prayer_at" -> "حان وقت صلاة ${prayer.labelAr}"
                else -> PrayerContextContent.title(prayer)
            }
            val expanded = if (occasion == "prayer_after") body else body + "\n" + PrayerContextContent.intention(prayer, day)
            return PrayerMessage(title, body, expanded, "prayer_tracker")
        }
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
                val followUp = start.plusMinutes(loc.afterMinutes.toLong()).toInstant().toEpochMilli()
                val merged = com.wadhakkir.feature.prayer.domain.AdhanPolicy
                    .mergesAdvanceReminder(loc.remindersEnabled, loc.advanceMinutes, adhan, name)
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
                                // Deliver the prayer carried by this alarm even if Android delayed
                                // the broadcast beyond the old minute-based inference window.
                                val explicitPrayer = intent.getStringExtra(PrayerReminderScheduler.EXTRA_PRAYER)
                                    ?.let { name -> runCatching { PrayerName.valueOf(name) }.getOrNull() }
                                if (explicitPrayer != null) {
                                    val after = intent.getBooleanExtra("after", false)
                                    val now = System.currentTimeMillis()
                                    val late = (now - intent.getLongExtra("due", now)).coerceAtLeast(0)
                                    val remaining = (loc.advanceMinutes - (late / 60_000L).toInt()).coerceAtLeast(0)
                                    val slot = if (after) "${explicitPrayer.name}:after" else explicitPrayer.name
                                    val log = ReminderDeliveryLog.get(app)
                                    val outcome = when {
                                        late >= (if (after) 60L else loc.advanceMinutes + 15L) * 60_000L -> DeliveryOutcome.SKIPPED_LATE
                                        DeliveryPolicy.isDuplicate(log.entries(), ReminderFamily.PRAYER, slot, now) -> DeliveryOutcome.SKIPPED_DUPLICATE
                                        PrayerNotifier(app).show(explicitPrayer, remaining, after, loc.quietAlert) -> DeliveryOutcome.POSTED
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
                                    if (upcoming != null) PrayerNotifier(app).show(upcoming, loc.advanceMinutes, quiet = loc.quietAlert)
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
