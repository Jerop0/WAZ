package com.wadhakkir.feature.prayer.data

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wadhakkir.MainActivity
import com.wadhakkir.R
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.core.notifications.DeliveryLogEntry
import com.wadhakkir.core.notifications.DeliveryOutcome
import com.wadhakkir.core.notifications.DeliveryPolicy
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.notifications.ReminderDeliveryLog
import com.wadhakkir.core.notifications.ReminderFamily
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.domain.AdhanDue
import com.wadhakkir.feature.prayer.domain.AdhanPolicy
import com.wadhakkir.feature.prayer.domain.AdhanSound
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerSchedule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId

/** Notifications of the prayer time itself, in their own channels. */
object AdhanNotifier {
    const val CHANNEL_TONE = "adhan_tone"
    const val CHANNEL_SILENT = "adhan_silent"
    /** Only the playing foreground service uses this; finished and ordinary alerts get [AdhanPolicy.notificationId]. */
    const val NOTIFICATION_ID = 2101

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_TONE, "دخول وقت الصلاة", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "إشعار بنغمة قصيرة عند دخول وقت الصلاة" },
                NotificationChannel(CHANNEL_SILENT, "دخول وقت الصلاة (دون نغمة)", NotificationManager.IMPORTANCE_LOW)
                    .apply {
                        description = "إشعار صامت، وإشعار التحكم أثناء تشغيل الأذان"
                        setSound(null, null)
                        enableVibration(false)
                    },
            ),
        )
    }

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
        intention: String? = null,
    ): Notification {
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_ROUTE, "prayer_tracker")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("حان وقت صلاة ${prayer.labelAr}")
            .setContentText(if (stop != null) "يُشغَّل الأذان الآن" else "بحسب المدينة وطريقة الحساب التي اخترتها")
            .setPriority(if (channel == CHANNEL_TONE) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(stop == null)
        val lead = intention ?: if (stop != null) "يُشغَّل الأذان الآن" else "حان وقت صلاة ${prayer.labelAr}"
        builder.setStyle(NotificationCompat.BigTextStyle().bigText(
            com.wadhakkir.core.notifications.DivineNames.append(lead, lead, WaDates.todayEpochDay() * 5 + prayer.ordinal + 1),
        ))
        if (stop != null) {
            builder.addAction(0, "إيقاف الأذان", stop).setDeleteIntent(stop).setOngoing(true)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    fun show(context: Context, prayer: PrayerName, sound: AdhanSound, intention: String? = null): Boolean {
        val channel = if (sound == AdhanSound.SILENT) CHANNEL_SILENT else CHANNEL_TONE
        if (!canPost(context, channel)) return false
        val id = AdhanPolicy.notificationId(prayer, WaDates.todayEpochDay())
        return try {
            NotificationManagerCompat.from(context).notify(id, build(context, prayer, channel, id = id, intention = intention))
            true
        } catch (_: SecurityException) {
            false
        }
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
                if (intent?.action == AdhanScheduler.ACTION) {
                    val prayer = PrayerName.entries.firstOrNull { it.name == intent.getStringExtra(AdhanScheduler.EXTRA_PRAYER) }
                    val due = intent.getLongExtra(AdhanScheduler.EXTRA_DUE, 0L)
                    if (prayer != null && due > 0L) deliver(app, container.adhanPrefs, container.prayerLocationPrefs, prayer, due)
                }
            } catch (e: java.io.IOException) {
                Log.e(TAG, "reading the Adhan settings failed", e)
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
        // The advance reminder at 0 minutes was not scheduled (see PrayerReminderScheduler): its intention goes here.
        val intention = if (AdhanPolicy.mergesAdvanceReminder(place.remindersEnabled, place.advanceMinutes, settings, prayer)) {
            com.wadhakkir.feature.prayer.domain.PrayerContextContent.intention(prayer, WaDates.todayEpochDay())
        } else null
        val now = System.currentTimeMillis()
        val log = ReminderDeliveryLog.get(app)
        val exact = NotificationAccess.canScheduleExactAlarms(app)
        val outcome = when {
            DeliveryPolicy.isTooLate(dueMs, now, AdhanPolicy.MAX_LATE_MS) -> DeliveryOutcome.SKIPPED_LATE
            DeliveryPolicy.isDuplicate(log.entries(), ReminderFamily.ADHAN, prayer.name, now) -> DeliveryOutcome.SKIPPED_DUPLICATE
            else -> {
                AdhanNotifier.ensureChannels(app)
                val recording = prefs.catalog.recordingFor(prayer, settings.recordingId)
                val sound = AdhanPolicy.presentation(settings.sound, recording != null, phoneAudible(app), exact)
                val shown = if (sound == AdhanSound.FULL) {
                    // Without a visible stop control a recording must not play.
                    AdhanNotifier.canPost(app, AdhanNotifier.CHANNEL_SILENT) && AdhanPlaybackService.start(app, prayer) ||
                        AdhanNotifier.show(app, prayer, AdhanSound.TONE, intention)
                } else {
                    AdhanNotifier.show(app, prayer, sound, intention)
                }
                if (shown) DeliveryOutcome.POSTED else DeliveryOutcome.BLOCKED
            }
        }
        log.record(DeliveryLogEntry(ReminderFamily.ADHAN, prayer.name, dueMs, now, System.currentTimeMillis(), outcome, exact))
    }

    private fun phoneAudible(app: Context): Boolean {
        val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val notifications = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return audio.ringerMode == AudioManager.RINGER_MODE_NORMAL &&
            notifications.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL
    }

    private companion object {
        const val TAG = "WaAdhan"
        val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
