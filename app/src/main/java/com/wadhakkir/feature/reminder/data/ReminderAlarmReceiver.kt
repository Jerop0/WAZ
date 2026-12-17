package com.wadhakkir.feature.reminder.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.feature.reminder.domain.ReminderMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Receives the general-reminder alarm, delivers it, and schedules the next occurrence. */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext

        // Application.onCreate normally initializes these. The fallback keeps direct/cold alarm
        // broadcasts functional without losing the persisted settings or built-in sentence catalog.
        val prefs = ReminderPreferencesRepository(app)
        val fallbackRepo = ReminderRepository(prefs, InMemoryReminderSentenceDao())
        val repository = ReminderDependencies.repository ?: fallbackRepo
        val notifier = ReminderDependencies.notifier ?: ReminderNotifier(app)
        val scheduler = ReminderDependencies.scheduler ?: ReminderAlarmScheduler(app, repository)

        notifier.ensureChannels()
        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                when (action) {
                    ACTION_REMINDER -> deliverReminder(app, repository, notifier, scheduler, intent.getLongExtra("scheduled_ms", System.currentTimeMillis()))
                    ACTION_PAUSE -> {
                        repository.pauseUntil(System.currentTimeMillis() + 60 * 60 * 1000L)
                        notifier.cancelReminder()
                        scheduler.scheduleNext()
                    }
                }
            } catch (_: Exception) {
                // A delivery/database failure must not crash the process or strand the next alarm.
                runCatching { scheduler.scheduleNext() }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun deliverReminder(
        appContext: Context,
        repository: ReminderRepository,
        notifier: ReminderNotifier,
        scheduler: ReminderAlarmScheduler,
        scheduledMs: Long,
    ) {
        if (!NotificationGate.masterEnabled) {
            scheduler.cancel()
            return
        }
        val now = System.currentTimeMillis()
        repository.reconcileDayCounters(now)
        val settings = repository.settings.first()
        if (!settings.enabled) {
            scheduler.cancel()
            return
        }
        if (settings.pausedUntilEpochMs != null && settings.pausedUntilEpochMs > now) {
            scheduler.scheduleNext()
            return
        }

        try {
            val channel = when (settings.mode) {
                ReminderMode.FIXED_TIMES -> ReminderNotifier.CHANNEL_SCHEDULED
                ReminderMode.INTERVAL -> ReminderNotifier.CHANNEL_REPEATING
            }

            val presenter = ReminderDependencies.presenter ?: ReminderPresenter(appContext, AppPrefs(appContext), notifier)
            val stream = ReminderDependencies.generalStream

            // The general stream (weighted categories, history, cooldowns, deferred queue) chooses what
            // to show. Prayer alerts and morning/evening/sleep adhkar are separate alarms and are
            // never displaced by it.
            var delivered = false
            val zone = java.time.ZoneId.systemDefault()
            val posts = com.wadhakkir.feature.reminder.domain.ReminderSchedule.isPostSlot(scheduledMs, zone)
            if (!posts) {
                presenter.present(
                    ReminderPayload(
                        title = "جدّد نيّتك",
                        body = com.wadhakkir.feature.reminder.domain.ReminderSchedule.intention(scheduledMs, zone),
                        categoryLabel = "نية اليوم",
                        route = "today",
                        actionLabel = "افتح اليوم",
                        channel = channel,
                    ),
                )
            }
            val selection = if (posts) stream?.next(now) else null
            if (stream != null && selection != null) {
                val c = selection.candidate
                delivered = presenter.present(
                    ReminderPayload(
                        title = c.title,
                        body = c.body,
                        categoryLabel = c.category.labelAr,
                        route = c.route,
                        actionLabel = c.actionLabel,
                        channel = channel,
                        hasVideo = c.hasVideo,
                        thumbnailPath = c.thumbnailPath,
                        fullBody = c.fullBody,
                        videoPath = c.videoPath,
                        videoPending = c.videoPending,
                        videoMediaId = c.videoMediaId,
                        videoDownloading = c.videoDownloading,
                    ),
                )
                // History is written only for what the user was actually shown.
                if (delivered) stream.recordDelivered(c, now)
            }
            // Nothing deliverable (empty library, everything cooling down, or a cold alarm before
            // app init): show nothing rather than an unrelated or fabricated reminder. The next
            // alarm is still scheduled below, so the cadence resumes as soon as content exists.
            // Record the alarm tick even when Android currently blocks display. This preserves the
            // selected interval/daily cadence and prevents a tight retry loop while denied.
            repository.recordShown(now)
            // Keep deletions and edits flowing to this phone: queue a background content check at most
            // every 10 minutes (runs only when online; never blocks this delivery).
            runCatching {
                (appContext as? com.wadhakkir.WaDhakkirApp)?.container?.contentSyncPrefs?.let {
                    com.wadhakkir.feature.content.sync.ContentSyncScheduler.refreshIfStale(appContext, it, now)
                }
            }
        } finally {
            scheduler.scheduleNext()
        }
    }

    companion object {
        const val ACTION_REMINDER = "com.wadhakkir.action.REMINDER_ALARM"
        const val ACTION_PAUSE = "com.wadhakkir.action.REMINDER_PAUSE"

        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
