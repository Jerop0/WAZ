package com.wadhakkir.feature.reminder.data

import com.wadhakkir.feature.reminder.domain.ImmediateResend
import com.wadhakkir.feature.reminder.domain.ReminderMode
import kotlinx.coroutines.flow.first

/**
 * Shows explicit resend events right after the sync that brought them, one notification per event.
 *
 * It honours the same user controls as the rotation alarm (reminders off, paused, Android permission
 * or channel blocked). An event that could not be shown stays undelivered and the rotation delivers it
 * at the next slot ("delivered next"). It never touches the rotation cadence or the daily counters.
 */
class ResendDelivery(
    private val stream: GeneralStream,
    private val presenter: ReminderPresenter,
    private val reminders: ReminderRepository,
) {
    /** @return the number of resend events actually shown. */
    suspend fun deliverDue(nowMs: Long): Int {
        val settings = reminders.settings.first()
        if (!settings.enabled) return 0
        if (settings.pausedUntilEpochMs != null && settings.pausedUntilEpochMs > nowMs) return 0
        val channel = when (settings.mode) {
            ReminderMode.FIXED_TIMES -> ReminderNotifier.CHANNEL_SCHEDULED
            ReminderMode.INTERVAL -> ReminderNotifier.CHANNEL_REPEATING
        }
        var shown = 0
        for (c in stream.dueResends(nowMs)) {
            val eventId = c.repostEventId ?: continue
            val ok = presenter.present(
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
                    notificationId = ImmediateResend.notificationIdOf(eventId),
                ),
            )
            // Only what the user was actually shown is recorded; that record is the processed-event mark.
            if (ok) {
                stream.recordDelivered(c, nowMs)
                shown++
            }
        }
        return shown
    }
}
