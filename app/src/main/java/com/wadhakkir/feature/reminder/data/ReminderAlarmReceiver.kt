package com.wadhakkir.feature.reminder.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.wadhakkir.core.notifications.DeliveryLogEntry
import com.wadhakkir.core.notifications.DeliveryOutcome
import com.wadhakkir.core.notifications.DeliveryPolicy
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.notifications.ReminderDeliveryLog
import com.wadhakkir.core.notifications.ReminderFamily
import com.wadhakkir.feature.content.data.LibraryPosts
import com.wadhakkir.feature.reminder.domain.DailyPost
import com.wadhakkir.feature.reminder.domain.DailyPosts
import com.wadhakkir.feature.reminder.domain.RotationCandidate
import com.wadhakkir.feature.worship.data.WorshipCatalog
import com.wadhakkir.feature.worship.data.WorshipLibraryStore
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Receives the alarm of the morning or evening post, shows the post, and sets the next alarm. */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_REMINDER) return
        val app = context.applicationContext
        // Application.onCreate normally sets these; the fallbacks keep a cold alarm working.
        val notifier = ReminderDependencies.notifier ?: ReminderNotifier(app)
        val scheduler = ReminderDependencies.scheduler ?: ReminderAlarmScheduler(app)
        notifier.ensureChannels()
        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val now = System.currentTimeMillis()
                val due = intent.getLongExtra(EXTRA_DUE, now)
                // An alarm that an older version set for an hourly intention belongs to no post: nothing is shown.
                val post = DailyPosts.of(due, ZoneId.systemDefault())
                if (NotificationGate.masterEnabled && post != null) deliver(app, notifier, scheduler, post, due, now)
            } catch (e: Exception) {
                // A database or delivery failure must not crash the process or strand the next alarm.
                Log.e(TAG, "the daily post could not be shown", e)
            } finally {
                runCatching { scheduler.scheduleNext() }.onFailure { Log.e(TAG, "scheduling the next post failed", it) }
                pendingResult.finish()
            }
        }
    }

    private suspend fun deliver(app: Context, notifier: ReminderNotifier, scheduler: ReminderAlarmScheduler, post: DailyPost, due: Long, now: Long) {
        val day = Instant.ofEpochMilli(due).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val slot = "${post.name}:$day"
        val log = ReminderDeliveryLog.get(app)
        val outcome = when {
            // Android may hold an alarm back for hours: a morning post at noon is skipped, not shown late.
            DeliveryPolicy.isTooLate(due, now, DeliveryPolicy.MAX_LATE_GENERAL_MS) -> DeliveryOutcome.SKIPPED_LATE
            DeliveryPolicy.isDuplicate(log.entries(), ReminderFamily.GENERAL, slot, now) -> DeliveryOutcome.SKIPPED_DUPLICATE
            show(app, notifier, post, day, now) -> DeliveryOutcome.POSTED
            else -> DeliveryOutcome.BLOCKED
        }
        log.record(
            DeliveryLogEntry(ReminderFamily.GENERAL, slot, due, now, System.currentTimeMillis(), outcome, scheduler.canScheduleExactAlarms()),
        )
        // Keep deletions and edits flowing to this phone: at most one background check every 10 minutes.
        runCatching {
            (app as? com.wadhakkir.WaDhakkirApp)?.container?.contentSyncPrefs?.let {
                com.wadhakkir.feature.content.sync.ContentSyncScheduler.refreshIfStale(app, it, now)
            }
        }
    }

    /** The post the editor linked to this hour, else the next one in the rotation, else a text from the worship library. */
    private suspend fun show(app: Context, notifier: ReminderNotifier, post: DailyPost, day: Long, now: Long): Boolean {
        val stream = ReminderDependencies.generalStream
        val linked = WorshipCatalog.state.value?.postPool(post.pool).orEmpty()
        val candidate = stream?.linked(now, linked, day) ?: stream?.next(now)?.candidate
        if (stream == null || candidate == null) return showFromLibrary(app, notifier, post, day)
        val shown = notifier.show(notificationOf(app, post, candidate, day))
        // History is written only for what the user was actually shown.
        if (shown) stream.recordDelivered(candidate, now)
        return shown
    }

    private fun notificationOf(app: Context, post: DailyPost, c: RotationCandidate, day: Long): DailyPostNotification {
        val companion = runCatching {
            WorshipLibraryStore.companion(app, day, LibraryPosts.subjectOf(c.topicId))
        }.getOrNull()
        return DailyPostNotification(post, c.title, c.body, DailyPosts.text(c.fullBody, companion), c.route, c.actionLabel)
    }

    private fun showFromLibrary(app: Context, notifier: ReminderNotifier, post: DailyPost, day: Long): Boolean {
        val picked = runCatching { WorshipLibraryStore.pick(app, "daily", null, day, "", "") }.getOrNull() ?: return false
        return notifier.show(DailyPostNotification(post, picked.title, picked.body, picked.expanded, picked.route, "اقرأ"))
    }

    companion object {
        const val ACTION_REMINDER = "com.wadhakkir.action.REMINDER_ALARM"
        const val EXTRA_DUE = "scheduled_ms"
        private const val TAG = "WaDailyPost"
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
