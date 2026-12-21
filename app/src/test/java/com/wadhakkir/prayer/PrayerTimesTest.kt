package com.wadhakkir.prayer

import com.wadhakkir.feature.prayer.data.CalculationMethod
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PrayerTimesTest {
    @Test fun sunriseAndLastThirdAreSeparateFromTheFivePrayers() {
        val date = LocalDate.of(2026, 3, 20)
        val rise = PrayerTimes.sunrise(date, 30.04, 31.24, 2.0)
        assertTrue(rise != null && rise in 335..385)
        assertTrue(PrayerTimes.sunrise(LocalDate.of(2026, 6, 21), 89.0, 0.0, 0.0) == null)
        val night = PrayerTimes.night(date, java.time.ZoneOffset.UTC, 1080, 1170, 360)
        assertTrue(night?.lastThird == 120)
        assertTrue(PrayerTimes.night(date, java.time.ZoneOffset.UTC, 1080, 400, 360) == null)
    }

    @Test fun lastThirdUsesElapsedTimeAcrossSpringClockChange() {
        val night = PrayerTimes.night(LocalDate.of(2026, 3, 28), java.time.ZoneId.of("Europe/Berlin"), 1080, 1200, 360)
        // 11 elapsed hours. The clock skips 02:00, so 3h40 before dawn is 01:20.
        assertTrue(night?.lastThird == 80)
    }

    @Test
    fun `mecca times are ordered and within the day`() {
        val times = PrayerTimes.compute(
            date = LocalDate.of(2026, 6, 15),
            latitude = 21.4225, longitude = 39.8262, timezoneOffsetHours = 3.0,
            method = CalculationMethod.MAKKAH,
        )
        assertTrue(times.size == 5)
        val order = listOf(PrayerName.FAJR, PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA)
        val mins = order.map { times.getValue(it) }
        mins.forEach { assertTrue(it in 0 until 24 * 60) }
        for (i in 1 until mins.size) assertTrue("prayer $i must be after ${i - 1}", mins[i] > mins[i - 1])
    }

    @Test
    fun `cairo dhuhr is around local noon`() {
        val times = PrayerTimes.compute(
            date = LocalDate.of(2026, 3, 21),
            latitude = 30.0444, longitude = 31.2357, timezoneOffsetHours = 2.0,
            method = CalculationMethod.EGYPT,
        )
        val dhuhr = times.getValue(PrayerName.DHUHR)
        assertTrue("dhuhr near solar noon", dhuhr in (11 * 60)..(13 * 60))
    }
}
