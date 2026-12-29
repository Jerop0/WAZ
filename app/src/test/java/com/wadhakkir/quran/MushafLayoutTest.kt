package com.wadhakkir.quran

import com.wadhakkir.core.text.AyahText
import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.quran.mushaf.MushafFit
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import com.wadhakkir.feature.quran.mushaf.MushafRow
import com.wadhakkir.feature.quran.mushaf.MushafSpread
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The 604 pages: every word of the Quran once and in order, and no row cut at any width. */
class MushafLayoutTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val quran = QuranFile.parse(File(assets, QuranFile.ASSET).readText())
    private val layout = MushafLayout(quran, File(assets, MushafLayout.ASSET).readText())
    private val pages by lazy { (1..MushafLayout.PAGES).map(layout::page) }

    @Test
    fun everyWordIsDrawnOnceAndInOrder() {
        val drawn = pages.flatMap { it.words }
        val expected = quran.flatMapIndexed { s, ayat -> ayat.flatMapIndexed { a, text -> MushafLayout.wordsOf(text).mapIndexed { w, t -> listOf(s + 1, a + 1, w + 1) to t } } }
        assertEquals(expected.size, drawn.size)
        expected.zip(drawn).forEach { (e, d) -> assertEquals(e, listOf(d.surah, d.ayah, d.word) to d.text) }
        assertEquals(quran.map { it.size }.sum(), drawn.count { it.number != null })
        assertEquals("nothing of the text is lost", quran.flatten().joinToString(" "), drawn.joinToString(" ") { it.text })
    }

    @Test
    fun thereAre8820RowsAndEveryPageHasItsFifteen() {
        assertEquals(8820, pages.sumOf { it.lines.size })
        pages.forEach { assertEquals("page ${it.number}", if (it.framed) 8 else 15, it.rows.size) }
        assertEquals((1..114).toList(), pages.flatMap { it.rows }.filterIsInstance<MushafRow.Title>().map { it.surah })
        // The basmala is an ayah in al-Fatiha, and at-Tawbah has none.
        assertEquals(112, pages.sumOf { p -> p.rows.count { it is MushafRow.Basmala } })
    }

    /** Turning the phone changed the count of pages before their number, and page 699 was asked for. */
    @Test
    fun aTurnedPhoneNeverAsksForAPageOutsideTheMushaf() {
        for (each in 1..2) {
            assertEquals((1..604 step each).toList(), (0 until MushafSpread.count(each)).map { MushafSpread.first(it, each) })
            for (p in 1..604) assertTrue(p - MushafSpread.first(MushafSpread.at(p, each), each) in 0 until each)
        }
        for (left in 0 until MushafSpread.count(1)) assertTrue(MushafSpread.first(left, 2) in 1..604)
    }

    @Test
    fun thePagesAreThoseOfOurIndex() {
        val index = MadinahPageIndex.parse(File(assets, MadinahPageIndex.ASSET_PATH).readText())
        pages.forEach { p -> p.words.first().let { assertEquals("page ${p.number}", index.firstAyahOf(p.number), it.surah to it.ayah) } }
    }

    @Test
    fun page350IsThePageOfThePrint() {
        val lines = pages[349].lines
        assertEquals(13, lines.size)
        assertTrue(lines.first().words.joinToString(" ") { it.drawn }.endsWith(AyahText.numbered("", 1)))
        assertEquals(9, lines.last().words.first().number)
    }

    @Test
    fun noRowIsCutAndNoTwoWordsTouchAtAnyWidth() {
        for (width in listOf(296f, 368f, 700f)) for (page in pages.filterNot { it.framed }) {
            val size = MushafFit.pageSize(page.lines, width)
            for (line in page.lines) {
                val fit = MushafFit.row(line, size, width)
                val natural = line.width * fit.size
                val whole = if (line.words.size < 2) natural else natural + (fit.gap - MushafFit.SPACE) * fit.size * (line.words.size - 1)
                assertTrue("page ${page.number}: $whole of $width", whole <= width + 0.05f)
                assertTrue("page ${page.number}: gap ${fit.gap}", line.words.size < 2 || fit.gap >= MushafFit.SPACE - 0.001f)
            }
        }
        for (page in pages.filter { it.framed }) assertTrue(page.lines.all { it.width * MushafFit.framedSize(page.lines, 280f) <= 280.05f })
    }

    @Test
    fun onlySixAyatSplitDifferentlyFromTheOlderText() {
        val file = listOf("../backend/data/quran_uthmani.json", "backend/data/quran_uthmani.json").map(::File).first { it.isFile }
        val older = org.json.JSONObject(file.readText())
        val letter = Regex("[\u0621-\u064A\u0671]")
        val different = (1..114).flatMap { s ->
            val old = older.getJSONArray(s.toString())
            (1..old.length()).mapNotNull { a ->
                val basmala = if (a == 1 && s != 1 && s != 9) 4 else 0
                val n = layout.wordCount(s, a) - (old.getString(a - 1).split(' ').count { letter.containsMatchIn(it) } - basmala)
                if (n == 0) null else "$s:$a" to n
            }
        }.toMap()
        assertEquals(mapOf("2:181" to 1, "8:6" to 1, "13:37" to 1, "15:7" to -1, "27:20" to -1, "36:22" to -1), different)
    }
}
