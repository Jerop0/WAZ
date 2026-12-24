package com.wadhakkir.reminder

import com.wadhakkir.core.notifications.AlertText
import com.wadhakkir.feature.reminder.domain.DailyPost
import com.wadhakkir.feature.reminder.domain.DailyPostDue
import com.wadhakkir.feature.reminder.domain.DailyPosts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** One post in the morning and one in the evening, and nothing between them. */
class DailyPostsTest {
    private val cairo: ZoneId = ZoneId.of("Africa/Cairo")
    private fun ms(text: String) = LocalDateTime.parse(text).atZone(cairo).toInstant().toEpochMilli()

    @Test
    fun aWholeWeekHasExactlyTwoPostsADay() {
        var now = ms("2026-12-24T00:00")
        val due = List(14) { DailyPosts.next(now, cairo).also { now = it.atMs } }
        assertEquals(List(7) { listOf(DailyPost.MORNING, DailyPost.EVENING) }.flatten(), due.map { it.post })
        assertEquals(ms("2026-12-24T07:00"), due.first().atMs)
        assertEquals(ms("2026-12-30T21:00"), due.last().atMs)
    }

    @Test
    fun theNextPostIsNeverTheOneBeingShown() {
        assertEquals(DailyPostDue(DailyPost.EVENING, ms("2026-12-24T21:00")), DailyPosts.next(ms("2026-12-24T07:00"), cairo))
        assertEquals(DailyPostDue(DailyPost.MORNING, ms("2026-12-25T07:00")), DailyPosts.next(ms("2026-12-24T21:00"), cairo))
    }

    @Test
    fun theMorningPostStaysAtSevenWhenEgyptMovesToSummerTime() {
        assertEquals(ms("2027-04-30T07:00"), DailyPosts.next(ms("2027-04-29T22:00"), cairo).atMs)
    }

    @Test
    fun anHourlyAlarmOfAnOlderVersionBelongsToNoPost() {
        assertNull(DailyPosts.of(ms("2026-12-24T13:20"), cairo))
        assertEquals(DailyPost.MORNING, DailyPosts.of(ms("2026-12-24T07:00"), cairo))
        assertEquals(DailyPost.EVENING, DailyPosts.of(ms("2026-12-24T21:00"), cairo))
    }

    @Test
    fun aLongPostIsShortenedAndKeepsItsIntentionAndName() {
        val post = "أول جملة في المنشور. " + "كلام طويل ".repeat(80)
        val text = DailyPosts.text(post, "النيّة: انوِ الخير.\nمن أسماء الله: الرزاق — كثير الرزق.")
        assertEquals("أول جملة في المنشور.\nالنيّة: انوِ الخير.\nمن أسماء الله: الرزاق — كثير الرزق.", text)
        assertTrue(AlertText.linesOf(text) <= AlertText.MAX_LINES)
        assertEquals("أول جملة في المنشور.", DailyPosts.text(post, null))
    }
}
