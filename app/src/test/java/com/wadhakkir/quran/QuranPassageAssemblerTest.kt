package com.wadhakkir.quran

import com.wadhakkir.feature.quran.data.QuranAyahEntity
import com.wadhakkir.feature.quran.domain.QuranPassageAssembler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranPassageAssemblerTest {

    private fun ayah(surah: Int, n: Int, words: Int) =
        QuranAyahEntity(ref = "$surah:$n", surah = surah, ayah = n, textAr = List(words) { "ك" }.joinToString(" "))

    @Test fun `unknown focus ayah yields null`() {
        val ayat = listOf(ayah(1, 1, 3), ayah(1, 2, 3))
        assertNull(QuranPassageAssembler.assemble(ayat, "الفاتحة", focusAyah = 9))
    }

    @Test fun `a single over-long ayah is returned whole, never cut`() {
        val big = ayah(2, 255, 150) // exceeds MAX_WORDS
        val p = QuranPassageAssembler.assemble(listOf(big), "البقرة", focusAyah = 255)!!
        assertEquals(255, p.startAyah)
        assertEquals(255, p.endAyah)
        // the whole ayah text is present (count its 150 words inside the passage)
        assertTrue(p.text.count { it == 'ك' } == 150)
    }

    @Test fun `adds adjacent whole ayat for context within the word budget`() {
        val ayat = (1..20).map { ayah(100, it, 10) } // 10 words each
        val p = QuranPassageAssembler.assemble(ayat, "العاديات", focusAyah = 5)!!
        // never exceeds the ~100-word budget
        val totalWords = p.text.split(Regex("\\s+")).count { it == "ك" }
        assertTrue("passage words=$totalWords", totalWords <= QuranPassageAssembler.MAX_WORDS)
        // includes the focus ayah and expands around it
        assertTrue(p.startAyah <= 5 && p.endAyah >= 5)
        assertTrue(p.endAyah > p.startAyah)
    }

    @Test fun `passage stays within a surah and keeps verse markers`() {
        val ayat = (1..6).map { ayah(112, it, 8) }
        val p = QuranPassageAssembler.assemble(ayat, "الإخلاص", focusAyah = 2)!!
        assertEquals(112, p.surah)
        assertTrue(p.text.contains("﴿"))
    }
}
