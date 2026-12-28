package com.wadhakkir.ramadan

import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.ramadan.domain.RamadanCalendar
import com.wadhakkir.feature.ramadan.domain.RamadanCount
import com.wadhakkir.feature.ramadan.domain.RamadanDay
import com.wadhakkir.feature.ramadan.domain.RamadanDeed
import com.wadhakkir.feature.ramadan.domain.RamadanPhase
import com.wadhakkir.feature.ramadan.domain.RamadanRegion
import com.wadhakkir.feature.ramadan.domain.RamadanSeason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZonedDateTime

/** Ramadan hub: dates per region, local-calendar countdown, phase transitions, expected vs confirmed. */
class RamadanCalendarTest {
    private fun file(vararg candidates: String) = candidates.map(::File).first { it.isFile }
    private val asset by lazy { file("src/main/assets/ramadan/ramadan_dates.json", "app/src/main/assets/ramadan/ramadan_dates.json") }
    private val backend by lazy { file("../backend/data/ramadan_dates.json", "backend/data/ramadan_dates.json") }

    private val egypt by lazy { RamadanCalendar.parse(asset.readText()).region("EG")!! }

    @Test
    fun theBundledFallbackIsTheSameFileTheServerPublishes() {
        assertEquals(backend.readText(), asset.readText())
    }

    @Test
    fun egypt1448IsSeededAsAnExpectedDateNamingDarAlIfta() {
        val season = egypt.seasons.single { it.hijriYear == 1448 }
        assertEquals(LocalDate.of(2027, 2, 8), season.start)
        assertFalse("an expectation, never presented as confirmed", season.confirmed)
        assertEquals("Africa/Cairo", egypt.timeZone)
        assertTrue(egypt.authorityAr.contains("دار الإفتاء"))
    }

    @Test
    fun theNewerOfTheCachedAndBundledDatesIsUsed() {
        val bundled = RamadanCalendar.parse(asset.readText())
        val older = bundled.copy(updatedAt = "2026-01-01T00:00:00Z")
        val newer = bundled.copy(updatedAt = "2027-02-07T18:00:00Z")
        assertEquals(bundled, RamadanCalendar.newest(older, bundled))
        assertEquals(newer, RamadanCalendar.newest(newer, bundled))
        assertEquals(bundled, RamadanCalendar.newest(bundled.copy(updatedAt = null), bundled))
        assertEquals(bundled, RamadanCalendar.newest(null, bundled)) // offline first run
        assertEquals(older, RamadanCalendar.newest(older, null))
        assertEquals(bundled, RamadanCalendar.newest(newer.copy(regions = emptyList()), bundled))
    }

    @Test
    fun onlyAnExplicitConfirmationIsShownAsConfirmed() {
        listOf("expected", "", "CONFIRMED?", "announced").forEach { status ->
            val json = asset.readText().replace("\"expected\"", "\"$status\"")
            assertFalse(status, RamadanCalendar.parse(json).region("EG")!!.seasons.single().confirmed)
        }
    }

    @Test
    fun countdownCountsLocalCalendarDatesAndNeverGoesNegative() {
        val p = RamadanCalendar.phase(egypt, LocalDate.of(2026, 12, 10))
        assertEquals(60, (p as RamadanPhase.Preparing).daysLeft)
        assertEquals(1, (RamadanCalendar.phase(egypt, LocalDate.of(2027, 2, 7)) as RamadanPhase.Preparing).daysLeft)
        assertEquals(RamadanCalendar.TITLE_PREPARING, RamadanCalendar.title(p))
    }

    @Test
    fun theFirstDayTurnsIntoRamadanInsteadOfShowingZeroDays() {
        val first = RamadanCalendar.phase(egypt, LocalDate.of(2027, 2, 8))
        assertEquals(1, (first as RamadanPhase.Active).day)
        assertEquals(RamadanCalendar.TITLE_ACTIVE, RamadanCalendar.title(first))
        assertEquals(30, (RamadanCalendar.phase(egypt, LocalDate.of(2027, 3, 9)) as RamadanPhase.Active).day)
        assertTrue(RamadanCalendar.phase(egypt, LocalDate.of(2027, 3, 10)) is RamadanPhase.After)
    }

    @Test
    fun todayIsTheRegionsDateNotUtcAroundMidnight() {
        // 22:30 UTC on 7 Feb is already 00:30 on 8 Feb in Cairo (UTC+2): Ramadan day 1 there.
        val ms = ZonedDateTime.parse("2027-02-07T22:30:00Z").toInstant().toEpochMilli()
        assertEquals(LocalDate.of(2027, 2, 8), RamadanCalendar.today(egypt, ms))
        val before = ZonedDateTime.parse("2027-02-07T21:59:00Z").toInstant().toEpochMilli()
        assertEquals(1, (RamadanCalendar.phase(egypt, RamadanCalendar.today(egypt, before)) as RamadanPhase.Preparing).daysLeft)
    }

    @Test
    fun aConfirmedOrMovedDateUpdatesTheCountdownButKeepsTheSameSeasonPlan() {
        val moved = egypt.copy(seasons = listOf(RamadanSeason(1448, LocalDate.of(2027, 2, 9), LocalDate.of(2027, 3, 10), confirmed = true)))
        val today = LocalDate.of(2027, 2, 7)
        val before = RamadanCalendar.phase(egypt, today)
        val after = RamadanCalendar.phase(moved, today)
        assertEquals(2, (after as RamadanPhase.Preparing).daysLeft)
        assertTrue(after.season.confirmed)
        // The user's checklist is keyed by the Hijri year, which does not change with the date.
        assertEquals(RamadanCalendar.planYear(before), RamadanCalendar.planYear(after))
        assertEquals(30, (RamadanCalendar.phase(moved, LocalDate.of(2027, 3, 10)) as RamadanPhase.Active).day)
    }

    @Test
    fun aRegionWithoutDatesIsUnknownAndOtherCountriesAreNotForcedOntoEgypt() {
        val other = RamadanRegion("XX", "بلد آخر", "Asia/Riyadh", "الجهة الرسمية", null, emptyList())
        assertEquals(RamadanPhase.Unknown, RamadanCalendar.phase(other, LocalDate.of(2027, 2, 8)))
        assertEquals(null, RamadanCalendar.planYear(RamadanPhase.Unknown))
    }

    @Test
    fun suggestionsNeverBlame() {
        assertEquals(8, RamadanCalendar.SUGGESTIONS.size)
        val shame = Regex("%|درجة|تقصير|فشل|متأخر")
        RamadanCalendar.SUGGESTIONS.forEach { assertFalse(it, shame.containsMatchIn(it)) }
    }

    private val times = mapOf(PrayerName.FAJR to 303, PrayerName.DHUHR to 730, PrayerName.ASR to 920, PrayerName.MAGHRIB to 1067, PrayerName.ISHA to 1144)

    @Test
    fun theDayCountsToIftarAndTheNightToTheEndOfSuhur() {
        assertEquals(RamadanCount(false, 60), RamadanDay.count(243, times, times, lastDay = false))
        assertEquals(RamadanCount(true, 764), RamadanDay.count(303, times, times, lastDay = false))
        assertEquals("ساعتين و١٠ دقائق", RamadanDay.count(1067 - 130, times, times, lastDay = false)!!.words)
        assertEquals(RamadanCount(false, 24 * 60 - 1067 + 301), RamadanDay.count(1067, times, times + (PrayerName.FAJR to 301), lastDay = false))
        assertEquals("nothing is left after the last Maghrib", null, RamadanDay.count(1067, times, times, lastDay = true))
        assertEquals("no city, no invented time", null, RamadanDay.count(500, emptyMap(), emptyMap(), lastDay = false))
    }

    @Test
    fun theLastTenNightsBeginAfterTheTwentiethMaghrib() {
        fun heading(day: Int, minute: Int) = RamadanDay.lastTen(day, RamadanDay.night(day, minute, times))
        assertEquals(null, heading(20, 1066))
        assertEquals("العشر الأواخر · ليلة ٢١", heading(20, 1067))
        assertEquals("العشر الأواخر · ليلة ٢١", heading(21, 100))
        assertEquals("العشر الأواخر", heading(21, 700))
        assertEquals("العشر الأواخر", heading(30, 1100))
    }

    @Test
    fun theDaysLeftAgreeWithTheirNumber() {
        assertEquals("٤٦" to "يومًا على رمضان", RamadanDay.left(46))
        assertEquals("٣" to "أيام على رمضان", RamadanDay.left(3))
        assertEquals("١٠٠" to "يوم على رمضان", RamadanDay.left(100))
        assertEquals("١٠٥" to "أيام على رمضان", RamadanDay.left(105))
        assertEquals("يومان" to "على رمضان", RamadanDay.left(2))
        assertEquals("غدًا", RamadanDay.left(1).first)
    }

    @Test
    fun eachDayHasItsJuz() {
        val names = (1..30).map { RamadanDay.labelOf(RamadanDeed.QURAN, it) }
        assertEquals(30, names.toSet().size)
        assertEquals("وردي: الجزء الأول", names[0])
        assertEquals("وردي: الجزء الثاني عشر", names[11])
        assertEquals("وردي: الجزء العشرون", names[19])
        assertEquals("وردي: الجزء الحادي والعشرون", names[20])
        assertEquals("وردي: الجزء الثلاثون", names[29])
    }

    @Test
    fun theClosingStandsBesideTheNextCountdownForAWhile() {
        val next = RamadanSeason(1449, LocalDate.of(2028, 1, 28), null, confirmed = false)
        val both = egypt.copy(seasons = egypt.seasons + next)
        assertEquals(1448, RamadanCalendar.justEnded(both, LocalDate.of(2027, 3, 15))?.hijriYear)
        assertEquals(null, RamadanCalendar.justEnded(both, LocalDate.of(2027, 6, 1)))
        assertTrue(RamadanCalendar.phase(both, LocalDate.of(2027, 3, 15)) is RamadanPhase.Preparing)
    }
}
