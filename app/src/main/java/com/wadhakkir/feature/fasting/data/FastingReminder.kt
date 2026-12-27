package com.wadhakkir.feature.fasting.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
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
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.fasting.domain.DayTimes
import com.wadhakkir.feature.fasting.domain.FastingAlert
import com.wadhakkir.feature.fasting.domain.FastingAlertKind
import com.wadhakkir.feature.fasting.domain.FastingCalendar
import com.wadhakkir.feature.fasting.domain.FastingMessages
import com.wadhakkir.feature.fasting.domain.FastingOccasion
import com.wadhakkir.feature.fasting.domain.FastingPlan
import com.wadhakkir.feature.notice.data.NoticeMessage
import com.wadhakkir.feature.notice.data.Notices
import com.wadhakkir.feature.notice.domain.NoticeSlot
import com.wadhakkir.feature.notice.domain.PageButton
import com.wadhakkir.feature.notice.domain.PagePost
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.feature.worship.domain.SectionKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId

/** Fasting notifications, in their own channel so the user can silence only them. */
object FastingNotifier {
    val CHANNEL: String get() = AlertChannel.FASTING.id

    fun ensureChannel(context: Context) = AlertChannels.ensure(context)

    /** One id per day and kind: an evening question never replaces a fasting-day reminder. */
    fun idOf(alert: FastingAlert): Int = 0x61000 + Math.floorMod(alert.date.toEpochDay(), 1000L).toInt() * 4 + alert.kind.ordinal

    /** The intention, a virtue from Bukhari, Muslim or Tirmidhi, a name of Allah with its ayah, then the reminder itself. */
    suspend fun show(context: Context, alert: FastingAlert, occasions: List<FastingOccasion>, title: String, text: String, sources: List<FastingSource>): Boolean {
        if (!NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(context) ||
            !NotificationAccess.isChannelEnabled(context, CHANNEL)
        ) return false
        val id = idOf(alert)
        val day = alert.date.toEpochDay()
        val virtue = FastingMessages.virtue(sources, occasions, day + alert.kind.ordinal)
        val message = Notices.compose(
            context, NoticeSlot(Moment.EVENING, tag = "fasting"), title,
            buttons = listOf(PageButton("أسرار الصيام وقواعده", "fasting")),
            own = buildMap {
                put(SectionKind.INTENTION, Notices.Own("النية", FastingMessages.intention(day)))
                virtue?.let {
                    val quote = "«${it.quoteAr}»"
                    put(SectionKind.BENEFIT, Notices.Own("الفائدة", quote, PagePost("fasting_${it.id}", "من فضل الصيام", quote, listOf(it.citationAr))))
                }
                put(SectionKind.MOMENT, Notices.Own(label(alert.kind), text))
            },
            route = "fasting",
        ) ?: NoticeMessage("none", title, text, listOf(label(alert.kind) to text))
        val asks = alert.kind == FastingAlertKind.EVE
        val answers = if (!asks) emptyList() else listOf(
            NotificationCompat.Action(0, "ناوي أصوم", answer(context, alert, id, intend = true)),
            NotificationCompat.Action(0, "ليس الآن", answer(context, alert, id, intend = false)),
        )
        val builder = Notices.builder(context, CHANNEL, id, message.copy(body = text), keep = asks, actions = answers)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        return try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun label(kind: FastingAlertKind): String = when (kind) {
        FastingAlertKind.EVE -> "صيام الغد"
        FastingAlertKind.BEFORE_FAJR -> "السحور"
        FastingAlertKind.MIDDAY -> "وأنت صائم"
        FastingAlertKind.BEFORE_MAGHRIB -> "قبل الإفطار"
    }

    private fun answer(context: Context, alert: FastingAlert, id: Int, intend: Boolean): PendingIntent =
        PendingIntent.getBroadcast(
            context, id * 2 + (if (intend) 1 else 0),
            Intent(context, FastingReminderReceiver::class.java).apply {
                action = FastingReminderScheduler.ACTION_ANSWER
                putExtra(FastingReminderScheduler.EXTRA_DAY, alert.date.toEpochDay())
                putExtra(FastingReminderScheduler.EXTRA_INTEND, intend)
                putExtra(FastingReminderScheduler.EXTRA_NOTIFICATION, id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

/** The times a fasting day turns on, the same corrected ones as the Adhan: iftar follows the Maghrib the user sees. */
internal fun PrayerLocation.fastingTimes(date: LocalDate, zone: ZoneId): DayTimes? {
    if (!isConfigured) return null
    val row = timesOn(date, date.atTime(12, 0).atZone(zone).offset.totalSeconds / 3600.0)
    return DayTimes(row[PrayerName.FAJR], row[PrayerName.DHUHR], row[PrayerName.MAGHRIB], row[PrayerName.ISHA])
}

class FastingReminderScheduler(
    context: Context,
    private val repository: FastingRepository,
    private val location: PrayerLocationPrefs,
) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    suspend fun next(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): FastingAlert? {
        val settings = repository.settings()
        if (!settings.enabled) return null
        val answers = repository.answers()
        val loc = location.location.first()
        return FastingPlan.next(nowMs, zone, settings, answers, repository.calendar()) { date ->
            times(date, zone, loc)
        }
    }

    suspend fun currentTimes(date: LocalDate, zone: ZoneId) = times(date, zone, location.location.first())

    private fun times(date: LocalDate, zone: ZoneId, loc: PrayerLocation): DayTimes? = loc.fastingTimes(date, zone)

    @Synchronized
    fun scheduleNext() {
        val alert = if (NotificationGate.masterEnabled) runBlocking { next(System.currentTimeMillis()) } else null
        if (alert == null) {
            cancel()
            return
        }
        val pi = pendingIntent(alert)
        if (NotificationAccess.canScheduleExactAlarms(appContext)) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alert.atMs, pi)
                return
            } catch (_: SecurityException) {
                // fall back below
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alert.atMs, pi)
    }

    fun cancel() = alarmManager.cancel(pendingIntent(null))

    private fun pendingIntent(alert: FastingAlert?): PendingIntent = PendingIntent.getBroadcast(
        appContext, REQUEST_CODE,
        Intent(appContext, FastingReminderReceiver::class.java).apply {
            action = ACTION_ALARM
            if (alert != null) {
                putExtra(EXTRA_KIND, alert.kind.name)
                putExtra(EXTRA_DAY, alert.date.toEpochDay())
                putExtra(EXTRA_DUE, alert.atMs)
            }
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_ALARM = "com.wadhakkir.action.FASTING_ALARM"
        const val ACTION_ANSWER = "com.wadhakkir.action.FASTING_ANSWER"
        const val EXTRA_KIND = "kind"
        const val EXTRA_DAY = "day"
        const val EXTRA_DUE = "due"
        const val EXTRA_INTEND = "intend"
        const val EXTRA_NOTIFICATION = "notification"
        private const val REQUEST_CODE = 0x0490
    }
}

/** Shows a fasting alarm, records an answer from the notification, and re-arms after boot or a clock change. */
class FastingReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext
        val container = (app as? WaDhakkirApp)?.container ?: return
        val pending = goAsync()
        scope.launch {
            try {
                when (intent?.action) {
                    FastingReminderScheduler.ACTION_ALARM -> deliver(app, container.fastingRepository, container.fastingScheduler, intent)
                    FastingReminderScheduler.ACTION_ANSWER -> {
                        val day = intent.getLongExtra(FastingReminderScheduler.EXTRA_DAY, 0L)
                        container.fastingRepository.prefs.answer(day, intent.getBooleanExtra(FastingReminderScheduler.EXTRA_INTEND, false), WaDates.todayEpochDay())
                        NotificationManagerCompat.from(app).cancel(intent.getIntExtra(FastingReminderScheduler.EXTRA_NOTIFICATION, 0))
                    }
                }
            } catch (e: java.io.IOException) {
                Log.e("WaFasting", "fasting reminder failed", e)
            } finally {
                runCatching { container.fastingScheduler.scheduleNext() }.onFailure { Log.e("WaFasting", "rescheduling failed", it) }
                pending.finish()
            }
        }
    }

    private suspend fun deliver(app: Context, repository: FastingRepository, scheduler: FastingReminderScheduler, intent: Intent) {
        val kind = FastingAlertKind.entries.firstOrNull { it.name == intent.getStringExtra(FastingReminderScheduler.EXTRA_KIND) } ?: return
        val date = LocalDate.ofEpochDay(intent.getLongExtra(FastingReminderScheduler.EXTRA_DAY, 0L))
        val alert = FastingAlert(kind, date, intent.getLongExtra(FastingReminderScheduler.EXTRA_DUE, 0L))
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val settings = repository.settings()
        val answers = repository.answers()
        val day = repository.dayOf(date)
        val log = ReminderDeliveryLog.get(app)
        // Re-checked at delivery: the settings, the answer or the region's Ramadan dates may have changed.
        val stillWanted = settings.enabled && when (kind) {
            FastingAlertKind.EVE -> FastingCalendar.wanted(day, settings.groups).isNotEmpty() &&
                date.toEpochDay() !in answers.intended && date.toEpochDay() !in answers.declined
            FastingAlertKind.BEFORE_FAJR -> settings.beforeFajr && date.toEpochDay() in answers.intended && day.noFast == null
            else -> date.toEpochDay() in answers.intended && day.noFast == null
        }
        if (!stillWanted) return
        if (kind == FastingAlertKind.EVE && answers.askDay == date.toEpochDay() && answers.askAt != alert.atMs) return
        val current = scheduler.currentTimes(date, zone)
        val outcome = when {
            FastingPlan.isStale(alert, now, zone, current) -> DeliveryOutcome.SKIPPED_LATE
            DeliveryPolicy.isDuplicate(log.entries(), ReminderFamily.FASTING, alert.slot, now) -> DeliveryOutcome.SKIPPED_DUPLICATE
            else -> {
                FastingNotifier.ensureChannel(app)
                val (title, text) = when (kind) {
                    FastingAlertKind.EVE -> "صيام الغد" to FastingMessages.eve(FastingCalendar.wanted(day, settings.groups), day.inShaban)
                    FastingAlertKind.BEFORE_FAJR -> "السحور" to "اقترب الفجر. تسحّر ولو بشربة ماء، وجدّد نيتك."
                    FastingAlertKind.MIDDAY -> "يومك صائم" to FastingMessages.tip(date.toEpochDay())
                    FastingAlertKind.BEFORE_MAGHRIB -> "اقترب المغرب" to "اقترب الإفطار. اغتنم الدقائق الأخيرة في الدعاء، وتقبّل الله صيامك."
                }
                if (FastingNotifier.show(app, alert, day.occasions, title, text, repository.sources)) DeliveryOutcome.POSTED else DeliveryOutcome.BLOCKED
            }
        }
        log.record(DeliveryLogEntry(ReminderFamily.FASTING, alert.slot, alert.atMs, now, System.currentTimeMillis(), outcome, NotificationAccess.canScheduleExactAlarms(app)))
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
