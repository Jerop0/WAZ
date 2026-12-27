package com.wadhakkir

import kotlinx.coroutines.flow.first
import com.wadhakkir.feature.notice.ui.NoticeFormCards
import com.wadhakkir.feature.notice.domain.NoticeForm
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.Modifier
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import com.wadhakkir.feature.share.ui.TextSharing
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.data.AdhanNotifier
import com.wadhakkir.feature.notice.data.NoticeMessage
import androidx.core.app.NotificationCompat
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import android.content.ClipboardManager
import android.app.Notification
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.core.notifications.AlertChannel
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.feature.notice.data.NoticeStore
import com.wadhakkir.feature.notice.data.Notices
import com.wadhakkir.feature.notice.domain.NoticePage
import com.wadhakkir.feature.notice.domain.NoticeSlot
import com.wadhakkir.feature.notice.domain.PageButton
import com.wadhakkir.feature.notice.domain.PagePost
import com.wadhakkir.feature.notice.domain.PageSection
import com.wadhakkir.feature.notice.ui.NoticeActivity
import com.wadhakkir.feature.notice.ui.NoticeWindow
import com.wadhakkir.feature.worship.domain.Moment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** «عرض المنشور»: the window over the current screen, and the notification that opens it. */
@RunWith(AndroidJUnit4::class)
class NoticeWindowTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val done = mutableListOf<String>()

    private val page = NoticePage(
        title = "حان وقت صلاة المغرب", time = "٥:٠١ م",
        sections = listOf(
            PageSection("النية", "انوِ بصلاتك شكر الله.", 12, PagePost("a", "نية الشكر", "المنشور الأول كاملًا", listOf("صحيح مسلم (1)"))),
            PageSection("الاسم والآية", "الشكور — يقبل القليل\n﴿آية﴾", 30, null),
            PageSection("السنة الراتبة", "سطر الوقت", 0, null),
        ),
        related = listOf(PagePost("r", "منشور مرتبط", "نص المنشور المرتبط", emptyList())),
        buttons = listOf(PageButton("أذكار الصلاة", "adhkar/hisn_25")), route = "worship/item/a",
    )

    private fun show(shown: NoticePage?) = rule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            WaDhakkirTheme(darkTheme = true) { NoticeWindow(shown, onClose = { done += "close" }, onOpenApp = { done += it }) }
        }
    }

    @Test
    fun everySectionItsSourceItsNumberAndTheTwoButtonsAreThere() {
        show(page)
        rule.onNodeWithText("حان وقت صلاة المغرب").assertIsDisplayed()
        for (text in listOf("انوِ بصلاتك شكر الله.", "السنة الراتبة", "المنشور الأول كاملًا", "المصدر: صحيح مسلم (1)", "سطر ١٢")) {
            rule.onNodeWithText(text).performScrollTo().assertIsDisplayed()
        }
        assertTrue(rule.onAllNodesWithText("نص المنشور المرتبط").fetchSemanticsNodes().isEmpty())
        rule.onNodeWithTag("notice_related").performScrollTo().performClick()
        rule.onNodeWithText("نص المنشور المرتبط").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("notice_close").performClick()
        rule.onNodeWithTag("notice_open_app").performClick()
        assertEquals(listOf("close", "worship/item/a"), done)
    }

    @Test
    fun aTapOutsideClosesAndATapInsideDoesNot() {
        show(page.copy(related = emptyList()))
        assertTrue(rule.onAllNodesWithText("منشورات مرتبطة").fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText("حان وقت صلاة المغرب").performTouchInput { down(center); up() }
        assertTrue(done.isEmpty())
        rule.onNodeWithTag("notice_outside").performTouchInput { down(Offset(centerX, 4f)); up() }
        assertEquals(listOf("close"), done)
    }

    @Test
    fun anOldNotificationStillOpensAWindow() {
        show(null)
        rule.onNodeWithText("هذا الإشعار قديم ولم يعد نصه محفوظًا.").assertIsDisplayed()
    }

    @Test
    fun aRealNotificationHasTheButtonAndItsPageHoldsTheSameTexts(): Unit = runBlocking {
        AlertChannels.ensure(context)
        val message = Notices.compose(context, NoticeSlot(Moment.AFTER, "maghrib"), "بعد صلاة المغرب", page.buttons)
        assertNotNull(message)
        val saved = NoticeStore.load(context, message!!.key)!!
        assertTrue(message.sections.size in 3..5)
        assertTrue(saved.sections.map { it.label to it.text }.containsAll(message.sections))
        val n = Notices.builder(context, AlertChannel.PRAYER.id, 77, message).build()
        assertEquals("عرض المنشور", n.actions.first().title.toString())
        assertEquals("the tap and the button open the same window", n.contentIntent, n.actions.first().actionIntent)
        val text = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()
        message.sections.forEach { (label, body) -> assertTrue(text.contains(label + (if (message.rows) ": " else "\n") + body)) }
    }

    @Test
    fun atMostThreeButtonsTheOldOnesStayAndShareComesLast(): Unit = runBlocking {
        val message = Notices.compose(context, NoticeSlot(Moment.AFTER, "fajr"), "بعد صلاة الفجر")!!
        assertEquals("the text of the button is the page that was shown", ShareText.notice(NoticeStore.load(context, message.key)!!), message.share)
        message.sections.forEach { (label, body) -> assertTrue(message.share!!.contains(label + "\n" + body)) }
        fun titles(message: NoticeMessage, vararg own: String): List<String> {
            val actions = own.map { NotificationCompat.Action(0, it, Notices.openApp(context, 78, "today")) }
            return Notices.builder(context, AlertChannel.PRAYER.id, 78, message, actions = actions).build().actions.map { it.title.toString() }
        }
        assertEquals(listOf("عرض المنشور", "مشاركة"), titles(message))
        assertEquals(listOf("عرض المنشور", "أذكار الصلاة", "مشاركة"), titles(message, "أذكار الصلاة"))
        assertEquals(listOf("عرض المنشور", "ناوي أصوم", "ليس الآن"), titles(message, "ناوي أصوم", "ليس الآن"))
        assertEquals(listOf("عرض المنشور", "أذكار الصلاة", "أذكار الصباح"), titles(message, "أذكار الصلاة", "أذكار الصباح", "ورد القرآن"))
        assertEquals("only the time: nothing to share", listOf("عرض المنشور"), titles(message.copy(share = null)))
        assertEquals("a playing Adhan", listOf("عرض المنشور", "إيقاف الأذان", "مشاركة"),
            AdhanNotifier.build(context, PrayerName.FAJR, AdhanNotifier.CHANNEL_SILENT, stop = Notices.openApp(context, 79, "today"), message = message)
                .actions.map { it.title.toString() })
    }

    /**
     * An ayah was cut from a real notification, because the lines are higher than the app had reckoned. Here Android's own
     * layout draws each notification at the greatest height the shade allows, and its last word must be there.
     */
    @Test
    fun androidShowsEveryNotificationToItsLastWord() {
        val library = runBlocking { com.wadhakkir.feature.worship.data.WorshipLibraryStore.current(context) }
        AlertChannels.ensure(context)
        val density = context.resources.displayMetrics.density
        val dp = { n: Int -> (n * density).toInt() }
        val width = minOf(context.resources.displayMetrics.widthPixels, context.resources.displayMetrics.heightPixels) - dp(32)
        val highest = dp(if (android.os.Build.VERSION.SDK_INT >= 31) 358 else 294)
        val slots = listOf("fajr", "dhuhr", "asr", "maghrib", "isha").flatMap { p -> listOf(Moment.BEFORE, Moment.AT, Moment.AFTER).map { NoticeSlot(it, p) } } +
            NoticeSlot(Moment.MORNING) + NoticeSlot(Moment.EVENING)
        var stacked = 0
        var all = 0
        for (form in NoticeForm.entries) for (slot in slots) {
            var history = com.wadhakkir.feature.notice.domain.NoticeHistory.EMPTY
            for (day in 20_800L until 20_808L) {
                val (result, message) = Notices.whole(context, "حان وقت صلاة المغرب", form) { room ->
                    com.wadhakkir.feature.notice.domain.NoticeComposer.compose(library, slot, day, history, room, form = form)
                }!!
                history = result.history
                all++
                if (!message.rows) stacked++
                val action = NotificationCompat.Action(0, "إيقاف الأذان", Notices.openApp(context, 90, "today"))
                val n = Notices.builder(context, AlertChannel.PRAYER.id, 90, message.copy(key = "test-page", share = "نص"), actions = listOf(action)).build()
                rule.runOnUiThread {
                    val views = Notification.Builder.recoverBuilder(context, n).createBigContentView()
                    val view = views.apply(context, android.widget.FrameLayout(context))
                    view.measure(
                        android.view.View.MeasureSpec.makeMeasureSpec(width, android.view.View.MeasureSpec.EXACTLY),
                        android.view.View.MeasureSpec.makeMeasureSpec(highest, android.view.View.MeasureSpec.AT_MOST),
                    )
                    view.layout(0, 0, view.measuredWidth, view.measuredHeight)
                    val whole = Notices.expanded(message, 1f, 1f).toString()
                    val body = texts(view).firstOrNull { it.text.toString() == whole }
                    assertNotNull("the text is in the notification: ${slot.key} $day", body)
                    val last = body!!.layout.lineCount - 1
                    val where = "$form ${slot.key} $day rows=${message.rows}: ${body.layout.lineCount} lines, ${body.layout.height} in ${body.height} of ${view.height}: " +
                        "drawn ${lines(body.layout)} at ${body.layout.width} | reckoned ${lines(com.wadhakkir.core.notifications.AlertHeight.layout(context, body.text))} | ${whole.replace('\n', '/')}"
                    assertEquals(where, whole.length, body.layout.getLineEnd(last))
                    assertEquals(where, 0, (0..last).sumOf { body.layout.getEllipsisCount(it) })
                    assertTrue(where, body.layout.height <= body.height)
                }
            }
        }
        // On a phone of an ordinary size the full form keeps its headings on their own lines.
        if (android.os.Build.VERSION.SDK_INT >= 31) assertTrue("$stacked of $all", stacked >= slots.size * 7)
    }

    /** The height of each line, to see at once which one differs. */
    private fun lines(layout: android.text.Layout) =
        (0 until layout.lineCount).map { layout.getLineBottom(it) - layout.getLineTop(it) }.toString() + "=" + layout.height + "/" + layout.width

    private fun texts(view: android.view.View): List<android.widget.TextView> = when (view) {
        is android.widget.TextView -> listOf(view)
        is android.view.ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    @Test
    fun shareOpensThePhonesListWithTheText() {
        val list = TextSharing.chooser("نص")
        assertEquals(Intent.ACTION_CHOOSER, list.action)
        @Suppress("DEPRECATION")
        val send = list.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/plain", send.type)
        assertEquals("نص", send.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun theWindowCopiesTheWholeNotificationAndEachPart() {
        show(page)
        // One for the whole, one for each of the three sections, one for the post and one for the related post.
        assertEquals(6, rule.onAllNodesWithTag("copy_text").fetchSemanticsNodes().size)
        assertEquals(6, rule.onAllNodesWithTag("share_text").fetchSemanticsNodes().size)
        rule.onNodeWithContentDescription("نسخ: الإشعار كاملًا").performScrollTo().assertHeightIsAtLeast(40.dp).performClick()
        copied(ShareText.notice(page))
        rule.onNodeWithContentDescription("نسخ: السنة الراتبة").performScrollTo().performClick()
        copied("السنة الراتبة\nسطر الوقت\n\nمن تطبيق وَذَكِّر")
    }

    /** Android lets only the window in front read the clipboard, and gives the focus a moment after the click. */
    private fun copied(expected: String) {
        fun now() = rule.runOnIdle { context.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString() }
        rule.waitUntil("the clipboard holds: $expected", 15_000) { now() == expected }
    }

    @Test
    fun theShortFormSendsThreeRowsAndItsWindowAndShareAreFull(): Unit = runBlocking {
        val prefs = (context as WaDhakkirApp).container.appPrefs
        assertEquals("who never chose keeps the full form", NoticeForm.FULL, prefs.settings.first().noticeForm)
        try {
            prefs.setNoticeForm(NoticeForm.SHORT)
            assertEquals("a new reader of the same store, as after a restart", NoticeForm.SHORT, com.wadhakkir.core.data.prefs.AppPrefs(context).settings.first().noticeForm)
            for (slot in listOf(NoticeSlot(Moment.AT, "asr"), NoticeSlot(Moment.AFTER, "fajr"), NoticeSlot(Moment.EVENING))) {
                val message = Notices.compose(context, slot, "حان وقت صلاة العصر")!!
                assertTrue(message.rows)
                assertEquals(3, message.sections.size)
                val n = Notices.builder(context, AlertChannel.PRAYER.id, 81, message).build()
                assertEquals(message.sections.joinToString("\n") { (label, text) -> "$label: $text" }, n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString())
                assertEquals("عرض المنشور", n.actions.first().title.toString())
                val saved = NoticeStore.load(context, message.key)!!
                assertTrue("the ayah is in the window and in the shared text", saved.sections.any { "﴿" in it.text } && "﴿" in message.share!!)
                assertEquals(ShareText.notice(saved), message.share)
            }
        } finally {
            prefs.setNoticeForm(NoticeForm.FULL)
        }
    }

    @Test
    fun oneTapChoosesTheFormAndTheMarkShowsIt() {
        runBlocking { com.wadhakkir.feature.worship.data.WorshipLibraryStore.restore(context) }
        var form by androidx.compose.runtime.mutableStateOf(NoticeForm.FULL)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                WaDhakkirTheme(darkTheme = false) { Column(Modifier.verticalScroll(rememberScrollState())) { NoticeFormCards(form, { form = it }) } }
            }
        }
        rule.onNodeWithTag("form_FULL").performScrollTo().assertIsSelected()
        rule.onNodeWithTag("form_SHORT").performScrollTo().assertIsNotSelected().performClick()
        rule.onNodeWithTag("form_SHORT").assertIsSelected().assertTextContains("النية: انوِ المحافظة على العصر")
        rule.onNodeWithTag("form_FULL").performScrollTo().assertIsNotSelected()
    }

    @Test
    fun closingTheWindowDoesNotOpenTheApp() {
        NoticeStore.save(context, "test-page", page)
        val intent: Intent = NoticeActivity.intent(context, "test-page", 0)
        ActivityScenario.launch<NoticeActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue("a task of its own", activity.isTaskRoot)
                activity.onBackPressedDispatcher.onBackPressed()
            }
            rule.waitUntil(10_000) { scenario.state == Lifecycle.State.DESTROYED }
        }
    }
}
