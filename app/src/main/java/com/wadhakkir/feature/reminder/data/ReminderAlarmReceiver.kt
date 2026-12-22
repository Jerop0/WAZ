package com.wadhakkir.feature.reminder.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wadhakkir.core.notifications.DeliveryLogEntry
import com.wadhakkir.core.notifications.DeliveryOutcome
import com.wadhakkir.core.notifications.DeliveryPolicy
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.notifications.ReminderDeliveryLog
import com.wadhakkir.core.notifications.ReminderFamily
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
                    ACTION_REMINDER -> deliverReminder(
                        app, repository, notifier, scheduler,
                        intent.getLongExtra("scheduled_ms", System.currentTimeMillis()),
                        intent.getStringExtra(EXTRA_KIND),
                    )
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
        kindName: String?,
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

        val zone = java.time.ZoneId.systemDefault()
        val log = ReminderDeliveryLog.get(appContext)
        fun record(outcome: DeliveryOutcome) = log.record(
            DeliveryLogEntry(
                family = ReminderFamily.GENERAL,
                slot = scheduledMs.toString(),
                scheduledMs = scheduledMs,
                receivedMs = now,
                finishedMs = System.currentTimeMillis(),
                outcome = outcome,
                exactAllowed = scheduler.canScheduleExactAlarms(),
            ),
        )
        // Android may hold an alarm back for hours. Skip it instead of showing a stale or second
        // reminder, or one inside quiet hours; the next slot is scheduled as usual.
        val skip = when {
            settings.mode == ReminderMode.FIXED_TIMES &&
                DeliveryPolicy.isTooLate(scheduledMs, now, DeliveryPolicy.MAX_LATE_GENERAL_MS) -> DeliveryOutcome.SKIPPED_LATE
            com.wadhakkir.feature.reminder.domain.ReminderSchedule.isQuiet(settings, now, zone) -> DeliveryOutcome.SKIPPED_QUIET
            DeliveryPolicy.isDuplicate(log.entries(), ReminderFamily.GENERAL, scheduledMs.toString(), now) -> DeliveryOutcome.SKIPPED_DUPLICATE
            else -> null
        }
        if (skip != null) {
            record(skip)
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
            // Alarms set by older versions carry no kind: infer it as those versions did.
            val posts = com.wadhakkir.feature.reminder.domain.SlotKind.entries.firstOrNull { it.name == kindName }
                ?.let { it == com.wadhakkir.feature.reminder.domain.SlotKind.POST }
                ?: com.wadhakkir.feature.reminder.domain.ReminderSchedule.isPostSlot(scheduledMs, zone)
            val local = java.time.Instant.ofEpochMilli(scheduledMs).atZone(zone)
            val day = local.toLocalDate().toEpochDay()
            val morning = !posts && local.hour == 7 && local.minute == 0
            val catalog = com.wadhakkir.feature.worship.data.WorshipCatalog.state.value
            val ids = when {
                posts -> catalog?.postPool("21:00")
                morning -> catalog?.postPool("07:00")
                else -> null
            }.orEmpty()
            val postAlreadyToday = (posts || ids.isNotEmpty()) && stream?.postDeliveredOn(now, zone) == true
            val linked = if (!postAlreadyToday && ids.isNotEmpty()) stream?.linked(now, ids, day) else null
            if (!posts && linked == null) {
                val contexts = if (morning) setOf("morning", "work", "food", "daily") else setOf("daily", "work", "food")
                val picked = runCatching {
                    com.wadhakkir.feature.worship.data.WorshipLibraryStore.pick(appContext, "daily", null, day, "", "")
                }.getOrNull()
                delivered = presenter.present(
                    ReminderPayload(
                        title = picked?.title ?: "جدّد نيّتك",
                        body = picked?.body ?: catalog?.intention(contexts, day + local.hour)
                            ?: com.wadhakkir.feature.reminder.domain.ReminderSchedule.intention(scheduledMs, zone),
                        fullBody = picked?.expanded.orEmpty(),
                        categoryLabel = "نية اليوم",
                        route = picked?.route ?: "today",
                        actionLabel = if (picked != null) "اقرأ" else "افتح اليوم",
                        channel = channel,
                    ),
                )
            }
            // Preserve the one-post-per-day cap even when an editor links the morning slot.
            val c = linked ?: if (posts && !postAlreadyToday) stream?.next(now)?.candidate else null
            if (stream != null && c != null) {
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
                        companionFor = com.wadhakkir.feature.content.data.LibraryPosts.subjectOf(c.topicId),
                    ),
                )
                // History is written only for what the user was actually shown.
                if (delivered) stream.recordDelivered(c, now)
            }
            record(
                when {
                    delivered -> DeliveryOutcome.POSTED
                    postAlreadyToday -> DeliveryOutcome.SKIPPED_DUPLICATE
                    posts && c == null -> DeliveryOutcome.NOTHING_TO_SHOW
                    else -> DeliveryOutcome.BLOCKED
                },
            )
            // Nothing deliverable (empty library, everything cooling down, or a cold alarm before
            // app init): show nothing rather than an unrelated or fabricated reminder. The next
            // alarm is still scheduled below, so the cadence resumes as soon as content exists.
            // Record the alarm tick even when Android currently blocks display. This preserves the
            // selected interval/daily cadence and prevents a tight retry loop while denied.
            repository.recordShown(now, delivered = delivered)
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
        const val EXTRA_KIND = "slot_kind"

        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
