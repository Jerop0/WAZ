package com.wadhakkir.adhkar

import com.wadhakkir.feature.adhkar.domain.Tasbih
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The counter: one press is one, a round ends at its number and the count goes on, and nothing is lost when it is kept and read again. */
class TasbihTest {
    private fun Tasbih.times(n: Int) = (1..n).fold(this) { t, _ -> t.counted() }

    @Test
    fun aRoundIsFullAtItsNumberAndTheCountGoesOn() {
        val t = Tasbih(target = 33)
        assertEquals(listOf(0, 0, 1), listOf(t.count, t.inRound, t.round))
        assertFalse(t.isRoundFull)
        assertTrue(t.times(33).run { isRoundFull && inRound == 33 && round == 1 })
        assertTrue(t.times(34).run { !isRoundFull && inRound == 1 && round == 2 && count == 34 })
        assertEquals("only the end of a round is felt", listOf(33, 66), (1..70).filter { t.times(it).isRoundFull })
        assertTrue("without a number there are no rounds", t.copy(target = 0).times(500).run { count == 500 && !isRoundFull && inRound == 0 })
    }

    @Test
    fun onePressIsTakenBackAndNeverBelowZero() {
        assertEquals(4, Tasbih().times(5).takenBack().count)
        assertEquals(0, Tasbih().takenBack().count)
        assertEquals(0, Tasbih().times(40).cleared().count)
    }

    @Test
    fun everyDhikrHasItsOwnNumber() {
        val praise = Tasbih().times(7).copy(name = "الحمد لله").times(3)
        assertEquals(3, praise.count)
        assertEquals(7, praise.copy(name = "سبحان الله").count)
        assertEquals("the other one stays", 7, praise.cleared().copy(name = "سبحان الله").count)
    }

    @Test
    fun whatWasCountedIsReadAgainAndADamagedTextBeginsAgain() {
        val t = Tasbih(target = 100).times(12).copy(name = "ذكر «لي»").times(2)
        assertEquals(t, Tasbih.parse(t.toJson()))
        for (raw in listOf(null, "", "{", "[]", """{"target":-5,"counts":{"سبحان الله":-3}}""")) assertEquals("$raw", Tasbih(), Tasbih.parse(raw))
    }

    @Test
    fun theUsersOwnAdhkarAreThereAndNoneStandsTwice() {
        // «استغفر الله» is how the game wrote it, in the lists of those who opened it.
        val names = Tasbih.names(listOf("استغفر الله", "سُبْحَانَ اللَّهِ", "رب اغفر لي"), "سُبْحَانَ اللَّهِ")
        assertEquals(Tasbih.NAMES.size + 1, names.size)
        assertEquals("سُبْحَانَ اللَّهِ", names.first())
        assertTrue("استغفر الله" in names && "أستغفر الله" !in names && names.last() == "رب اغفر لي")
        assertEquals("one that was deleted can still be seen and put back to zero", "حذفته", Tasbih.names(emptyList(), "حذفته").first())
    }
}
