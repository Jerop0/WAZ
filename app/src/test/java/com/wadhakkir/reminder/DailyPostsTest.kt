package com.wadhakkir.reminder

import com.wadhakkir.core.notifications.AlertText
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.reminder.domain.DailyPost
import com.wadhakkir.feature.reminder.domain.DailyPostDue
import com.wadhakkir.feature.reminder.domain.DailyPosts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** One post in the morning and one in the evening for whoever chose them, and nothing between them. */
class DailyPostsTest {
    private val cairo: ZoneId = ZoneId.of("Africa/Cairo")
    private val both = DailyPost.entries.toSet()
    private fun ms(text: String) = LocalDateTime.parse(text).atZone(cairo).toInstant().toEpochMilli()

    @Test
    fun aWholeWeekHasExactlyTwoPostsADay() {
        var now = ms("2026-12-24T00:00")
        val due = List(14) { DailyPosts.next(now, cairo, both)!!.also { now = it.atMs } }
        assertEquals(List(7) { listOf(DailyPost.MORNING, DailyPost.EVENING) }.flatten(), due.map { it.post })
        assertEquals(ms("2026-12-24T07:00"), due.first().atMs)
        assertEquals(ms("2026-12-30T21:00"), due.last().atMs)
    }

    @Test
    fun onlyTheChosenPostComesAndNoneWithoutAChoice() {
        assertNull(DailyPosts.next(ms("2026-12-24T00:00"), cairo, emptySet()))
        assertEquals(ms("2026-12-24T21:00"), DailyPosts.next(ms("2026-12-24T00:00"), cairo, setOf(DailyPost.EVENING))!!.atMs)
        assertEquals(ms("2026-12-25T07:00"), DailyPosts.next(ms("2026-12-24T07:00"), cairo, setOf(DailyPost.MORNING))!!.atMs)
    }

    @Test
    fun theNextPostIsNeverTheOneBeingShown() {
        assertEquals(DailyPostDue(DailyPost.EVENING, ms("2026-12-24T21:00"), bySun = false), DailyPosts.next(ms("2026-12-24T07:00"), cairo, both))
        assertEquals(DailyPostDue(DailyPost.MORNING, ms("2026-12-25T07:00"), bySun = false), DailyPosts.next(ms("2026-12-24T21:00"), cairo, both))
    }

    @Test
    fun theMorningPostStaysAtSevenWhenEgyptMovesToSummerTime() {
        assertEquals(ms("2027-04-30T07:00"), DailyPosts.next(ms("2027-04-29T22:00"), cairo, both)!!.atMs)
    }

    @Test
    fun anHourlyAlarmOfAnOlderVersionBelongsToNoPost() {
        assertNull(DailyPosts.of(ms("2026-12-24T13:20"), cairo))
        assertEquals(DailyPost.MORNING, DailyPosts.of(ms("2026-12-24T07:00"), cairo))
        assertEquals(DailyPost.EVENING, DailyPosts.of(ms("2026-12-24T21:00"), cairo))
    }

    @Test
    fun aLongPostIsShortenedAtASentence() {
        val post = "أول جملة في المنشور. " + "كلام طويل ".repeat(80)
        assertEquals("أول جملة في المنشور.", AlertText.summary(post, 90))
    }

    // ---- with the sun ----------------------------------------------------------------------------------------------

    private val cities = mapOf("القاهرة" to (30.0444 to 31.2357), "أسوان" to (24.0889 to 32.8998))
    private fun place(name: String) = cities.getValue(name).let { (lat, lon) -> PrayerLocation(cityAr = name, countryAr = "مصر", lat = lat, lon = lon) }
    private fun clock(due: DailyPostDue, zone: ZoneId = cairo) = java.time.Instant.ofEpochMilli(due.atMs).atZone(zone).toLocalTime()

    /** Reckoned with the equations of NOAA, not with the code of the app; two minutes to each side. */
    @Test
    fun sunriseOfCairoAndAswanInJuneAndDecember() {
        for ((city, date, at) in listOf(
            Triple("القاهرة", "2026-06-21", "05:54"), Triple("القاهرة", "2026-12-21", "06:46"), Triple("أسوان", "2026-06-21", "06:01"), Triple("أسوان", "2026-12-21", "06:27"),
        )) {
            val due = DailyPosts.at(java.time.LocalDate.parse(date), DailyPost.MORNING, cairo, bySun = true, place = place(city))
            assertTrue(due.bySun)
            val off = java.time.Duration.between(java.time.LocalTime.parse(at), clock(due)).abs().toMinutes()
            assertTrue("$city $date: ${clock(due)} and not $at", off <= 2)
            assertEquals("وقت الشروق", due.titleAr)
        }
    }

    @Test
    fun theLastThirdBelongsToTheNightBeforeAndComesBetweenMidnightAndDawn() {
        for (date in listOf("2026-06-21", "2026-12-21")) {
            val day = java.time.LocalDate.parse(date)
            val due = DailyPosts.at(day, DailyPost.EVENING, cairo, bySun = true, place = place("القاهرة"))
            val at = java.time.Instant.ofEpochMilli(due.atMs).atZone(cairo)
            assertEquals(day.plusDays(1), at.toLocalDate())
            assertTrue("$at", at.hour in 0..3)
            assertEquals("وقت القيام", due.titleAr)
        }
    }

    @Test
    fun withoutACityBothComeAtTheirFixedHour() {
        val sun = DailyPost.entries.toSet()
        val morning = DailyPosts.next(ms("2026-12-24T00:00"), cairo, both, sun)!!
        assertEquals(DailyPostDue(DailyPost.MORNING, ms("2026-12-24T07:00"), bySun = false), morning)
        val evening = DailyPosts.next(morning.atMs, cairo, both, sun)!!
        assertEquals(ms("2026-12-24T21:00") to "قبل أن تنام", evening.atMs to evening.titleAr)
    }

    @Test
    fun everyDayOfAYearHasBothOnceAndTheyFollowACityAndAZone() {
        val sun = DailyPost.entries.toSet()
        var now = ms("2026-12-24T12:00")
        val due = List(730) { DailyPosts.next(now, cairo, both, sun, place("القاهرة"))!!.also { d -> assertTrue(d.atMs > now); now = d.atMs } }
        assertEquals(365, due.count { it.post == DailyPost.MORNING })
        due.zipWithNext().forEach { (a, b) -> assertTrue("never two alike in a row", a.post != b.post) }
        // Another city, and the phone in another zone: the next alarm is made anew from both.
        val from = ms("2026-06-20T12:00")
        val here = DailyPosts.next(from, cairo, setOf(DailyPost.MORNING), sun, place("القاهرة"))!!
        assertTrue(here.atMs != DailyPosts.next(from, cairo, setOf(DailyPost.MORNING), sun, place("أسوان"))!!.atMs)
        val riyadh = ZoneId.of("Asia/Riyadh")
        assertEquals("the sun rises at the same moment", here.atMs.toDouble(), DailyPosts.next(from, riyadh, setOf(DailyPost.MORNING), sun, place("القاهرة"))!!.atMs.toDouble(), 90_000.0)
    }

    @Test
    fun whoeverNeverSwitchedThemFollowsTheMode() {
        assertTrue("معتاد", PrayerLocation().dailyByMode)
        assertTrue("هادئ", !PrayerLocation(beforeOff = com.wadhakkir.feature.prayer.domain.PrayerName.entries.toSet()).dailyByMode)
        val state = com.wadhakkir.feature.alerts.AlertState()
        assertTrue(state.isOn(com.wadhakkir.feature.alerts.AlertExtra.MORNING) && state.isOn(com.wadhakkir.feature.alerts.AlertExtra.EVENING))
        val chosen = state.copy(app = state.app.copy(morningPost = false, eveningPost = true), place = PrayerLocation(beforeOff = com.wadhakkir.feature.prayer.domain.PrayerName.entries.toSet()))
        assertTrue("what was switched stays", !chosen.isOn(com.wadhakkir.feature.alerts.AlertExtra.MORNING) && chosen.isOn(com.wadhakkir.feature.alerts.AlertExtra.EVENING))
    }
}
