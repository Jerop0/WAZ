package com.wadhakkir.feature.azkar.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
import com.wadhakkir.feature.azkar.domain.AdhkarReminderContent
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.worship.data.WorshipLibraryStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId

/**
 * Adhkar reminders tied to the prayer schedule the app already computes from the saved city
 * (no GPS): morning adhkar after Fajr, evening adhkar after Asr, sleep adhkar at a
 * user-chosen evening time. These are SEPARATE from the general 100-sentence reminders and
 * from prayer reminders (own channel, own alarm id), so none cancels the others. They update
 * when prayer times change (recomputed each schedule) and reschedule on reboot / time / zone.
 *
 * Scholarly note surfaced in the UI: the preferred windows are after Fajr→sunrise (morning)
 * and after Asr→sunset (evening); if missed they may still be read later — we remind, we do
 * not invalidate.
 */
data class AdhkarReminderSettings(
    val morningEnabled: Boolean = false,
    val eveningEnabled: Boolean = false,
    val sleepEnabled: Boolean = false,
    val morningOffsetMin: Int = 30,     // after Fajr
    val eveningOffsetMin: Int = 0,      // after Asr
    val sleepMinute: Int = 22 * 60,     // configurable evening time
) {
    /** True when any adhkar period is on — used by the simple one-switch control. */
    val anyEnabled: Boolean get() = morningEnabled || eveningEnabled || sleepEnabled
}

private val Context.adhkarStore: DataStore<Preferences> by preferencesDataStore(name = "adhkar_reminder_prefs")

class AdhkarReminderPrefs(context: Context) {
    private val store = context.applicationContext.adhkarStore
    private object K {
        val M = booleanPreferencesKey("morning")
        val E = booleanPreferencesKey("evening")
        val S = booleanPreferencesKey("sleep")
        val MO = intPreferencesKey("morning_offset")
        val EO = intPreferencesKey("evening_offset")
        val SM = intPreferencesKey("sleep_minute")
    }
    val settings: Flow<AdhkarReminderSettings> = store.data.map { p ->
        AdhkarReminderSettings(
            morningEnabled = p[K.M] ?: false,
            eveningEnabled = p[K.E] ?: false,
            sleepEnabled = p[K.S] ?: false,
            morningOffsetMin = p[K.MO] ?: 30,
            eveningOffsetMin = p[K.EO] ?: 0,
            sleepMinute = p[K.SM] ?: 22 * 60,
        )
    }
    suspend fun setMorning(v: Boolean) { store.edit { it[K.M] = v } }
    suspend fun setEvening(v: Boolean) { store.edit { it[K.E] = v } }
    suspend fun setSleep(v: Boolean) { store.edit { it[K.S] = v } }
    suspend fun setSleepMinute(m: Int) { store.edit { it[K.SM] = m.coerceIn(0, 24 * 60 - 1) } }
    /** Turn every adhkar period on/off together (the simple one-switch control). */
    suspend fun setAll(v: Boolean) { store.edit { it[K.M] = v; it[K.E] = v; it[K.S] = v } }
}

object AdhkarReminderNotifier {
    const val CHANNEL = "adhkar_reminder"
    const val NOTIFICATION_ID = 3001

    fun ensureChannel(context: Context) {
        if (!AlertPlan.SEPARATE_WORSHIP_ALERTS) return
        val m = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        m.createNotificationChannel(
            NotificationChannel(CHANNEL, "تذكير الأذكار", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "تذكير بأذكار الصباح والمساء والنوم" },
        )
    }

    fun show(context: Context, sectionId: String, title: String): Boolean {
        val message = AdhkarReminderContent.message(
            sectionId = sectionId,
            sectionTitle = title,
            benefits = runCatching { AzkarRepository(context).benefits() }.getOrDefault(emptyList()),
            epochDay = WaDates.epochDayOf(System.currentTimeMillis(), ZoneId.systemDefault()),
        )
        if (!NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(context) ||
            !NotificationAccess.isChannelEnabled(context, CHANNEL)
        ) return false
        val occasion = when (sectionId) { "morning" -> "adhkar_morning"; "evening" -> "adhkar_evening"; else -> "sleep" }
        val worship = runCatching {
            WorshipLibraryStore.pick(context, occasion, null, WaDates.todayEpochDay(), "", "")
        }.getOrNull()
        val deliveryId = java.util.UUID.randomUUID().hashCode() or Int.MIN_VALUE
        val open = PendingIntent.getActivity(
            context, deliveryId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_ROUTE, message.route)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(message.title)
            .setContentText(worship?.body ?: message.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(worship?.expanded ?: message.bigText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(deliveryId, n)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}

object AdhkarDependencies {
    @Volatile var prayerRepository: PrayerRepository? = null
    @Volatile var prayerLocationPrefs: PrayerLocationPrefs? = null
    @Volatile var adhkarPrefs: AdhkarReminderPrefs? = null
    @Volatile var scheduler: AdhkarReminderScheduler? = null

    fun init(pr: PrayerRepository, plp: PrayerLocationPrefs, ap: AdhkarReminderPrefs, s: AdhkarReminderScheduler) {
        if (prayerRepository == null) {
            prayerRepository = pr; prayerLocationPrefs = plp; adhkarPrefs = ap; scheduler = s
        }
    }
}

/** One scheduled reminder: which section + its time in epoch ms. */
private data class Due(val sectionId: String, val title: String, val atMs: Long)

class AdhkarReminderScheduler(
    context: Context,
    private val prayerRepository: PrayerRepository,
    private val prayerLocationPrefs: PrayerLocationPrefs,
    private val adhkarPrefs: AdhkarReminderPrefs,
) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun tzHours(epochDay: Long, zone: ZoneId): Double {
        val instant = LocalDate.ofEpochDay(epochDay).atTime(12, 0).atZone(zone).toInstant()
        return zone.rules.getOffset(instant).totalSeconds / 3600.0
    }

    private fun atMs(epochDay: Long, minute: Int, zone: ZoneId): Long =
        LocalDate.ofEpochDay(epochDay).atStartOfDay().plusMinutes(minute.toLong()).atZone(zone).toInstant().toEpochMilli()

    private suspend fun nextDue(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Due? {
        val s = adhkarPrefs.settings.first()
        if (!s.morningEnabled && !s.eveningEnabled && !s.sleepEnabled) return null
        val loc = prayerLocationPrefs.location.first()
        val today = WaDates.epochDayOf(nowMs, zone)
        val all = mutableListOf<Due>()
        for (day in listOf(today, today + 1)) {
            if (loc.isConfigured && (s.morningEnabled || s.eveningEnabled)) {
                prayerRepository.autofillTimes(day, loc, tzHours(day, zone))
            }
            val row = prayerRepository.getOrCreateToday(day)
            if (s.morningEnabled) row.minuteOf(PrayerName.FAJR)?.let {
                all += Due("morning", "أذكار الصباح", atMs(day, it + s.morningOffsetMin, zone))
            }
            if (s.eveningEnabled) row.minuteOf(PrayerName.ASR)?.let {
                all += Due("evening", "أذكار المساء", atMs(day, it + s.eveningOffsetMin, zone))
            }
            if (s.sleepEnabled) all += Due("sleep", "أذكار النوم", atMs(day, s.sleepMinute, zone))
        }
        return all.filter { it.atMs > nowMs + 1000L }.minByOrNull { it.atMs }
    }

    /** Next reminder wall-clock ms, or null when every period is off or has no time. */
    suspend fun nextReminderMs(nowMs: Long): Long? = nextDue(nowMs)?.atMs

    @Synchronized
    fun scheduleNext() {
        // Master switch (الإشعارات العامة): when off, cancel and schedule nothing.
        // The separate adhkar alerts are off for everyone: see [AlertPlan].
        if (!NotificationGate.masterEnabled || !AlertPlan.SEPARATE_WORSHIP_ALERTS) { cancel(); return }
        val due = runBlocking { nextDue(System.currentTimeMillis()) }
        if (due == null) { cancel(); return }
        val pi = pendingIntent(due.sectionId, due.title, due.atMs)
        val canExact = NotificationAccess.canScheduleExactAlarms(appContext)
        if (canExact) {
            try { alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due.atMs, pi); return }
            catch (_: SecurityException) { }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due.atMs, pi)
    }

    fun cancel() = alarmManager.cancel(pendingIntent("", ""))

    private fun pendingIntent(sectionId: String, title: String, dueMs: Long = 0L): PendingIntent = PendingIntent.getBroadcast(
        appContext, REQUEST_CODE,
        Intent(appContext, AdhkarReminderReceiver::class.java).apply {
            action = ACTION
            putExtra("section", sectionId)
            putExtra("title", title)
            putExtra("due", dueMs)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION = "com.wadhakkir.action.ADHKAR_REMINDER"
        private const val REQUEST_CODE = 0x0470
    }
}

class AdhkarReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext
        AdhkarReminderNotifier.ensureChannel(app)
        val scheduler = AdhkarDependencies.scheduler ?: return
        val pendingResult = goAsync()
        adhkarReceiverScope.launch {
            try {
                if (intent?.action == AdhkarReminderScheduler.ACTION && NotificationGate.masterEnabled && AlertPlan.SEPARATE_WORSHIP_ALERTS) {
                    val section = intent.getStringExtra("section")
                    val title = intent.getStringExtra("title") ?: "الأذكار"
                    val prefs = AdhkarDependencies.adhkarPrefs
                    val settings = prefs?.settings?.first()
                    val stillEnabled = when (section) {
                        "morning" -> settings?.morningEnabled == true
                        "evening" -> settings?.eveningEnabled == true
                        "sleep" -> settings?.sleepEnabled == true
                        else -> false
                    }
                    // A switch may have changed after this alarm was created; never post stale work.
                    if (stillEnabled && !section.isNullOrEmpty()) {
                        deliver(app, section, title, intent.getLongExtra("due", System.currentTimeMillis()))
                    }
                }
                scheduler.scheduleNext()
            } catch (_: Exception) {
                runCatching { scheduler.scheduleNext() }
            } finally {
                pendingResult.finish()
            }
        }
    }

    /** Shows the reminder unless Android held it back for hours or it was already shown. */
    private fun deliver(app: Context, section: String, title: String, dueMs: Long) {
        val now = System.currentTimeMillis()
        val log = ReminderDeliveryLog.get(app)
        val outcome = when {
            DeliveryPolicy.isTooLate(dueMs, now, DeliveryPolicy.MAX_LATE_ADHKAR_MS) -> DeliveryOutcome.SKIPPED_LATE
            DeliveryPolicy.isDuplicate(log.entries(), ReminderFamily.ADHKAR, section, now) -> DeliveryOutcome.SKIPPED_DUPLICATE
            AdhkarReminderNotifier.show(app, section, title) -> DeliveryOutcome.POSTED
            else -> DeliveryOutcome.BLOCKED
        }
        log.record(
            DeliveryLogEntry(
                ReminderFamily.ADHKAR, section, dueMs, now, System.currentTimeMillis(), outcome,
                NotificationAccess.canScheduleExactAlarms(app),
            ),
        )
    }

    companion object {
        private val adhkarReceiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
