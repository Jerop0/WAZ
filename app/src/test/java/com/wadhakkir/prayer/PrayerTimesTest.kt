package com.wadhakkir.prayer

import com.wadhakkir.feature.prayer.data.CalculationMethod
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PrayerTimesTest {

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
