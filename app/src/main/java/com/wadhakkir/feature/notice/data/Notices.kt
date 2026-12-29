package com.wadhakkir.feature.notice.data

import com.wadhakkir.core.notifications.AlertHeight
import android.text.style.ForegroundColorSpan
import android.text.style.LineHeightSpan
import com.wadhakkir.feature.notice.domain.NoticeForm
import com.wadhakkir.feature.share.ui.TextSharing
import com.wadhakkir.feature.share.domain.ShareText
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.wadhakkir.MainActivity
import com.wadhakkir.R
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.core.notifications.AlertRoom
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentStatus
import com.wadhakkir.feature.notice.domain.EatingDay
import com.wadhakkir.feature.notice.domain.LineMarks
import com.wadhakkir.feature.notice.domain.NoticeBuilder
import com.wadhakkir.feature.notice.domain.NoticeHistory
import com.wadhakkir.feature.notice.domain.NoticePage
import com.wadhakkir.feature.notice.domain.NoticeSection
import com.wadhakkir.feature.notice.domain.NoticeSlot
import com.wadhakkir.feature.notice.domain.PageButton
import com.wadhakkir.feature.notice.domain.PagePost
import com.wadhakkir.feature.notice.domain.Part
import com.wadhakkir.feature.notice.domain.Sentence
import com.wadhakkir.feature.notice.ui.NoticeActivity
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.worship.data.WorshipLibraryStore
import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.feature.worship.domain.WorshipLibrary
import com.wadhakkir.feature.fasting.domain.eating
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/**
 * What a notification shows, and the [key] of the page its tap opens. [forms] are the same notification from the wanted size to
 * smaller ones: the first that is visible whole is sent. [share] is the whole text of its page for «مشاركة»; null for an alert that
 * has no page, only the time.
 */
data class NoticeMessage(val key: String, val title: String, val forms: List<List<Sentence>>, val share: String? = null, val line: String? = null) {
    /** The one line of the closed notification: the first sentence, or a [line] of its own. */
    val body: String get() = line ?: forms.first().first().text

    fun toJson(): String = JSONObject().put("key", key).put("title", title).put("share", share).put("line", line)
        .put("forms", JSONArray(forms.map { f -> JSONArray(f.map { JSONObject().put("part", it.part.name).put("text", it.text).put("mark", it.mark) }) })).toString()

    companion object {
        /** An alert without a page. */
        fun plain(title: String, text: String) = NoticeMessage("none", title, listOf(listOf(Sentence(Part.TEXT, text))))

        fun parse(raw: String): NoticeMessage = JSONObject(raw).let { o ->
            fun rows(a: JSONArray) = List(a.length()) { a.getJSONObject(it).let { s -> Sentence(Part.valueOf(s.getString("part")), s.getString("text"), s.getString("mark")) } }
            NoticeMessage(o.getString("key"), o.getString("title"), o.getJSONArray("forms").let { a -> List(a.length()) { rows(a.getJSONArray(it)) } }, o.optString("share").ifEmpty { null }, o.optString("line").ifEmpty { null })
        }
    }
}

/** Builds every notification of the app in one shape: whole sentences, one below the other, and «عرض المنشور». */
object Notices {
    private const val TAG = "WaNotice"
    const val READ_LABEL = "عرض المنشور"
    /** Android shows no more buttons than this. */
    const val MAX_BUTTONS = 3
    /** A post longer than a small book chapter is shared from the window: it must not travel inside the notification. */
    private const val MAX_SHARED_LETTERS = 50_000
    private val lock = Mutex()

    /** Whether people eat today; see [EatingDay]. */
    suspend fun eatingToday(context: Context, day: Long): EatingDay {
        val fasting = container(context)?.fastingRepository ?: return EatingDay.ORDINARY
        return fasting.dayOf(LocalDate.ofEpochDay(day)).eating(fasting.answers())
    }

    /**
     * Chooses the sentences, saves the page and remembers what was used. [post] was chosen in the dashboard for this time: it stands first
     * in the window. Null only when the library itself cannot be read; callers then send the plain time of the prayer, because
     * the alert must never be lost.
     */
    suspend fun compose(
        context: Context, slot: NoticeSlot, title: String, buttons: List<PageButton> = emptyList(), post: PagePost? = null, route: String? = null,
    ): NoticeMessage? = send(context, slot, title, buttons, route) { library, day, history ->
        val prefs = context.getSharedPreferences("notices", Context.MODE_PRIVATE)
        val session = "$day:${slot.prayer}:"
        val prefer = prefs.getString("prayer_name", null)?.takeIf { slot.moment == Moment.AT && it.startsWith(session) }?.removePrefix(session)
        NoticeBuilder.compose(library, slot, day, history, DeathHadiths.of(context), eatingToday(context, day), prefer, { AlertHeight.linesOf(context, it) }, post)
            ?.also { if (slot.moment == Moment.BEFORE) prefs.edit().putString("prayer_name", it.nameId?.let { id -> session + id }).apply() }
    }

    /** A reminder with its own words, see [NoticeBuilder.remind]. */
    suspend fun remind(
        context: Context, slot: NoticeSlot, title: String, intention: String, quote: NoticeSection?, label: String, text: String, buttons: List<PageButton>, route: String,
    ): NoticeMessage? = send(context, slot, title, buttons, route) { library, day, history ->
        NoticeBuilder.remind(library, slot, day, history, intention, quote, label, text) { AlertHeight.linesOf(context, it) }
    }

    private suspend fun send(
        context: Context, slot: NoticeSlot, title: String, buttons: List<PageButton>, route: String?,
        choose: suspend (WorshipLibrary, Long, NoticeHistory) -> NoticeBuilder.Result?,
    ): NoticeMessage? = lock.withLock {
        try {
            val library = WorshipLibraryStore.current(context)
            val form = container(context)?.appPrefs?.settings?.first()?.noticeForm ?: NoticeForm.FULL
            val result = choose(library, WaDates.todayEpochDay(), NoticeStore.history(context)) ?: return@withLock null
            val ticked = result.notice.window.mapNotNull { it.itemId }.flatMap { library.items[it]?.line?.posts.orEmpty() }.distinct()
            val key = slot.key.replace(':', '-') + "-" + System.currentTimeMillis()
            val page = NoticePage.of(library, result.notice, title, timeNow(context), buttons, route, linked = serverPosts(context, ticked))
            NoticeStore.save(context, key, page)
            NoticeStore.saveHistory(context, result.history)
            NoticeMessage(key, title, result.notice.forms(form), ShareText.notice(page))
        } catch (e: java.io.IOException) {
            Log.e(TAG, "the sentences could not be prepared", e)
            null
        } catch (e: org.json.JSONException) {
            Log.e(TAG, "the lines could not be read", e)
            null
        }
    }

    /**
     * What this phone shows whole. Android would cut the end, which is the ayah, so each form is measured with the phone's own font: with
     * the buttons, then without them, because a tap opens the window that has them; then the next smaller form. [must]: the
     * notification has a button that may not be missing, such as the one that stops the Adhan.
     */
    fun visible(context: Context, message: NoticeMessage, must: Boolean = false): Pair<List<Sentence>, Boolean> {
        val px = AlertHeight.textPx(context)
        for (form in message.forms) for (buttons in if (must) listOf(true) else listOf(true, false)) {
            if (AlertHeight.fits(context, expanded(form, px), buttons)) return form to buttons
        }
        return message.forms.last() to must
    }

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
     * Title, sentences and the button that opens the reading window; the tap opens it too. The window is an activity started by the
     * user's own tap and nothing else: the app never opens it by itself. [keep] leaves the notification in place after reading, for one that
     * still waits for an answer. After «عرض المنشور» come [must], which are never left out, and [actions], then «مشاركة» when there is
     * still room for it.
     */
    fun builder(
        context: Context, channel: String, id: Int, message: NoticeMessage, keep: Boolean = false,
        actions: List<NotificationCompat.Action> = emptyList(), must: List<NotificationCompat.Action> = emptyList(),
    ): NotificationCompat.Builder {
        val read = read(context, id, message.key, keep)
        // The action colour of the app; Android chooses the background, and keeps the contrast itself.
        val accent = ContextCompat.getColor(context, R.color.notification_accent)
        val (sentences, buttons) = visible(context, message, must.isNotEmpty())
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(accent)
            .setContentTitle(message.title)
            .setContentText(message.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expanded(sentences, AlertHeight.textPx(context), accent)))
            .setAutoCancel(!keep)
            .setContentIntent(read)
            .apply {
                if (buttons) {
                    addAction(R.drawable.ic_notification, READ_LABEL, read)
                    (must + actions + listOfNotNull(share(context, id, message))).take(MAX_BUTTONS - 1).forEach { addAction(it) }
                }
            }
    }

    /** Opens the phone's own share list, not the app. */
    private fun share(context: Context, id: Int, message: NoticeMessage): NotificationCompat.Action? {
        val text = message.share?.takeIf { it.length <= MAX_SHARED_LETTERS } ?: return null
        val list = PendingIntent.getActivity(
            context, id, TextSharing.chooser(text), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action(R.drawable.ic_notification, TextSharing.SHARE, list)
    }

    /**
     * Each sentence on a new line, without a title and without an empty line; its important words in the action colour. There is no bold:
     * the app has one weight. [textPx] is the phone's text size: the lines are set closer than the Arabic font alone would put them.
     */
    fun expanded(sentences: List<Sentence>, textPx: Float, accent: Int? = null): CharSequence {
        val text = SpannableStringBuilder()
        sentences.forEachIndexed { i, s ->
            val start = text.length
            // The line break belongs to the line it ends.
            text.append(s.text).append(if (i < sentences.lastIndex) "\n" else "")
            if (accent != null) LineMarks.place(s.text, s.mark)?.let { text.setSpan(ForegroundColorSpan(accent), start + it.first, start + it.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                text.setSpan(LineHeightSpan.Standard((textPx * AlertRoom.LINE / AlertHeight.SPACING).toInt().coerceAtLeast(1)), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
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
