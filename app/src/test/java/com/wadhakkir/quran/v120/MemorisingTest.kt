package com.wadhakkir.quran.v120

import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.domain.QuranQuotes
import com.wadhakkir.feature.quran.memorise.HiddenPage
import com.wadhakkir.feature.quran.memorise.QuizKind
import com.wadhakkir.feature.quran.memorise.QuizMaker
import com.wadhakkir.feature.quran.memorise.RevealBy
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import java.io.File
import kotlin.random.Random
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemorisingTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val quran = QuranFile.parse(File(assets, QuranFile.ASSET).readText())
    private val names = JSONArray(File(assets, "quran/surahs.json").readText()).let { a -> List(a.length()) { a.getJSONObject(it).getString("name") } }

    @Test
    fun wordsComeBackInTheirOrder() {
        val words = MushafLayout(quran, File(assets, MushafLayout.ASSET).readText()).page(604).words
        var page = HiddenPage(words)
        assertTrue(words.all(page::hides))
        page = page.next()
        assertFalse(page.hides(words[0]))
        assertTrue(page.hides(words[1]))
        assertEquals(page.copy(shown = 0), page.back())
        var ayat = HiddenPage(words, RevealBy.AYAH)
        var steps = 0
        while (!ayat.allShown) { ayat = ayat.next(); steps++ }
        assertEquals("the ayat of 112, 113 and 114", 4 + 5 + 6, steps)
        assertEquals(words.size - words.count { it.surah == 114 && it.ayah == 6 }, ayat.back().shown)
    }

    @Test
    fun everyAnswerIsWhatTheTextHasAndNoChoiceRepeatsIt() {
        val maker = QuizMaker(quran, names)
        for (seed in 0 until 40) {
            val from = 1 + seed * 2
            val quiz = maker.make(from to 1, from + 20 to quran[from + 19].size, 10, Random(seed))
            assertEquals("seed $seed", 10, quiz.size)
            for (q in quiz) {
                assertEquals(QuizMaker.CHOICES, q.choices.map(QuranQuotes::soft).distinct().size)
                val ayah = quran[q.surah - 1][q.ayah - 1]
                when (q.kind) {
                    QuizKind.COMPLETE -> assertEquals(ayah, q.shown + " " + q.choices[q.answer])
                    QuizKind.NEXT -> assertEquals(quran[q.surah - 1][q.ayah], q.choices[q.answer])
                    QuizKind.SURAH -> { assertEquals(ayah, q.shown); assertEquals(names[q.surah - 1], q.choices[q.answer]) }
                }
            }
        }
    }

    @Test
    fun aRepeatedAyahIsNeverAskedAbout() {
        val maker = QuizMaker(quran, names)
        for (seed in 0 until 10) for (q in maker.make(55 to 1, 55 to 78, 30, Random(seed))) if (q.kind != QuizKind.COMPLETE) {
            assertEquals(1, quran.flatten().count { QuranQuotes.soft(it) == QuranQuotes.soft(q.shown) })
        }
    }
}
