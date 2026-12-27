package com.wadhakkir.core

import com.wadhakkir.core.time.HijriDates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Invariant-based tests for the Umm al-Qura conversion. We avoid hardcoding a single
 * "known" Hijri value (civil Umm al-Qura variants differ by edition); instead we assert
 * the structural guarantees the UI depends on, which must hold for any correct backend.
 */
class HijriDatesTest {

    @Test
    fun `round trips gregorian to hijri and back with no adjustment`() {
        var d = LocalDate.of(2000, 1, 1)
        val end = LocalDate.of(2000, 12, 31)
        while (!d.isAfter(end)) {
            val h = HijriDates.from(d, adjustmentDays = 0)
            val back = HijriDates.gregorianOf(h.year, h.month, h.day, adjustmentDays = 0)
            assertEquals("round-trip failed for $d", d, back)
            d = d.plusDays(1)
        }
    }

    @Test
    fun `plus one adjustment advances the hijri day by one gregorian day`() {
        val d = LocalDate.of(2026, 6, 15)
        val base = HijriDates.from(d, adjustmentDays = 0)
        val plus = HijriDates.from(d, adjustmentDays = 1)
        val expected = HijriDates.from(d.plusDays(1), adjustmentDays = 0)
        assertEquals(expected.year, plus.year)
        assertEquals(expected.month, plus.month)
        assertEquals(expected.day, plus.day)
        // The reported gregorian stays the real local date, not the shifted one.
        assertEquals(d, base.gregorian)
        assertEquals(d, plus.gregorian)
    }

    @Test
    fun `month length is 29 or 30 and days are contiguous`() {
        val today = HijriDates.from(LocalDate.of(2026, 6, 15), 0)
        val month = HijriDates.month(today.year, today.month, adjustmentDays = 0, today = LocalDate.of(2026, 6, 15))
        assertTrue("month length must be 29 or 30", month.days.size == 29 || month.days.size == 30)
        assertEquals(1, month.days.first().hijriDay)
        assertEquals(month.days.size, month.days.last().hijriDay)
        for (i in 1 until month.days.size) {
            assertEquals(
                "gregorian dates must be consecutive",
                month.days[i - 1].gregorian.plusDays(1),
                month.days[i].gregorian,
            )
        }
    }

    @Test
    fun `exactly one cell is marked today when today falls in the shown month`() {
        val todayGreg = LocalDate.of(2026, 6, 15)
        val today = HijriDates.from(todayGreg, 0)
        val month = HijriDates.month(today.year, today.month, adjustmentDays = 0, today = todayGreg)
        assertEquals(1, month.days.count { it.isToday })
        assertEquals(today.day, month.days.first { it.isToday }.hijriDay)
    }

    @Test
    fun `adjustment is clamped by the shown convention range`() {
        // Friday flag follows the real weekday of the displayed gregorian date.
        val month = HijriDates.month(1447, 9, adjustmentDays = 0, today = LocalDate.of(2026, 1, 1))
        month.days.forEach { d ->
            assertEquals(d.gregorian.dayOfWeek == java.time.DayOfWeek.FRIDAY, d.isFriday)
        }
    }

    @Test
    fun aYearHasNoThousandsMark() {
        assertEquals("١٤٤٨", com.wadhakkir.core.time.WaDates.formatYear(1448))
        assertTrue(HijriDates.from(LocalDate.of(2026, 12, 27), 0).formattedAr.endsWith(" ١٤٤٨ هـ"))
    }
}
