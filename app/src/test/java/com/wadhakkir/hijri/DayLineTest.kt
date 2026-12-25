package com.wadhakkir.hijri

import com.wadhakkir.feature.hijri.domain.DayContent
import com.wadhakkir.feature.hijri.domain.DayLine
import com.wadhakkir.feature.ramadan.domain.RamadanRegion
import com.wadhakkir.feature.ramadan.domain.RamadanSeason
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DayLineTest {
    private val start = LocalDate.of(2027, 2, 8)
    private fun region(confirmed: Boolean) = RamadanRegion(
        id = "EG", nameAr = "مصر", timeZone = "Africa/Cairo", authorityAr = "دار الإفتاء المصرية", authorityUrl = null,
        seasons = listOf(RamadanSeason(1448, start, null, confirmed)),
    )

    @Test
    fun theDateFollowsTheUsersCorrection() {
        val day = LocalDate.of(2026, 12, 25)
        val plain = DayLine.of(DayContent.HIJRI, day, 0, null).single()
        assertNotEquals(plain, DayLine.of(DayContent.HIJRI, day, 1, null).single())
        assertEquals(plain, DayLine.of(DayContent.HIJRI, day.plusDays(1), -1, null).single())
    }

    @Test
    fun theCountdownSaysExpectedUntilItIsAnnounced() {
        val day = start.minusDays(45)
        val expected = DayLine.of(DayContent.RAMADAN, day, 0, region(false)).single()
        assertTrue(expected, expected.startsWith("باقٍ على رمضان ") && expected.endsWith("(موعد متوقع)"))
        assertFalse(DayLine.of(DayContent.RAMADAN, day, 0, region(true)).single().contains("متوقع"))
        assertEquals("باقٍ على رمضان يوم واحد", DayLine.of(DayContent.RAMADAN, start.minusDays(1), 0, region(true)).single())
        assertTrue(DayLine.of(DayContent.RAMADAN, start.plusDays(2), 0, region(true)).single().contains("من رمضان"))
    }

    @Test
    fun bothMeansTwoLinesAndNoKnownDateMeansTheHijriDateOnly() {
        assertEquals(2, DayLine.of(DayContent.BOTH, start.minusDays(3), 0, region(false)).size)
        assertEquals(1, DayLine.of(DayContent.BOTH, start.minusDays(3), 0, null).size)
        assertEquals(1, DayLine.of(DayContent.RAMADAN, start.minusDays(3), 0, null).size)
        assertNotEquals(DayLine.of(DayContent.RAMADAN, start.minusDays(3), 0, region(true)), DayLine.of(DayContent.RAMADAN, start.minusDays(2), 0, region(true)))
    }
}
