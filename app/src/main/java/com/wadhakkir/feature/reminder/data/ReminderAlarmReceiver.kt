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
import com.wadhakkir.feature.reminder.domain.DailyPost
import com.wadhakkir.feature.reminder.domain.DailyPostDue
import com.wadhakkir.feature.reminder.domain.DailyPosts
import com.wadhakkir.feature.worship.data.WorshipCatalog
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
                val named = DailyPost.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_KIND) }
                // An alarm that an older version set for an hourly intention belongs to nothing: nothing is shown.
                val post = named ?: DailyPosts.of(due, ZoneId.systemDefault())
                val what = post?.let { DailyPostDue(it, due, intent.getBooleanExtra(EXTRA_BY_SUN, false)) }
                if (NotificationGate.masterEnabled && what != null && post in scheduler.chosen()) deliver(app, notifier, scheduler, what, now)
            } catch (e: Exception) {
                // A database or delivery failure must not crash the process or strand the next alarm.
                Log.e(TAG, "the daily post could not be shown", e)
            } finally {
                runCatching { scheduler.scheduleNext() }.onFailure { Log.e(TAG, "scheduling the next post failed", it) }
                pendingResult.finish()
            }
        }
    }

    private suspend fun deliver(app: Context, notifier: ReminderNotifier, scheduler: ReminderAlarmScheduler, what: DailyPostDue, now: Long) {
        val due = what.atMs
        val day = Instant.ofEpochMilli(due).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val slot = "${what.post.name}:$day"
        val log = ReminderDeliveryLog.get(app)
        val outcome = when {
            // Android may hold an alarm back for hours: a morning post at noon is skipped, not shown late.
            DeliveryPolicy.isTooLate(due, now, DeliveryPolicy.MAX_LATE_GENERAL_MS) -> DeliveryOutcome.SKIPPED_LATE
            DeliveryPolicy.isDuplicate(log.entries(), ReminderFamily.GENERAL, slot, now) -> DeliveryOutcome.SKIPPED_DUPLICATE
            show(app, notifier, what, day, now) -> DeliveryOutcome.POSTED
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

    /**
     * The post the editor linked to this time, else the next one in the rotation, stands first in the window «عرض المنشور». It
     * takes the place of no sentence.
     */
    private suspend fun show(app: Context, notifier: ReminderNotifier, what: DailyPostDue, day: Long, now: Long): Boolean {
        val stream = ReminderDependencies.generalStream
        val linked = WorshipCatalog.state.value?.postPool(what.post.pool).orEmpty()
        val candidate = stream?.linked(now, linked, day) ?: stream?.next(now)?.candidate
        val shown = notifier.show(what, candidate)
        // History is written only for what the user was actually shown.
        if (shown && stream != null && candidate != null) stream.recordDelivered(candidate, now)
        return shown
    }

    companion object {
        const val ACTION_REMINDER = "com.wadhakkir.action.REMINDER_ALARM"
        const val EXTRA_DUE = "scheduled_ms"
        const val EXTRA_KIND = "kind"
        const val EXTRA_BY_SUN = "by_sun"
        private const val TAG = "WaDailyPost"
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
