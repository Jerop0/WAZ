package com.wadhakkir.availability

import com.wadhakkir.feature.availability.domain.AvailabilityMath
import com.wadhakkir.feature.availability.domain.WeeklyAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class WeeklyAvailabilityTest {

    private fun avail(vararg cells: Pair<DayOfWeek, Int>) =
        WeeklyAvailability(cells.map { it.first.value to it.second }.toSet())

    @Test
    fun mergeHours_formsContiguousRanges() {
        assertEquals(listOf(18..21), WeeklyAvailability.mergeHours(listOf(18, 19, 20, 21)))
        assertEquals(listOf(6..7, 18..20), WeeklyAvailability.mergeHours(listOf(20, 6, 19, 7, 18)))
        assertEquals(emptyList<IntRange>(), WeeklyAvailability.mergeHours(emptyList()))
        assertEquals(listOf(9..9), WeeklyAvailability.mergeHours(listOf(9, 9)))
    }

    @Test
    fun formatRange_showsEndAsNextHour() {
        val r = WeeklyAvailability.mergeHours(listOf(18, 19, 20, 21)).single()
        assertEquals("18:00 – 22:00", WeeklyAvailability.formatRange(r) { "%02d:00".format(it) })
    }

    @Test
    fun rangesPerDay_areIndependent() {
        val a = avail(DayOfWeek.SATURDAY to 18, DayOfWeek.SATURDAY to 19, DayOfWeek.SUNDAY to 10)
        assertEquals(listOf(18..19), a.rangesOf(DayOfWeek.SATURDAY))
        assertEquals(listOf(10..10), a.rangesOf(DayOfWeek.SUNDAY))
        assertEquals(emptyList<IntRange>(), a.rangesOf(DayOfWeek.MONDAY)) // unspecified, not free
    }

    @Test
    fun multiplePeriodsPerDay() {
        val a = avail(DayOfWeek.MONDAY to 6, DayOfWeek.MONDAY to 7, DayOfWeek.MONDAY to 20, DayOfWeek.MONDAY to 21)
        assertEquals(listOf(6..7, 20..21), a.rangesOf(DayOfWeek.MONDAY))
    }

    @Test
    fun isAvailable_andTotals() {
        val a = avail(DayOfWeek.FRIDAY to 14)
        assertTrue(a.isAvailable(DayOfWeek.FRIDAY, 14))
        assertFalse(a.isAvailable(DayOfWeek.FRIDAY, 15))
        assertFalse(a.isAvailable(DayOfWeek.THURSDAY, 14))
        assertEquals(1, a.totalHours)
        assertTrue(WeeklyAvailability().isEmpty())
    }

    @Test
    fun outsideAvailability_warnsOnlyWhenAvailabilityDeclaredForThatDay() {
        val a = avail(DayOfWeek.SATURDAY to 18, DayOfWeek.SATURDAY to 19) // free 18:00–20:00
        // Fully inside free time:
        assertFalse(AvailabilityMath.outsideAvailability(a, DayOfWeek.SATURDAY, 18 * 60, 19 * 60))
        // Partly outside (ends at 20:30, past 20:00):
        assertTrue(AvailabilityMath.outsideAvailability(a, DayOfWeek.SATURDAY, 19 * 60, 20 * 60 + 30))
        // A day with no declared availability -> no warning (user simply hasn't declared any):
        assertFalse(AvailabilityMath.outsideAvailability(a, DayOfWeek.SUNDAY, 9 * 60, 10 * 60))
    }

    @Test
    fun freeHoursNotBusy_removesScheduledHours() {
        val a = avail(DayOfWeek.MONDAY to 18, DayOfWeek.MONDAY to 19, DayOfWeek.MONDAY to 20)
        assertEquals(listOf(18, 20), AvailabilityMath.freeHoursNotBusy(a, DayOfWeek.MONDAY, busyHours = setOf(19)))
    }
}
