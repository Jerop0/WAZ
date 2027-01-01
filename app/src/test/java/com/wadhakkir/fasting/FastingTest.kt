package com.wadhakkir.fasting

import com.wadhakkir.feature.fasting.data.FastingGuide
import com.wadhakkir.feature.fasting.data.fastingTimes
import com.wadhakkir.feature.fasting.domain.DayTimes
import com.wadhakkir.feature.fasting.domain.FastingAlertKind
import com.wadhakkir.feature.fasting.domain.FastingAnswers
import com.wadhakkir.feature.fasting.domain.FastingCalendar
import com.wadhakkir.feature.fasting.domain.FastingDay
import com.wadhakkir.feature.fasting.domain.FastingMessages
import com.wadhakkir.feature.fasting.domain.FastingOccasion
import com.wadhakkir.feature.fasting.domain.FastingMark
import com.wadhakkir.feature.fasting.domain.FastingPlan
import com.wadhakkir.feature.fasting.domain.whyAr
import com.wadhakkir.feature.fasting.domain.FastingSettings
import com.wadhakkir.feature.fasting.domain.HijriDay
import com.wadhakkir.feature.fasting.domain.NoFastReason
import com.wadhakkir.feature.fasting.domain.OccasionGroup
import com.wadhakkir.feature.fasting.ui.FastingCardRule
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.ramadan.domain.RamadanSeason
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

class FastingTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val monday = LocalDate.of(2026, 12, 21)
    private fun day(date: LocalDate, m: Int, d: Int, y: Int = 1448, seasons: List<RamadanSeason> = emptyList()) =
        FastingCalendar.day(date, HijriDay(y, m, d), seasons)

    @Test
    fun mondaysAndThursdaysButNotOtherWeekdays() {
        assertEquals(listOf(FastingOccasion.MONDAY), day(monday, 6, 2).occasions)
        assertEquals(listOf(FastingOccasion.THURSDAY), day(monday.plusDays(3), 6, 5).occasions)
        assertTrue(day(monday.plusDays(4), 6, 6).occasions.isEmpty()) // Friday is never suggested on its own
    }

    @Test
    fun whiteDaysAndOverlapsStayOneDay() {
        val d = day(monday, 6, 14)
        assertEquals(listOf(FastingOccasion.MONDAY, FastingOccasion.WHITE_DAY), d.occasions)
        val text = FastingMessages.eve(d.occasions, shaban = false)
        assertTrue(text.contains("الأيام البيض") && text.contains("الاثنين"))
        assertTrue("one message for the day", text.count { it == '؟' } <= 1)
    }

    @Test
    fun fastingAlertsFollowTheSamePrayerTimesAsTheScreen() {
        val cairo = PrayerLocation(lat = 30.0444, lon = 31.2357)
        val row = cairo.timesOn(monday, monday.atTime(12, 0).atZone(zone).offset.totalSeconds / 3600.0)
        assertEquals(
            DayTimes(row[PrayerName.FAJR], row[PrayerName.DHUHR], row[PrayerName.MAGHRIB], row[PrayerName.ISHA]),
            cairo.fastingTimes(monday, zone),
        )
        assertNull(PrayerLocation().fastingTimes(monday, zone))
    }

    /** Every meaning and rule on the page has its evidence, and the sources are only the Quran, Bukhari and Muslim. */
    @Test
    fun theGuideHasEvidenceForEveryLesson() {
        val file = listOf("src/main/assets/fasting/guide.json", "app/src/main/assets/fasting/guide.json").map(::File).first { it.isFile }
        val guide = FastingGuide.parse(file.readText())
        assertEquals(8 to 9, guide.secrets.size to guide.rules.size)
        for (lesson in guide.secrets + guide.rules) {
            assertTrue(lesson.titleAr, lesson.textAr.isNotBlank() && lesson.evidenceAr.isNotBlank())
            assertTrue(lesson.citationAr, lesson.quran || lesson.citationAr.startsWith("صحيح البخاري") || lesson.citationAr.startsWith("صحيح مسلم"))
        }
        assertTrue(guide.noteAr.contains("أهل العلم"))
    }

    @Test
    fun everyDayOfTheCalendarHasOneMarkAndAReason() {
        fun mark(date: LocalDate, month: Int, d: Int) = day(date, month, d).let { FastingMark.of(it) to it.whyAr() }
        assertEquals(FastingMark.WEEKLY to "يوم اثنين، يُستحب صيامه.", mark(monday, 7, 19))
        assertEquals(FastingMark.WHITE to "يوم اثنين، ومن الأيام البيض، يُستحب صيامه.", mark(monday, 7, 14))
        assertEquals(FastingMark.SEASON, mark(monday, 12, 9).first)
        assertEquals(FastingMark.FORBIDDEN, mark(monday, 12, 11).first)
        assertEquals(FastingMark.RAMADAN, mark(monday, 9, 14).first)
        assertEquals(FastingMark.NONE, mark(monday.plusDays(1), 7, 20).first)
    }

    @Test
    fun oneDayCanBeRemindedWhileTheReminderOfAllIsOff() {
        val sunday = monday.minusDays(1)
        val off = FastingSettings(enabled = false)
        val next = FastingPlan.next(at(sunday, 12, 0), zone, off, FastingAnswers(reminded = setOf(monday.toEpochDay())), cal(emptyMap()), noTimes)!!
        assertEquals(FastingAlertKind.EVE to monday, next.kind to next.date)
        assertNull("an answer ends it", FastingPlan.next(at(sunday, 12, 0), zone, off, FastingAnswers(intended = setOf(monday.toEpochDay()), reminded = setOf(monday.toEpochDay())), cal(emptyMap()), noTimes))
        assertNull("a day that is not fasted is never asked about", FastingPlan.next(at(sunday, 12, 0), zone, off, FastingAnswers(reminded = setOf(monday.toEpochDay())), cal(mapOf(monday to day(monday, 12, 10))), noTimes))
    }

    @Test
    fun yearlyOccasions() {
        assertEquals(listOf(FastingOccasion.ARAFAH), day(monday.plusDays(1), 12, 9).occasions)
        assertEquals(listOf(FastingOccasion.TASUA), day(monday.plusDays(1), 1, 9).occasions)
        assertEquals(listOf(FastingOccasion.ASHURA), day(monday.plusDays(1), 1, 10).occasions)
        assertEquals(listOf(FastingOccasion.DHUL_HIJJAH), day(monday.plusDays(1), 12, 3).occasions)
        assertEquals(listOf(FastingOccasion.SHAWWAL), day(monday.plusDays(1), 10, 2).occasions)
    }

    @Test
    fun eidTashreeqAndRamadanAreNeverSuggested() {
        assertEquals(NoFastReason.EID, day(monday, 10, 1).noFast)
        assertEquals(NoFastReason.EID, day(monday, 12, 10).noFast)
        listOf(11, 12, 13).forEach { assertEquals(NoFastReason.TASHREEQ, day(monday, 12, it).noFast) }
        assertTrue(day(monday, 12, 13).occasions.isEmpty()) // a white day that is also Tashreeq
        assertEquals(NoFastReason.RAMADAN, day(monday, 9, 14).noFast)
        assertFalse(day(monday, 9, 14).suggested)
    }

    @Test
    fun theRegionsRamadanDatesWinOverTheCalculatedMonth() {
        val start = LocalDate.of(2027, 2, 8)
        val season = RamadanSeason(1448, start, LocalDate.of(2027, 3, 9), confirmed = false)
        // The calculation still says Sha'ban 30, but the region starts Ramadan that day.
        assertEquals(NoFastReason.RAMADAN, day(start, 8, 30, seasons = listOf(season)).noFast)
        assertEquals(NoFastReason.BEFORE_RAMADAN, day(start.minusDays(1), 8, 29, seasons = listOf(season)).noFast)
        assertEquals(NoFastReason.BEFORE_RAMADAN, day(start.minusDays(2), 8, 28, seasons = listOf(season)).noFast)
        // The region's Eid is the day after its announced end, even if the calculation is a day off.
        assertEquals(NoFastReason.EID, day(LocalDate.of(2027, 3, 10), 9, 30, seasons = listOf(season)).noFast)
        // A Monday in Sha'ban, well before Ramadan, is suggested and mentions Sha'ban.
        val shaban = day(LocalDate.of(2027, 1, 25), 8, 16, seasons = listOf(season))
        assertTrue(shaban.suggested && shaban.inShaban)
    }

    @Test
    fun aHijriAdjustmentMovesTheWhiteDays() {
        // The same date is the 12th with one adjustment and the 13th with another.
        assertFalse(day(monday.plusDays(1), 6, 12).suggested)
        assertTrue(day(monday.plusDays(1), 6, 13).suggested)
    }

    @Test
    fun switchedOffGroupsAreNotOffered() {
        val d = day(monday, 6, 14)
        assertEquals(listOf(FastingOccasion.WHITE_DAY), FastingCalendar.wanted(d, setOf(OccasionGroup.MONTHLY)))
        assertTrue(FastingCalendar.wanted(d, emptySet()).isEmpty())
    }

    @Test
    fun prayerBoundariesOverrideTheGeneralGracePeriod() {
        val current = DayTimes(300, 720, 1020, 1140)
        val dawn = com.wadhakkir.feature.fasting.domain.FastingAlert(FastingAlertKind.BEFORE_FAJR, monday, at(monday, 4, 15))
        val sunset = dawn.copy(kind = FastingAlertKind.BEFORE_MAGHRIB, atMs = at(monday, 16, 40))
        assertFalse(FastingPlan.isStale(dawn, at(monday, 4, 59), zone, current))
        assertTrue(FastingPlan.isStale(dawn, at(monday, 5, 0), zone, current))
        assertTrue(FastingPlan.isStale(sunset, at(monday, 17, 0), zone, current))
        assertTrue(FastingPlan.isStale(dawn, at(monday, 4, 55), zone, current.copy(fajr = 290)))
    }

    @Test
    fun sparseOccasionsStayScheduled() {
        for ((group, distance, month) in listOf(Triple(OccasionGroup.MONTHLY, 24L, 7), Triple(OccasionGroup.YEARLY, 160L, 10))) {
            val date = monday.plusDays(distance)
            val result = FastingPlan.next(at(monday, 8, 0), zone, FastingSettings(groups = setOf(group)),
                FastingAnswers(), cal(mapOf(date to day(date, month, 13))), noTimes)
            assertEquals(date, result?.date)
        }
    }

    @Test
    fun explicitlyRequestedTimeReplacesTheEveningQuestionWithoutConfirmingAFast() {
        val sunday = monday.minusDays(1)
        val requested = at(sunday, 14, 30)
        val answers = FastingAnswers(askDay = monday.toEpochDay(), askAt = requested)
        val settings = FastingSettings()
        val next = FastingPlan.next(at(sunday, 14, 0), zone, settings, answers, cal(emptyMap()), noTimes)
        assertEquals(requested, next?.atMs)
        assertTrue(answers.intended.isEmpty())
        assertTrue(FastingCardRule.card(day(sunday, 6, 1), day(monday, 6, 2), settings, answers, null)!!.requested)
        assertTrue(FastingPlan.next(requested, zone, settings, answers, cal(emptyMap()), noTimes)?.date != monday)
    }

    private val noTimes: (LocalDate) -> DayTimes? = { null }
    private fun cal(map: Map<LocalDate, FastingDay>): (LocalDate) -> FastingDay = { map[it] ?: FastingCalendar.day(it, HijriDay(1448, 6, 20), emptyList()) }
    private fun at(date: LocalDate, h: Int, m: Int) = date.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun theEveningBeforeAsksAndAnAnswerStopsTheQuestion() {
        val sunday = monday.minusDays(1)
        val next = FastingPlan.next(at(sunday, 12, 0), zone, FastingSettings(), FastingAnswers(), cal(emptyMap()), noTimes)!!
        assertEquals(FastingAlertKind.EVE to monday, next.kind to next.date)
        assertEquals(at(sunday, 21, 30), next.atMs)
        val declined = FastingPlan.next(at(sunday, 12, 0), zone, FastingSettings(), FastingAnswers(declined = setOf(monday.toEpochDay())), cal(emptyMap()), noTimes)!!
        assertTrue(declined.date != monday)
    }

    @Test
    fun onlyAnIntendedDayGetsDaytimeReminders() {
        val times: (LocalDate) -> DayTimes? = { DayTimes(fajr = 300, dhuhr = 720, maghrib = 1020, isha = 1100) }
        val intended = FastingAnswers(intended = setOf(monday.toEpochDay()))
        val kinds = generateSequence(FastingPlan.next(at(monday, 0, 0), zone, FastingSettings(beforeFajr = true), intended, cal(emptyMap()), times)) {
            FastingPlan.next(it.atMs, zone, FastingSettings(beforeFajr = true), intended, cal(emptyMap()), times)
        }.takeWhile { it.date == monday }.map { it.kind }.toList()
        assertEquals(listOf(FastingAlertKind.BEFORE_FAJR, FastingAlertKind.MIDDAY, FastingAlertKind.BEFORE_MAGHRIB), kinds)
        // Without an answer there is no daytime reminder, and before-Fajr follows its own switch.
        val unanswered = FastingPlan.next(at(monday, 0, 0), zone, FastingSettings(), FastingAnswers(), cal(emptyMap()), times)!!
        assertTrue(unanswered.kind == FastingAlertKind.EVE)
        val noFajr = FastingPlan.next(at(monday, 0, 0), zone, FastingSettings(), intended, cal(emptyMap()), times)!!
        assertEquals(FastingAlertKind.MIDDAY, noFajr.kind)
    }

    @Test
    fun disabledMeansNothingAndStaleAlertsAreDropped() {
        assertNull(FastingPlan.next(at(monday, 0, 0), zone, FastingSettings(enabled = false), FastingAnswers(), cal(emptyMap()), noTimes))
        val alert = com.wadhakkir.feature.fasting.domain.FastingAlert(FastingAlertKind.EVE, monday, at(monday.minusDays(1), 21, 30))
        assertFalse(FastingPlan.isStale(alert, at(monday.minusDays(1), 22, 0), zone))
        assertTrue(FastingPlan.isStale(alert, at(monday.minusDays(1), 23, 30), zone)) // after a reboot or Doze
        assertTrue(FastingPlan.isStale(alert, at(monday.plusDays(1), 0, 10), zone))
    }

    @Test
    fun theTodayCardAsksOnceAndRespectsAnswers() {
        val sunday = day(monday.minusDays(1), 6, 1)
        val mon = day(monday, 6, 2)
        val ask = FastingCardRule.card(sunday, mon, FastingSettings(), FastingAnswers(), null)!!
        assertEquals(monday, ask.askFor)
        assertNull(FastingCardRule.card(sunday, mon, FastingSettings(), FastingAnswers(declined = setOf(monday.toEpochDay())), null))
        val fasting = FastingCardRule.card(mon, day(monday.plusDays(1), 6, 3), FastingSettings(), FastingAnswers(intended = setOf(monday.toEpochDay())), null)!!
        assertTrue(fasting.fastingToday && fasting.askFor == null)
        val ramadan = FastingCardRule.card(day(monday.plusDays(1), 7, 20), day(monday.plusDays(2), 7, 21), FastingSettings(), FastingAnswers(), 20)!!
        assertTrue(ramadan.message.contains("رمضان"))
    }

    @Test
    fun everyOccasionAndRuleHasAVerifiedSource() {
        val file = listOf(File("src/main/assets/fasting/sources.json"), File("app/src/main/assets/fasting/sources.json")).first { it.isFile }
        val second = JSONObject(listOf("../content/second_sources.json", "content/second_sources.json").map(::File).first { it.isFile }.readText()).getJSONObject("fasting")
        val rows = JSONObject(file.readText()).getJSONArray("records")
        val ids = (0 until rows.length()).map { rows.getJSONObject(it) }.onEach { o ->
            listOf("quoteAr", "collectionAr", "number", "narratorAr", "gradeAr", "graderAr").forEach {
                assertTrue("${o.getString("id")} $it", o.optString(it).isNotBlank())
            }
            // Checked against a second source, whose address is kept in the repository and not in the app.
            assertTrue(o.getString("id"), o.getBoolean("secondSourceChecked") && second.getString(o.getString("id")).startsWith("https://"))
            assertTrue(o.isNull("scholarReviewer"))
        }.map { it.getString("id") }.toSet()
        FastingOccasion.entries.forEach { assertTrue(it.name, it.sourceId in ids) }
        NoFastReason.entries.mapNotNull { it.sourceId }.forEach { assertTrue(it, it in ids) }
    }
}
