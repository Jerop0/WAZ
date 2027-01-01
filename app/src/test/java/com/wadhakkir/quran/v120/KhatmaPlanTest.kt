package com.wadhakkir.quran.v120

import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.quran.khatma.KhatmaKind
import com.wadhakkir.feature.quran.khatma.KhatmaPlan
import com.wadhakkir.feature.quran.khatma.KhatmaState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KhatmaPlanTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val index = MadinahPageIndex.parse(File(assets, MadinahPageIndex.ASSET_PATH).readText())

    /** Reads the whole plan, one part a day, and returns the days. */
    private fun days(kind: KhatmaKind, days: Int = 30): Int {
        var s = KhatmaPlan.choose(KhatmaState(), kind, days, 1, 1, 100, index)
        var day = 100L
        while (true) {
            s = KhatmaPlan.onDay(s, day, index)
            for (page in s.partFrom..s.partTo) {
                val r = KhatmaPlan.read(s, page, day, index)
                s = r.state
                assertEquals(page == s.partTo, r.partJustDone)
                if (r.khatmaJustDone) { assertEquals(604, page); assertEquals(1, s.finished); return (day - 99).toInt() }
            }
            day++
        }
    }

    /** Ayman pressed «اقرأ» without a plan and began at الرعد. */
    @Test
    fun theKhatmaWithoutAPlanHasItsOwnPlace() {
        var s = KhatmaState()
        assertEquals("it begins at الفاتحة", 1, s.nextPage)
        s = KhatmaPlan.read(s, 250, 100, index).state
        s = KhatmaPlan.read(s, 1, 100, index).state
        assertEquals("free reading moves nothing, not even at the next page", 1, s.nextPage)
        s = KhatmaPlan.read(s, 1, 100, index, inKhatma = true).state
        s = KhatmaPlan.read(s, 250, 101, index, inKhatma = true).state
        assertEquals("a jump inside it moves nothing", 2, s.nextPage)
        for (page in 2..604) s = KhatmaPlan.read(s, page, 102, index, inKhatma = true).state
        assertEquals(1 to 1, s.finished to s.nextPage)
        assertEquals("ختمتك الثانية", KhatmaPlan.nameAr(s.finished))
        s = KhatmaPlan.read(s, 1, 103, index, inKhatma = true).state
        assertEquals("the next one begins", 2, s.nextPage)
    }

    @Test
    fun everyPlanEndsOnItsDayAndReadsEveryPage() {
        assertEquals(30, days(KhatmaKind.THIRTY))
        assertEquals(7, days(KhatmaKind.SEVEN))
        for (n in listOf(2, 10, 29, 60, 240, 365)) assertEquals(n, days(KhatmaKind.DAYS, n))
    }

    @Test
    fun aMissedDayOnlyMovesThePlan() {
        var s = KhatmaPlan.choose(KhatmaState(), KhatmaKind.THIRTY, 30, 1, 1, 100, index)
        s = KhatmaPlan.read(s, 1, 100, index).state
        val later = KhatmaPlan.onDay(s, 107, index)
        assertEquals(2, later.partFrom)
        assertEquals(s.partTo, later.partTo)
    }

    @Test
    fun aPageElsewhereCountsOnceAndMovesNoPlan() {
        val s = KhatmaPlan.choose(KhatmaState(), KhatmaKind.THIRTY, 30, 1, 1, 100, index)
        val first = KhatmaPlan.read(s, 293, 100, index)
        assertTrue(first.counted)
        assertEquals(0, first.state.reached)
        assertFalse(KhatmaPlan.read(first.state, 293, 100, index).counted)
        assertTrue(KhatmaPlan.read(first.state, 293, 101, index).counted)
    }

    @Test
    fun goingOnAddsTheNextPartToTheSameDay() {
        var s = KhatmaPlan.choose(KhatmaState(), KhatmaKind.THIRTY, 30, 1, 1, 100, index)
        for (page in 1..s.partTo) s = KhatmaPlan.read(s, page, 100, index).state
        assertTrue(s.partDone)
        val more = KhatmaPlan.goOn(s, index)
        assertEquals(1, more.partFrom)
        assertEquals(index.pageForJuz(3) - 1, more.partTo)
        assertFalse(more.partDone)
    }

    @Test
    fun theSittingsShareThePartWithoutAGap() {
        for (n in 1..5) {
            val s = KhatmaPlan.choose(KhatmaState(), KhatmaKind.THIRTY, 30, n, 1, 100, index)
            val parts = KhatmaPlan.sittings(s)
            assertEquals(n, parts.size)
            assertEquals((s.partFrom..s.partTo).toList(), parts.flatten())
        }
    }

    @Test
    fun theReminderIsOffUntilChosenAndSilentWhenTheDayIsDone() {
        val s = KhatmaPlan.choose(KhatmaState(), KhatmaKind.DAYS, 300, 1, 1, 100, index).copy(reminderMinute = 1200)
        assertNull(KhatmaPlan.remindsAt(KhatmaState(), 100, 0))
        assertEquals(100L to 1200, KhatmaPlan.remindsAt(s, 100, 1100))
        assertEquals(101L to 1200, KhatmaPlan.remindsAt(s, 100, 1200))
        var done = s
        for (page in s.partFrom..s.partTo) done = KhatmaPlan.read(done, page, 100, index).state
        assertEquals(101L to 1200, KhatmaPlan.remindsAt(done, 100, 1100))
    }
}
