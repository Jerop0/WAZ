package com.wadhakkir.feature.prayer.data

import android.app.AlarmManager
import android.app.Notification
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
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.core.notifications.ReminderDeliveryLog
import com.wadhakkir.core.notifications.ReminderFamily
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.notice.data.NoticeMessage
import com.wadhakkir.feature.notice.data.Notices
import com.wadhakkir.feature.prayer.domain.AdhanCatalog
import com.wadhakkir.feature.prayer.domain.AdhanDue
import com.wadhakkir.feature.prayer.domain.AdhanPolicy
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.PhoneAlert
import com.wadhakkir.feature.prayer.domain.PrayerChannels
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.SoundMoment
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerSchedule
import com.wadhakkir.feature.worship.domain.Moment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId

/** Notifications of the prayer time itself. The channel carries the sound the user chose, see [PrayerChannels]. */
object AdhanNotifier {
    /** Only the playing foreground service uses this; finished and ordinary alerts get [AdhanPolicy.notificationId]. */
    const val NOTIFICATION_ID = 2101

    fun canPost(context: Context, channel: String): Boolean =
        NotificationGate.masterEnabled && NotificationAccess.areNotificationsEnabled(context) &&
            NotificationAccess.isChannelEnabled(context, channel)

    /** [stop] is set only while a recording plays: the action and dismissing both stop it. */
    fun build(
        context: Context,
        prayer: PrayerName,
        channel: String,
        stop: PendingIntent? = null,
        id: Int = AdhanPolicy.notificationId(prayer, WaDates.todayEpochDay()),
        message: NoticeMessage,
    ): Notification {
        val builder = Notices.builder(
            context, channel, id, message,
            must = listOfNotNull(stop?.let { NotificationCompat.Action(0, "إيقاف الأذان", it) }),
        )
            .setPriority(if (stop == null) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(stop == null)
        if (stop != null) {
            builder.setDeleteIntent(stop).setOngoing(true)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    fun show(context: Context, prayer: PrayerName, channel: String, message: NoticeMessage, moment: SoundMoment = SoundMoment.AT): Boolean {
        if (!canPost(context, channel)) return false
        val id = AdhanPolicy.notificationId(prayer, WaDates.todayEpochDay(), moment)
        return try {
            NotificationManagerCompat.from(context).notify(id, build(context, prayer, channel, id = id, message = message))
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * Sends one of the two prayer alerts with the sound the user chose for it. The channels are brought in step with the
     * present choices first, so the alert can never use a channel, and so a sound, of an older choice.
     */
    fun send(
        app: Context, moment: SoundMoment, prayer: PrayerName, settings: AdhanSettings, catalog: AdhanCatalog, quiet: QuietAlert, message: NoticeMessage,
    ): Boolean {
        AlertChannels.ensure(app)
        AlertChannels.ensurePrayer(app, settings, quiet)
        val choice = settings.soundOf(moment, prayer)
        val sound = AdhanPolicy.presentation(
            choice, hasRecording = catalog.recordingFor(prayer, choice) != null, phoneAudible = PhoneSound.isAudible(app),
            canStartPlayback = NotificationAccess.canScheduleExactAlarms(app), fileReady = SoundFiles.isReady(app, choice),
        )
        // A lost file: the channel of that file has no sound, and the choice stays saved so that the settings can say so.
        val spoken = if (sound == SoundChoice.SILENT) choice else sound
        val alert = PhoneSound.alert(app, quiet, spoken)
        if (sound.sound.played) {
            val own = PrayerChannels.id(moment, sound)
            // Without a visible stop control a recording must not play.
            if (canPost(app, own) && canPost(app, AlertChannel.ADHAN_PLAYING.id) && AdhanPlaybackService.start(app, prayer, moment, message)) return true
            return show(app, prayer, PrayerChannels.id(moment, PrayerChannels.fallback(sound)), message, moment)
        }
        val shown = show(app, prayer, PhoneSound.channel(app, moment, spoken, alert), message, moment)
        if (shown && alert == PhoneAlert.ORDINARY_AND_VIBRATE) PhoneSound.vibrate(app)
        return shown
    }
}

/** One alarm for the next enabled prayer time. Independent of the advance reminder's alarm. */
class AdhanScheduler(
    context: Context,
    private val repository: PrayerRepository,
    private val locationPrefs: PrayerLocationPrefs,
    private val adhanPrefs: AdhanPrefs,
) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Null when the Adhan is off or prayer times are not configured: nothing is ever guessed. */
    suspend fun nextDue(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): AdhanDue? {
        val settings = adhanPrefs.settings.first()
        val location = locationPrefs.location.first()
        if (!settings.enabled || settings.prayers.isEmpty() || !location.isConfigured) return null
        val today = WaDates.epochDayOf(nowMs, zone)
        val times = listOf(today, today + 1).flatMap { day ->
            val date = LocalDate.ofEpochDay(day)
            val offset = zone.rules.getOffset(date.atTime(12, 0).atZone(zone).toInstant()).totalSeconds / 3600.0
            repository.autofillTimes(day, location, offset)
            val row = repository.getOrCreateToday(day)
            PrayerSchedule.all.mapNotNull { prayer ->
                val minute = row.minuteOf(prayer) ?: return@mapNotNull null
                AdhanDue(prayer, date.atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli())
            }
        }
        return AdhanPolicy.next(times, settings, nowMs)
    }

    @Synchronized
    fun scheduleNext() {
        val due = if (NotificationGate.masterEnabled) runBlocking { nextDue(System.currentTimeMillis()) } else null
        if (due == null) {
            cancel()
            return
        }
        val alarm = pendingIntent(due)
        if (NotificationAccess.canScheduleExactAlarms(appContext)) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due.atMs, alarm)
                return
            } catch (_: SecurityException) {
                // Access was revoked in between: use the approximate alarm below.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due.atMs, alarm)
    }

    fun cancel() = alarmManager.cancel(pendingIntent(null))

    private fun pendingIntent(due: AdhanDue?): PendingIntent = PendingIntent.getBroadcast(
        appContext, REQUEST_CODE,
        Intent(appContext, AdhanReceiver::class.java).apply {
            action = ACTION
            if (due != null) {
                putExtra(EXTRA_PRAYER, due.prayer.name)
                putExtra(EXTRA_DUE, due.atMs)
            }
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION = "com.wadhakkir.action.ADHAN"
        const val EXTRA_PRAYER = "prayer_name"
        const val EXTRA_DUE = "due"
        private const val REQUEST_CODE = 0x0480
    }
}

/** Fires at the prayer time, then re-arms. Also re-arms after boot, update, time and zone changes. */
class AdhanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext
        val container = (app as? WaDhakkirApp)?.container ?: return
        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                keepRunning(TAG, "showing the Adhan") {
                    if (intent?.action == AdhanScheduler.ACTION) {
                        val prayer = PrayerName.entries.firstOrNull { it.name == intent.getStringExtra(AdhanScheduler.EXTRA_PRAYER) }
                        val due = intent.getLongExtra(AdhanScheduler.EXTRA_DUE, 0L)
                        if (prayer != null && due > 0L) deliver(app, container.adhanPrefs, container.prayerLocationPrefs, prayer, due)
                    }
                }
            } finally {
                runCatching { container.adhanScheduler.scheduleNext() }
                    .onFailure { Log.e(TAG, "scheduling the next Adhan failed", it) }
                pendingResult.finish()
            }
        }
    }

    private suspend fun deliver(app: Context, prefs: AdhanPrefs, location: PrayerLocationPrefs, prayer: PrayerName, dueMs: Long) {
        val settings = prefs.settings.first()
        // The choice may have changed after this alarm was set.
        val place = location.location.first()
        if (!NotificationGate.masterEnabled || !settings.isOn(prayer) || !place.isConfigured) return
        val now = System.currentTimeMillis()
        val log = ReminderDeliveryLog.get(app)
        val exact = NotificationAccess.canScheduleExactAlarms(app)
        val outcome = when {
            DeliveryPolicy.isTooLate(dueMs, now, AdhanPolicy.MAX_LATE_MS) -> DeliveryOutcome.SKIPPED_LATE
            DeliveryPolicy.isDuplicate(log.entries(), ReminderFamily.ADHAN, prayer.name, now) -> DeliveryOutcome.SKIPPED_DUPLICATE
            else -> {
                // The intention, the name of Allah and its ayah are shown with the call itself.
                val message = PrayerNotice.of(app, prayer, Moment.AT, 0)
                val shown = AdhanNotifier.send(app, SoundMoment.AT, prayer, settings, prefs.catalog, place.quietAlert, message)
                if (shown) DeliveryOutcome.POSTED else DeliveryOutcome.BLOCKED
            }
        }
        log.record(DeliveryLogEntry(ReminderFamily.ADHAN, prayer.name, dueMs, now, System.currentTimeMillis(), outcome, exact))
    }

    private companion object {
        const val TAG = "WaAdhan"
        val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
