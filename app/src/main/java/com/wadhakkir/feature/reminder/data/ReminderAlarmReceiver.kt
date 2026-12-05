package com.wadhakkir.feature.reminder.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.feature.reminder.domain.NotificationContentSelector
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
                    ACTION_REMINDER -> deliverReminder(repository, notifier, scheduler)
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
        repository: ReminderRepository,
        notifier: ReminderNotifier,
        scheduler: ReminderAlarmScheduler,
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

            // Blend opted-in content with the separate 100-sentence catalog. Sentence rotation is
            // touched only on a sentence tick; prayer and adhkar use independent alarms/channels.
            val contentSettings = repository.contentNotificationSettings()
            val tick = repository.nextTickIndex()
            var shownContent = false
            val provider = ReminderDependencies.contentProvider
            if (contentSettings.includeContent && tick % contentSettings.everyN == 0) {
                val enabledTypes = contentSettings.enabledTypes()
                val contentCandidates = runCatching { provider?.candidates().orEmpty() }
                    .getOrDefault(emptyList())
                    .filter { it.type in enabledTypes }
                val ayahCandidates = runCatching {
                    ReminderDependencies.quranProvider?.candidates().orEmpty()
                }.getOrDefault(emptyList())
                val candidates = ayahCandidates + contentCandidates
                if (candidates.isNotEmpty()) {
                    val history = repository.contentReminderHistory()
                    val pick = NotificationContentSelector.next(
                        pool = candidates,
                        recentRefs = history.recentRefs,
                        lastType = history.lastType,
                        lastTopicId = history.lastTopicId,
                    )
                    val route = pick?.route
                    if (pick != null && !route.isNullOrBlank()) {
                        shownContent = notifier.showContentReminder(
                            title = pick.title,
                            body = pick.body,
                            route = route,
                            actionLabel = contentActionLabel(pick.type),
                            channel = channel,
                        )
                        if (shownContent) {
                            repository.recordContentShown(pick.ref, pick.type, pick.topicId)
                        }
                    }
                }
            }

            if (!shownContent) {
                val state = repository.rotationState.first()
                val sentence = repository.nextSentence(settings, state)
                notifier.showReminder(sentence, channel = channel)
            }
            // Record the alarm tick even when Android currently blocks display. This preserves the
            // selected interval/daily cadence and prevents a tight retry loop while denied.
            repository.recordShown(now)
        } finally {
            scheduler.scheduleNext()
        }
    }

    companion object {
        const val ACTION_REMINDER = "com.wadhakkir.action.REMINDER_ALARM"
        const val ACTION_PAUSE = "com.wadhakkir.action.REMINDER_PAUSE"

        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private fun contentActionLabel(type: String): String = when (type) {
            "AYAH" -> "فتح المصحف"
            "INTENTION" -> "عرض النية"
            "CHARACTER" -> "عرض المحتوى"
            else -> "مشاهدة المنشور"
        }
    }
}
