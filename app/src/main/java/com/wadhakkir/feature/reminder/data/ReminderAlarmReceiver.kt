package com.wadhakkir.feature.reminder.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wadhakkir.feature.reminder.domain.NotificationContentSelector
import com.wadhakkir.feature.reminder.domain.ReminderMode
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first

/**
 * Receives the AlarmManager alarm and triggers the reminder notification.
 *
 * This receiver is intentionally lightweight: it reconciles day counters, picks the
 * next sentence, shows the notification, records the show, and reschedules the next
 * alarm. All heavy work is delegated to the repository and notifier supplied by
 * [ReminderDependencies].
 */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext

        // Fall back to a local instance if the integration layer has not yet initialised
        // the dependency holder (e.g. a direct alarm broadcast before the app process starts).
        val prefs = ReminderPreferencesRepository(app)
        val fallbackRepo = ReminderRepository(prefs, InMemoryReminderSentenceDao())
        val repository = ReminderDependencies.repository ?: fallbackRepo
        val notifier = ReminderDependencies.notifier ?: ReminderNotifier(app)
        val scheduler = ReminderDependencies.scheduler ?: ReminderAlarmScheduler(app, repository)

        notifier.ensureChannels()

        when (action) {
            ACTION_REMINDER -> runBlocking {
                val now = System.currentTimeMillis()
                repository.reconcileDayCounters(now)
                val settings = repository.settings.first()
                if (!settings.enabled) {
                    scheduler.cancel()
                    return@runBlocking
                }
                if (settings.pausedUntilEpochMs != null && settings.pausedUntilEpochMs > now) {
                    scheduler.scheduleNext()
                    return@runBlocking
                }
                val channel = when (settings.mode) {
                    ReminderMode.FIXED_TIMES -> ReminderNotifier.CHANNEL_SCHEDULED
                    ReminderMode.INTERVAL -> ReminderNotifier.CHANNEL_REPEATING
                }

                // Blend opted-in content (Posts/Intention/Good Character) with the 100-sentence
                // catalog: roughly one in CONTENT_EVERY_N reminders is a content item when any is
                // available and enabled; the rest stay sentences. The sentence rotation and its
                // preferences are only touched on a sentence tick, so the catalog behaviour is
                // unchanged. Prayer/adhkar alarms are separate schedulers and never affected.
                val tick = repository.nextTickIndex()
                var shownContent = false
                val provider = ReminderDependencies.contentProvider
                if (provider != null && tick % CONTENT_EVERY_N == 0 && repository.includeContentInReminders()) {
                    val candidates = runCatching { provider.candidates() }.getOrDefault(emptyList())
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
                            notifier.showContentReminder(pick.title, pick.body, route, channel = channel)
                            repository.recordContentShown(pick.ref, pick.type, pick.topicId)
                            shownContent = true
                        }
                    }
                }

                if (!shownContent) {
                    val state = repository.rotationState.first()
                    val sentence = repository.nextSentence(settings, state)
                    notifier.showReminder(sentence, channel = channel)
                }
                repository.recordShown(now)
                scheduler.scheduleNext()
            }
            ACTION_PAUSE -> runBlocking {
                // Pause for one hour, then reschedule.
                repository.pauseUntil(System.currentTimeMillis() + 60 * 60 * 1000L)
                notifier.cancelReminder()
                scheduler.scheduleNext()
            }
        }
    }

    companion object {
        const val ACTION_REMINDER = "com.wadhakkir.action.REMINDER_ALARM"
        const val ACTION_PAUSE = "com.wadhakkir.action.REMINDER_PAUSE"

        /** Show a content item on roughly 1 in N reminders; the rest stay sentences so the 100
         *  sentences never become the only source and never get crowded out. Owner-tunable. */
        private const val CONTENT_EVERY_N = 3
    }
}
