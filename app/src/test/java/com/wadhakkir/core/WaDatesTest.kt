package com.wadhakkir.core

import com.wadhakkir.core.time.WaDates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class WaDatesTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val ny = ZoneId.of("America/New_York")

    private fun ms(y: Int, m: Int, d: Int, h: Int, zone: ZoneId) =
        LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun startOfDay_isLocalMidnight() {
        val noon = ms(2026, 3, 10, 12, cairo)
        val start = WaDates.startOfDayMs(noon, cairo)
        assertEquals(ms(2026, 3, 10, 0, cairo), start)
    }

    @Test
    fun daysBetween_countsCalendarDays_acrossDst() {
        // US DST starts 2026-03-08; the day is 23h long but still one calendar day.
        val before = ms(2026, 3, 7, 22, ny)
        val after = ms(2026, 3, 9, 1, ny)
        assertEquals(2L, WaDates.daysBetween(before, after, ny))
    }

    @Test
    fun datePickerBridge_roundTripsTheSameCalendarDay() {
        val pickerUtc = LocalDate.of(2026, 7, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        for (zone in listOf(cairo, ny, ZoneId.of("Asia/Tokyo"))) {
            val local = WaDates.pickerUtcToLocalStartMs(pickerUtc, zone)
            assertEquals(LocalDate.of(2026, 7, 1), WaDates.localDate(local, zone)) // no off-by-one
            assertEquals(pickerUtc, WaDates.localStartToPickerUtcMs(local, zone))
        }
    }

    @Test
    fun sameDay() {
        assertTrue(WaDates.isSameDay(ms(2026, 1, 1, 1, cairo), ms(2026, 1, 1, 23, cairo), cairo))
        assertFalse(WaDates.isSameDay(ms(2026, 1, 1, 23, cairo), ms(2026, 1, 2, 1, cairo), cairo))
    }

    @Test
    fun relativeLabels_areNeutral() {
        val now = ms(2026, 5, 10, 9, cairo)
        assertEquals("اليوم", WaDates.relativeDayLabel(ms(2026, 5, 10, 20, cairo), now, cairo))
        assertEquals("غدًا", WaDates.relativeDayLabel(ms(2026, 5, 11, 8, cairo), now, cairo))
        assertEquals("أمس", WaDates.relativeDayLabel(ms(2026, 5, 9, 8, cairo), now, cairo))
        assertEquals("بعد يومين", WaDates.relativeDayLabel(ms(2026, 5, 12, 8, cairo), now, cairo))
        assertEquals("بعد ${WaDates.formatNumber(5)} أيام", WaDates.relativeDayLabel(ms(2026, 5, 15, 8, cairo), now, cairo))
        assertEquals("منذ ${WaDates.formatNumber(12)} يومًا", WaDates.relativeDayLabel(ms(2026, 4, 28, 8, cairo), now, cairo))
    }

    @Test
    fun epochDay_pickerBridge_roundTrips() {
        val day = LocalDate.of(2026, 3, 8).toEpochDay() // a US DST-change day
        assertEquals(day, WaDates.pickerUtcMsToEpochDay(WaDates.epochDayToPickerUtcMs(day)))
    }

    @Test
    fun relativeEpochDayLabels() {
        assertEquals("اليوم", WaDates.relativeEpochDayLabel(100, 100))
        assertEquals("غدًا", WaDates.relativeEpochDayLabel(101, 100))
        assertEquals("بعد يومين", WaDates.relativeEpochDayLabel(102, 100))
        assertEquals("أمس", WaDates.relativeEpochDayLabel(99, 100))
        assertEquals("منذ يومين", WaDates.relativeEpochDayLabel(98, 100))
    }
}
