package com.wadhakkir.notice

import com.wadhakkir.core.notifications.AlertRoom
import com.wadhakkir.feature.notice.data.NoticeStore
import com.wadhakkir.feature.notice.domain.NoticeComposer
import com.wadhakkir.feature.notice.domain.NoticeHistory
import com.wadhakkir.feature.notice.domain.NoticePage
import com.wadhakkir.feature.notice.domain.NoticeSlot
import com.wadhakkir.feature.notice.domain.PageButton
import com.wadhakkir.feature.notice.domain.PagePost
import com.wadhakkir.feature.worship.domain.LineType
import com.wadhakkir.feature.worship.domain.Moment
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The reading window: the same texts as the notification, whole, and only posts linked to them. */
class NoticePageTest {
    private val library by lazy { NoticeComposerTest.bundledLibrary() }
    private val slots = listOf("fajr", "dhuhr", "asr", "maghrib", "isha").flatMap { p ->
        listOf(Moment.BEFORE, Moment.AT, Moment.AFTER).map { NoticeSlot(it, p) }
    } + NoticeSlot(Moment.MORNING) + NoticeSlot(Moment.EVENING)

    private fun notice(slot: NoticeSlot) =
        NoticeComposer.compose(library, slot, NoticeComposerTest.FIRST_DAY, NoticeHistory.EMPTY, AlertRoom.MODERN)!!.notice

    private fun page(slot: NoticeSlot) =
        NoticePage.of(library, notice(slot), "حان وقت صلاة المغرب", "٥:٠١ م", listOf(PageButton("أذكار الصلاة", "adhkar/hisn_25")))

    @Test
    fun theWindowShowsEverySectionInFullAndTheSameTexts() {
        for (slot in slots) {
            val notice = notice(slot)
            val page = page(slot)
            assertEquals(notice.sections.map { it.label to it.text }, page.sections.map { it.label to it.text })
            assertTrue("the notification shows nothing the window lacks", page.sections.map { it.text }.containsAll(notice.shown.map { it.text }))
            assertTrue("the post behind each section, with its source", page.sections.all { s -> s.lineNo > 0 && s.post != null && s.post!!.text.isNotBlank() })
        }
    }

    @Test
    fun aHadithOrAnAyahAlwaysHasItsSource() {
        val types = setOf("hadith", "quran", "scholarly_explanation")
        for (item in library.items.values.filter { it.contentType in types }) {
            assertTrue(item.id, NoticePage.post(item).sources.isNotEmpty())
        }
    }

    @Test
    fun relatedPostsAreOnlyThoseLinkedToThisNotification() {
        for (slot in slots) {
            val shown = notice(slot).sections.map { library.items.getValue(it.itemId!!) }
            val main = shown.filter { it.line!!.type in setOf(LineType.INTENTION, LineType.NAME, LineType.DHIKR) }
            val linked = main.flatMap { it.related }.toSet()
            for (post in page(slot).related) {
                assertTrue("${slot.key}: ${post.id}", post.id in linked)
                assertFalse("it is not a section already", post.id in shown.map { it.id })
            }
        }
    }

    @Test
    fun nothingLinkedMeansNoRelatedPartAndTheEditorsPostComesFirst() {
        val item = library.items.getValue("int_prayer_shukr")
        val alone = item.copy(related = emptyList())
        assertTrue(NoticePage.related(library, listOf(alone), emptyMap()).isEmpty())
        val ticked = alone.copy(line = alone.line!!.copy(posts = listOf("p1", "gone")))
        val post = PagePost("p1", "منشور من اللوحة", "نص", emptyList())
        assertEquals(listOf(post), NoticePage.related(library, listOf(ticked), mapOf("p1" to post, "p2" to post.copy(id = "p2"))))
    }

    @Test
    fun aSavedPageIsReadBackExactly() {
        for (slot in slots) page(slot).let { assertEquals(it, NoticePage.parse(it.toJson())) }
        val history = NoticeComposer.compose(library, slots.first(), 5, NoticeHistory.EMPTY, AlertRoom.MODERN)!!.history
        assertEquals(history, NoticeStore.decode(NoticeStore.encode(history)))
    }

    /** The app starts the window nowhere: only a notification's own tap or button holds its address. */
    @Test
    fun theWindowOpensOnlyFromATap() {
        val root = listOf("src/main/java/com/wadhakkir", "app/src/main/java/com/wadhakkir").map(::File).first { it.isDirectory }
        val users = root.walkTopDown().filter { it.extension == "kt" && "NoticeActivity" in it.readText() }.map { it.name }.toSet()
        assertEquals(setOf("NoticeActivity.kt", "Notices.kt"), users)
        val notices = File(root, "feature/notice/data/Notices.kt").readText()
        assertFalse(notices.contains("startActivity"))
        assertFalse(notices.contains("setFullScreenIntent"))
        assertEquals("inside the pending intent of the tap", 1, Regex("NoticeActivity\\.intent\\(").findAll(notices).count())
        val window = File(root, "feature/notice/ui/NoticeActivity.kt").readText()
        assertEquals("only «فتح التطبيق» opens the app", 1, Regex("startActivity\\(").findAll(window).count())
        assertTrue(window.contains("onClose = ::finishAndRemoveTask"))
    }
}
