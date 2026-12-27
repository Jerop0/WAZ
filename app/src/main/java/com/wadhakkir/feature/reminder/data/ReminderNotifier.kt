package com.wadhakkir.feature.reminder.data

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wadhakkir.R
import com.wadhakkir.core.notifications.AlertChannel
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.core.notifications.AlertText
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.feature.notice.data.Notices
import com.wadhakkir.feature.notice.domain.NoticeSlot
import com.wadhakkir.feature.notice.domain.PageButton
import com.wadhakkir.feature.notice.domain.PagePost
import com.wadhakkir.feature.reminder.domain.DailyPost
import com.wadhakkir.feature.reminder.domain.RotationCandidate
import com.wadhakkir.feature.worship.domain.SectionKind

/** Shows the morning and evening posts, in the same shape, tone and importance as the prayer notifications. */
class ReminderNotifier(context: Context) {
    private val appContext = context.applicationContext

    /** Safe to call from receivers and from [com.wadhakkir.WaDhakkirApp]. */
    fun ensureChannels() = AlertChannels.ensure(appContext)

    /** [post] with the editor's [candidate] inside it, or with lines of its own hour when there is none. */
    suspend fun show(post: DailyPost, candidate: RotationCandidate?): Boolean {
        if (!NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(appContext) ||
            !NotificationAccess.isChannelEnabled(appContext, AlertChannel.DAILY.id)
        ) return false
        val adhkar = PageButton(post.adhkarLabel, post.adhkarRoute)
        val own = candidate?.let {
            // Two lines of the notification; the reading window has the whole post.
            mapOf(SectionKind.BENEFIT to Notices.Own("المنشور", AlertText.summary(it.fullBody, OPENING), PagePost(it.postId, it.title, it.fullBody, it.sources)))
        }.orEmpty()
        val message = Notices.compose(
            appContext, NoticeSlot(post.moment), candidate?.title ?: post.titleAr,
            buttons = listOfNotNull(adhkar, candidate?.takeIf { it.hasVideo }?.let { PageButton("مشاهدة الفيديو", it.route) }),
            own = own, route = candidate?.route,
        ) ?: return false
        // One id per slot: today's morning post takes the place of yesterday's.
        val id = NOTIFICATION_ID + post.ordinal
        val open = NotificationCompat.Action(R.drawable.ic_notification, adhkar.label, Notices.openApp(appContext, id, adhkar.route))
        val notification = Notices.builder(appContext, AlertChannel.DAILY.id, id, message, actions = listOf(open))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        return try {
            NotificationManagerCompat.from(appContext).notify(id, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /** Removes the reminder that versions before the daily posts may have left in the tray. */
    fun cancelReminder() = NotificationManagerCompat.from(appContext).cancel(OLD_NOTIFICATION_ID)

    private companion object {
        const val OLD_NOTIFICATION_ID = 1001
        const val NOTIFICATION_ID = 1010
        const val OPENING = 90
    }
}
