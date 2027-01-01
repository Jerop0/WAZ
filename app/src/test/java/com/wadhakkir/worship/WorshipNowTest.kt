package com.wadhakkir.worship

import com.wadhakkir.feature.fasting.domain.FastingCalendar
import com.wadhakkir.feature.fasting.domain.HijriDay
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.today.domain.DayTime
import com.wadhakkir.feature.today.domain.WirdPart
import com.wadhakkir.feature.worship.domain.NextFast
import com.wadhakkir.feature.worship.domain.WorshipNow
import com.wadhakkir.feature.worship.domain.WorshipNow.Kind
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** «الآن» on «عبادتي»: one thing that fits the hour. */
class WorshipNowTest {
    private val cairo = mapOf(DayTime.FAJR to 321, DayTime.SUNRISE to 412, DayTime.DHUHR to 721, DayTime.ASR to 887, DayTime.MAGHRIB to 1025, DayTime.ISHA to 1109)
    private fun at(time: String, done: Set<WirdPart> = emptySet(), times: Map<DayTime, Int> = cairo) = time.split(':').let { (h, m) -> WorshipNow.of(h.toInt() * 60 + m.toInt(), times, done) }

    @Test
    fun eachHourHasItsOwn() {
        assertEquals(Kind.SLEEP, at("03:00").kind)
        assertEquals("from الفجر", Kind.MORNING, at("05:21").kind)
        assertEquals(Kind.MORNING, at("11:59").kind)
        assertEquals(WorshipNow(Kind.AFTER_PRAYER, PrayerName.DHUHR), at("12:10"))
        assertEquals(Kind.HADITH, at("13:30").kind)
        assertEquals("from العصر", Kind.EVENING, at("14:47").kind)
        assertEquals(WorshipNow(Kind.AFTER_PRAYER, PrayerName.MAGHRIB), at("17:05"))
        assertEquals(Kind.EVENING, at("18:00").kind)
        assertEquals(WorshipNow(Kind.AFTER_PRAYER, PrayerName.ISHA), at("18:30"))
        assertEquals(Kind.SLEEP, at("22:30").kind)
    }

    @Test
    fun whatWasDoneIsNotOfferedAgainAndWithoutACityNoPrayerIsNamed() {
        assertEquals(Kind.HADITH, at("09:00", setOf(WirdPart.MORNING)).kind)
        assertEquals("the evening is not done by the morning", Kind.EVENING, at("16:00", setOf(WirdPart.MORNING)).kind)
        for (time in listOf("06:00", "12:10", "13:30", "16:00", "18:05", "19:10", "21:00")) assertNull(at(time, times = emptyMap()).prayer)
        assertEquals(Kind.MORNING, at("09:00", times = emptyMap()).kind)
    }

    @Test
    fun theNextDayOfFastingIsNamedInAFewWords() {
        fun from(date: String, hijri: HijriDay) = (0L..NextFast.DAYS_AHEAD).map { d -> FastingCalendar.day(LocalDate.parse(date).plusDays(d), hijri.copy(day = hijri.day + d.toInt()), emptyList()) }
        // Wednesday 6 January 2027.
        assertEquals("الخميس غدًا", NextFast.words(from("2027-01-06", HijriDay(1448, 7, 1))))
        assertEquals("الخميس اليوم", NextFast.words(from("2027-01-07", HijriDay(1448, 7, 2))))
        assertEquals("الاثنين بعد ٣ أيام", NextFast.words(from("2027-01-08", HijriDay(1448, 7, 3))))
        assertEquals("the white days stand before the day of the week", "الأيام البيض غدًا", NextFast.words(from("2027-01-06", HijriDay(1448, 7, 12))))
        assertNull(NextFast.words(emptyList()))
    }
}
