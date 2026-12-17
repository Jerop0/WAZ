package com.wadhakkir.today

import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.quran.data.DailyQuranDao
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import com.wadhakkir.feature.quran.data.DailyQuranRepository
import com.wadhakkir.feature.today.domain.TodayWorship
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class TodayWorshipTest {
    private val cairo = ZoneId.of("Africa/Cairo")
    private val times = mapOf(
        PrayerName.FAJR to 310, PrayerName.DHUHR to 715, PrayerName.ASR to 880, PrayerName.MAGHRIB to 1017, PrayerName.ISHA to 1100,
    )
    private fun at(h: Int, m: Int, day: Int = 17) = LocalDateTime.of(2026, 12, day, h, m).atZone(cairo).toInstant().toEpochMilli()

    @Test
    fun theNextPrayerComesFromTheConfiguredTimes() {
        val next = TodayWorship.upcoming(times, times, at(12, 0), cairo)!!
        assertEquals(PrayerName.ASR, next.prayer)
        assertEquals(880 - 720, next.minutesLeft)
        // At the prayer's own minute the card already points to the following one.
        assertEquals(PrayerName.MAGHRIB, TodayWorship.upcoming(times, times, at(14, 40), cairo)!!.prayer)
    }

    @Test
    fun afterIshaItIsTomorrowsFajr() {
        val next = TodayWorship.upcoming(times, times, at(23, 0), cairo)!!
        assertEquals(PrayerName.FAJR, next.prayer)
        assertTrue(next.tomorrow)
        assertEquals(60 + 310, next.minutesLeft)
        assertNull(TodayWorship.upcoming(times, emptyMap(), at(23, 0), cairo))
    }

    @Test
    fun withoutConfiguredTimesNothingIsGuessed() {
        assertNull(TodayWorship.upcoming(emptyMap(), emptyMap(), at(9, 0), cairo))
    }

    @Test
    fun remainingTimeReadsInHoursAndMinutes() {
        fun n(v: Long) = WaDates.formatNumber(v)
        assertEquals("متبقٍّ ${n(5)} د", TodayWorship.remainingAr(5))
        assertEquals("متبقٍّ ${n(2)} س", TodayWorship.remainingAr(120))
        assertEquals("متبقٍّ ${n(2)} س و${n(5)} د", TodayWorship.remainingAr(125))
    }

    @Test
    fun theAdhkarSectionFollowsTheUsersOwnPrayerTimes() {
        assertEquals("sleep", TodayWorship.sectionFor(300, 310, 880))
        assertEquals("morning", TodayWorship.sectionFor(310, 310, 880))
        assertEquals("evening", TodayWorship.sectionFor(880, 310, 880))
        assertEquals("sleep", TodayWorship.sectionFor(22 * 60, 310, 880))
        assertEquals("morning", TodayWorship.sectionFor(12 * 60, null, null))
    }

    @Test
    fun aDhikrCountsOnlyWhenItsFullCountWasTapped() {
        val p = TodayWorship.progress("morning", "أذكار الصباح", listOf(1, 3, 100), mapOf(0 to 1, 1 to 2))
        assertEquals(1 to 3, p.done to p.total)
        assertEquals(0, TodayWorship.progress("morning", "", listOf(1, 3), emptyMap()).done)
    }

    @Test
    fun theDailyChoiceIsStableForADayAndSafeWhenEmpty() {
        val items = listOf("a", "b", "c")
        assertEquals(TodayWorship.ofTheDay(items, 100), TodayWorship.ofTheDay(items, 100))
        assertEquals(items.toSet(), (0L..2L).map { TodayWorship.ofTheDay(items, it) }.toSet())
        assertNull(TodayWorship.ofTheDay(emptyList<String>(), 5))
    }

    private class FakeQuranDao : DailyQuranDao() {
        val rows = MutableStateFlow<Map<Long, DailyQuranEntity>>(emptyMap())
        private fun before(all: Map<Long, DailyQuranEntity>, day: Long) = all.keys.filter { it < day }.maxOrNull()?.let { all[it] }
        override fun observe(epochDay: Long): Flow<DailyQuranEntity?> = rows.map { it[epochDay] }
        override suspend fun get(epochDay: Long) = rows.value[epochDay]
        override fun observeLatestBefore(epochDay: Long): Flow<DailyQuranEntity?> = rows.map { before(it, epochDay) }
        override suspend fun latestBefore(epochDay: Long) = before(rows.value, epochDay)
        override suspend fun upsert(entity: DailyQuranEntity) { rows.value = rows.value + (entity.dateEpochDay to entity) }
    }

    @Test
    fun theUsersQuranTargetCarriesOverButProgressStartsAgain() = runTest {
        val repo = DailyQuranRepository(FakeQuranDao(), clock = { 0L })
        assertNull("no invented target", repo.observeToday(10).first())
        repo.setTargets(10, pages = 4, ayahs = 0)
        repo.addPages(10, 3)
        val next = repo.observeToday(11).first()!!
        assertEquals(4 to 0, next.targetPages to next.pagesRead)
        repo.addPages(11, 1)
        assertEquals(4 to 1, repo.observeToday(11).first()!!.let { it.targetPages to it.pagesRead })
        assertEquals(3, repo.observeToday(10).first()!!.pagesRead)
        // Removing the target is a choice too, and it also carries over.
        repo.setTargets(11, pages = 0, ayahs = 0)
        assertEquals(false, repo.observeToday(12).first()!!.hasTarget)
    }
}
