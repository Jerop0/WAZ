package com.wadhakkir.prayer

import com.wadhakkir.feature.prayer.domain.PrayerContextContent
import com.wadhakkir.feature.prayer.domain.PrayerContextLine
import com.wadhakkir.feature.prayer.domain.PrayerName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerContextContentTest {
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
