package com.wadhakkir.feature.reminder.data

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wadhakkir.R
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.feature.notice.data.Notices
import com.wadhakkir.feature.notice.domain.NoticeSlot
import com.wadhakkir.feature.notice.domain.PageButton
import com.wadhakkir.feature.notice.domain.PagePost
import com.wadhakkir.feature.reminder.domain.DailyPost
import com.wadhakkir.feature.reminder.domain.DailyPostDue
import com.wadhakkir.feature.reminder.domain.RotationCandidate
import kotlinx.coroutines.flow.first

/** Shows the notifications of sunrise and of the night, in the same shape, tone and importance as the prayer notifications. */
class ReminderNotifier(context: Context) {
    private val appContext = context.applicationContext

    /** Safe to call from receivers and from [com.wadhakkir.WaDhakkirApp]. */
    fun ensureChannels() = AlertChannels.ensure(appContext)

    /** The sentences of this time; the editor's [candidate] stands first in the window, with its own title and its video. */
    suspend fun show(what: DailyPostDue, candidate: RotationCandidate?): Boolean {
        val post = what.post
        val settings = AppPrefs(appContext).settings.first()
        val morning = post == DailyPost.MORNING
        val channel = AlertChannels.daily(appContext, if (morning) "morning" else "evening", if (morning) "إشعار الشروق" else "إشعار الليل", if (morning) settings.morningSound else settings.eveningSound)
        if (!NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(appContext) || !NotificationAccess.isChannelEnabled(appContext, channel)) return false
        val adhkar = PageButton(post.adhkarLabel, post.adhkarRoute)
        val message = Notices.compose(
            appContext, NoticeSlot(post.moment, qiyam = post == DailyPost.EVENING && what.bySun), what.titleAr,
            buttons = listOfNotNull(adhkar, candidate?.takeIf { it.hasVideo }?.let { PageButton("مشاهدة الفيديو", it.route) }),
            post = candidate?.let { PagePost(it.postId, it.title, it.fullBody, it.sources) }, route = candidate?.route,
        ) ?: return false
        // One id per slot: today's morning post takes the place of yesterday's.
        val id = NOTIFICATION_ID + post.ordinal
        val open = NotificationCompat.Action(R.drawable.ic_notification, adhkar.label, Notices.openApp(appContext, id, adhkar.route))
        val notification = Notices.builder(appContext, channel, id, message, actions = listOf(open))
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
    }
}
