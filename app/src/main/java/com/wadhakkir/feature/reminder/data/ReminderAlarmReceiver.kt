package com.wadhakkir.feature.reminder.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wadhakkir.core.notifications.NotificationGate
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
                // Master switch off (الإشعارات العامة): post nothing, leave no alarm pending.
                if (!NotificationGate.masterEnabled) {
                    scheduler.cancel()
                    return@runBlocking
                }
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
                // catalog: roughly one in `everyN` reminders is a content item when content is
                // globally enabled, its section is enabled, and the item itself is eligible; the
                // rest stay sentences. The sentence rotation and its preferences are only touched
                // on a sentence tick, so the catalog behaviour is unchanged. Prayer/adhkar alarms
                // are separate schedulers and never affected.
                val cns = repository.contentNotificationSettings()
                val tick = repository.nextTickIndex()
                var shownContent = false
                val provider = ReminderDependencies.contentProvider
                if (cns.includeContent && tick % cns.everyN == 0) {
                    val enabledTypes = cns.enabledTypes()
                    val contentCandidates = runCatching { provider?.candidates().orEmpty() }.getOrDefault(emptyList())
                        .filter { it.type in enabledTypes }
                    // Preferred ayat ("أولوية التذكير") are an explicit user choice, so they bypass
                    // the Post/Intention/Character toggles and are prepended to bias selection
                    // toward them (the selector preserves order and still avoids recent repeats).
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
                            notifier.showContentReminder(
                                title = pick.title,
                                body = pick.body,
                                route = route,
                                actionLabel = contentActionLabel(pick.type),
                                channel = channel,
                            )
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

        /** Notification action label per content source type. */
        private fun contentActionLabel(type: String): String = when (type) {
            "AYAH" -> "فتح المصحف"
            "INTENTION" -> "عرض النية"
            "CHARACTER" -> "عرض المحتوى"
            else -> "مشاهدة المنشور"
        }
    }
}
