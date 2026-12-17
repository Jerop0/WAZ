package com.wadhakkir.prayer

import com.wadhakkir.feature.prayer.domain.PrayerContextContent
import com.wadhakkir.feature.prayer.domain.PrayerContextLine
import com.wadhakkir.feature.prayer.domain.PrayerName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerContextContentTest {
    @Test
    fun intentionsRotateAndReadingFollowsFajr() {
        assertEquals(5, PrayerName.entries.map { PrayerContextContent.intention(it, 50L) }.toSet().size)
        assertTrue(PrayerContextContent.after(PrayerName.FAJR, 50L).contains("القرآن"))
        assertTrue(!PrayerContextContent.after(PrayerName.ISHA, 50L).contains("القرآن"))
    }

    @Test
    fun voluntaryFastAvoidsRamadanEidsAndTashriq() {
        val monday = java.time.DayOfWeek.MONDAY
        for (date in listOf(9 to 14, 10 to 1, 12 to 10, 12 to 11, 12 to 12, 12 to 13)) {
            assertNull(PrayerContextContent.fastingReason(date.first, date.second, monday))
        }
        assertEquals("الاثنين", PrayerContextContent.fastingReason(8, 5, monday))
        assertEquals("الخميس", PrayerContextContent.fastingReason(7, 4, java.time.DayOfWeek.THURSDAY))
        assertEquals("من الأيام البيض", PrayerContextContent.fastingReason(8, 14, monday))
    }

    private val lines = (1..43).map { PrayerContextLine("أركان الصلاة", "item $it", "المذهب الحنبلي", "src") }

    @Test
    fun theFiveAlertsOfADayNeverRepeatALine() {
        for (day in 0L..30L) {
            val picked = PrayerName.entries.map { PrayerContextContent.lineFor(lines, it, day) }
            assertEquals(5, picked.toSet().size)
        }
    }

    @Test
    fun everyLineIsUsedBeforeAnyRepeats() {
        val seq = (0L until 9L).flatMap { d -> PrayerName.entries.map { PrayerContextContent.lineFor(lines, it, d)!! } }
        assertEquals(43, seq.take(43).toSet().size)
    }

    @Test
    fun messageNamesTheUpcomingPrayerAndKeepsTheSource() {
        assertTrue(PrayerContextContent.title(PrayerName.MAGHRIB).contains("المغرب"))
        assertTrue(PrayerContextContent.lead(PrayerName.MAGHRIB, "١٠").contains("المغرب"))
        val text = PrayerContextContent.lessonText(lines[0])
        assertTrue(text.contains("المذهب الحنبلي") && text.contains("src"))
    }

    @Test
    fun noLessonsMeansNoLessonLine() {
        assertNull(PrayerContextContent.lineFor(emptyList(), PrayerName.FAJR, 3))
    }
}
