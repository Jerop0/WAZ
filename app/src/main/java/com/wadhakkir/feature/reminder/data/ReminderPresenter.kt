package com.wadhakkir.feature.reminder.data

import android.content.Context
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.notifications.DeliverVia
import com.wadhakkir.core.notifications.OverlayAccess
import com.wadhakkir.core.notifications.PresentationPolicy
import com.wadhakkir.feature.reminder.platform.OverlayCard
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.reminder.platform.OverlayPresenter
import com.wadhakkir.feature.worship.data.WorshipLibraryStore
import com.wadhakkir.feature.worship.domain.PostSubject
import kotlinx.coroutines.flow.first

/** One reminder, independent of how it ends up on screen. */
data class ReminderPayload(
    val title: String,
    val body: String,
    val categoryLabel: String,
    val route: String,
    val actionLabel: String,
    val channel: String,
    val hasVideo: Boolean = false,
    val thumbnailPath: String? = null,
    val fullBody: String = body,
    val videoPath: String? = null,
    val videoPending: Boolean = false,
    val videoMediaId: String? = null,
    val videoDownloading: Boolean = false,
    /** Notification id; an explicit resend uses one derived from its event id. */
    val notificationId: Int = ReminderNotifier.NOTIFICATION_ID_REPEATING,
    /** Set for a post: its text is followed by an intention and a name of Allah with an ayah. */
    val companionFor: PostSubject? = null,
)

/**
 * Single delivery seam: the floating card when the user chose it and the special access is granted,
 * otherwise (or when Android refuses the window) the ordinary notification. A reminder is presented
 * exactly once - never as both - and the same payload feeds both paths so nothing is lost.
 */
class ReminderPresenter(
    context: Context,
    private val appPrefs: AppPrefs,
    private val notifier: ReminderNotifier,
) {
    private val appContext = context.applicationContext

    /** @return true when the user was actually shown the reminder by either path. */
    suspend fun present(payload: ReminderPayload): Boolean {
        if (!com.wadhakkir.core.notifications.NotificationGate.masterEnabled) return false
        val settings = appPrefs.settings.first()
        val text = payload.fullBody.ifBlank { payload.body }
        val companion = payload.companionFor?.let { subject ->
            runCatching { WorshipLibraryStore.companion(appContext, WaDates.todayEpochDay(), subject) }.getOrNull()
        }
        val expanded = listOfNotNull(text, companion).joinToString("\n\n")
        val via = PresentationPolicy.choose(settings.presentationMode, OverlayAccess.canDrawOverlays(appContext))
        if (via == DeliverVia.OVERLAY) {
            val shown = OverlayPresenter.show(
                appContext,
                OverlayCard(
                    title = payload.title,
                    body = payload.body,
                    categoryLabel = payload.categoryLabel,
                    route = payload.route,
                    hasVideo = payload.hasVideo,
                    thumbnailPath = payload.thumbnailPath,
                    fullBody = expanded,
                    videoPath = payload.videoPath,
                    videoPending = payload.videoPending,
                    videoMediaId = payload.videoMediaId,
                    videoDownloading = payload.videoDownloading,
                ),
                settings.overlayDurationSec,
            )
            if (shown) return true
        }
        // Either the user prefers notifications or the overlay is unavailable right now.
        return notifier.showContentReminder(
            title = payload.title,
            body = payload.body,
            route = payload.route,
            actionLabel = payload.actionLabel,
            channel = payload.channel,
            fullBody = expanded,
            notificationId = payload.notificationId,
        )
    }
}
