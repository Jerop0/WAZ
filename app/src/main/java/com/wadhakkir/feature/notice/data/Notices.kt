package com.wadhakkir.feature.notice.data

import com.wadhakkir.feature.notice.domain.NoticeForm
import com.wadhakkir.feature.share.ui.TextSharing
import com.wadhakkir.feature.share.domain.ShareText
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.Log
import androidx.core.app.NotificationCompat
import com.wadhakkir.MainActivity
import com.wadhakkir.R
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.core.notifications.AlertRoom
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentStatus
import com.wadhakkir.feature.notice.domain.Notice
import com.wadhakkir.feature.notice.domain.NoticeComposer
import com.wadhakkir.feature.notice.domain.NoticePage
import com.wadhakkir.feature.notice.domain.NoticeSlot
import com.wadhakkir.feature.notice.domain.PageButton
import com.wadhakkir.feature.notice.domain.PagePost
import com.wadhakkir.feature.notice.ui.NoticeActivity
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.worship.data.WorshipLibraryStore
import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.feature.worship.domain.SectionKind
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What a notification shows, and the [key] of the page its tap opens. [share] is the whole text of that page for
 * «مشاركة»; null for an alert that has no page, only the time.
 */
data class NoticeMessage(
    val key: String, val title: String, val body: String, val sections: List<Pair<String, String>>, val share: String? = null,
    /** The form «مختصر»: each section is one row, its name beside its text. */
    val rows: Boolean = false,
)

/** Builds every notification of the app in one shape: three to five sections, and «عرض المنشور». */
object Notices {
    private const val TAG = "WaNotice"
    const val READ_LABEL = "عرض المنشور"
    /** Android shows no more buttons than this. */
    const val MAX_BUTTONS = 3
    /** A post longer than a small book chapter is shared from the window: it must not travel inside the notification. */
    private const val MAX_SHARED_LETTERS = 50_000
    private val lock = Mutex()

    /** The text a post brings into the notification in place of a library line, with the post behind it. */
    data class Own(val label: String, val text: String, val post: PagePost? = null)

    /**
     * Chooses the lines, saves the page and remembers what was used. Null only when the library itself cannot be
     * read; callers then send the plain time of the prayer, because the alert must never be lost.
     */
    suspend fun compose(
        context: Context,
        slot: NoticeSlot,
        title: String,
        buttons: List<PageButton> = emptyList(),
        own: Map<SectionKind, Own> = emptyMap(),
        route: String? = null,
    ): NoticeMessage? = lock.withLock {
        try {
            val library = WorshipLibraryStore.current(context)
            val day = WaDates.todayEpochDay()
            val prefs = context.getSharedPreferences("notices", Context.MODE_PRIVATE)
            val form = container(context)?.appPrefs?.settings?.first()?.noticeForm ?: NoticeForm.FULL
            val session = "$day:${slot.prayer}:"
            val prefer = prefs.getString("prayer_name", null)
                ?.takeIf { slot.moment == Moment.AT && it.startsWith(session) }?.removePrefix(session)
            val result = NoticeComposer.compose(
                library, slot, day, NoticeStore.history(context), room(context), prefer,
                own.mapValues { NoticeComposer.Fixed(it.value.label, it.value.text) }, form,
            ) ?: return@withLock null
            if (slot.moment == Moment.BEFORE) {
                prefs.edit().putString("prayer_name", result.nameId?.let { session + it }).apply()
            }
            val ticked = result.notice.sections.mapNotNull { it.itemId }.flatMap { library.items[it]?.line?.posts.orEmpty() }.distinct()
            val key = slot.key.replace(':', '-') + "-" + System.currentTimeMillis()
            val page = NoticePage.of(
                library, result.notice, title, timeNow(context), buttons, route,
                fixedPosts = own.mapNotNull { (kind, value) -> value.post?.let { kind to it } }.toMap(),
                linked = serverPosts(context, ticked),
            )
            NoticeStore.save(context, key, page)
            NoticeStore.saveHistory(context, result.history)
            message(key, title, result.notice, form).copy(share = ShareText.notice(page))
        } catch (e: java.io.IOException) {
            Log.e(TAG, "the sections could not be prepared", e)
            null
        } catch (e: org.json.JSONException) {
            Log.e(TAG, "the lines could not be read", e)
            null
        }
    }

    private fun message(key: String, title: String, notice: Notice, form: NoticeForm): NoticeMessage =
        if (form == NoticeForm.SHORT && notice.short.isNotEmpty()) {
            NoticeMessage(key, title, notice.short.first().text, notice.short.map { it.label to it.text }, rows = true)
        } else {
            NoticeMessage(key, title, notice.body, notice.shown.map { it.label to it.text })
        }

    private fun room(context: Context): AlertRoom = AlertRoom.of(Build.VERSION.SDK_INT, context.resources.configuration.fontScale)

    private suspend fun timeNow(context: Context): String {
        val use24h = container(context)?.appPrefs?.settings?.first()?.use24hTime ?: false
        return LocalTime.now().let { TaskSchedule.formatTime(it.hour * 60 + it.minute, use24h) }
    }

    private fun container(context: Context) = (context.applicationContext as? WaDhakkirApp)?.container

    /** Only posts that are on this phone and still published. */
    private suspend fun serverPosts(context: Context, ids: List<String>): Map<String, PagePost> =
        container(context)?.contentLibraryRepository?.itemsByRemoteIds(ids).orEmpty()
            .filter { it.status == ContentStatus.PUBLISHED && !it.bodyAr.isNullOrBlank() }
            .mapNotNull { row -> row.remoteId?.let { it to pagePost(row) } }.toMap()

    fun pagePost(row: ContentItemEntity): PagePost = PagePost(
        id = row.stablePostId, title = row.titleAr, text = row.bodyAr.orEmpty(),
        sources = listOfNotNull(row.authorAr, row.sourceAr, row.referenceAr, row.gradeAr).filter { it.isNotBlank() }.distinct(),
    )

    /**
     * Title, sections and the button that opens the reading window; the tap opens it too. The window is an
     * activity started by the user's own tap and nothing else: the app never opens it by itself. [keep] leaves the
     * notification in place after reading, for one that still waits for an answer. After «عرض المنشور» come the
     * notification's own [actions], then «مشاركة» when there is still room for it.
     */
    fun builder(
        context: Context, channel: String, id: Int, message: NoticeMessage, keep: Boolean = false,
        actions: List<NotificationCompat.Action> = emptyList(),
    ): NotificationCompat.Builder {
        val read = read(context, id, message.key, keep)
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(message.title)
            .setContentText(message.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expanded(message, room(context).textScale)))
            .setAutoCancel(!keep)
            .setContentIntent(read)
            .addAction(R.drawable.ic_notification, READ_LABEL, read)
            .apply { (actions + listOfNotNull(share(context, id, message))).take(MAX_BUTTONS - 1).forEach { addAction(it) } }
    }

    /** Opens the phone's own share list, not the app. */
    private fun share(context: Context, id: Int, message: NoticeMessage): NotificationCompat.Action? {
        val text = message.share?.takeIf { it.length <= MAX_SHARED_LETTERS } ?: return null
        val list = PendingIntent.getActivity(
            context, id, TextSharing.chooser(text), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action(R.drawable.ic_notification, TextSharing.SHARE, list)
    }

    /** Each section starts with its short name in bold: on its own line, or beside the text in the short form. */
    fun expanded(message: NoticeMessage, textScale: Float): CharSequence {
        val text = SpannableStringBuilder()
        if (message.rows) {
            message.sections.forEachIndexed { i, (label, body) ->
                if (i > 0) text.append('\n')
                val start = text.length
                text.append("$label:")
                text.setSpan(StyleSpan(Typeface.BOLD), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                text.append(" $body")
            }
            if (textScale != 1f) text.setSpan(RelativeSizeSpan(textScale), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            return text
        }
        message.sections.forEachIndexed { i, (label, body) ->
            if (i > 0) text.append('\n')
            val start = text.length
            text.append(label)
            text.setSpan(StyleSpan(Typeface.BOLD), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(RelativeSizeSpan(AlertRoom.HEADING * textScale), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.append('\n')
            val from = text.length
            text.append(body)
            if (textScale != 1f) text.setSpan(RelativeSizeSpan(textScale), from, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return text
    }

    private fun read(context: Context, id: Int, key: String, keep: Boolean): PendingIntent = PendingIntent.getActivity(
        context, id, NoticeActivity.intent(context, key, if (keep) 0 else id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** A button of a notification that opens the app itself at [route]. */
    fun openApp(context: Context, id: Int, route: String): PendingIntent = PendingIntent.getActivity(
        context, id, appIntent(context, route), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun appIntent(context: Context, route: String): Intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        data = Uri.fromParts("wazaker", route, null) // a different address keeps each button's own route
        putExtra(MainActivity.EXTRA_OPEN_ROUTE, route)
    }
}
