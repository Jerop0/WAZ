package com.wadhakkir.quran

import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.mushaf.MushafFit
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import com.wadhakkir.feature.quran.mushaf.MushafPlanner
import com.wadhakkir.feature.quran.mushaf.MushafRow
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the words stand and which one is touched. The width of a word is stood in for by its letters. */
class MushafPlanTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val layout = MushafLayout(QuranFile.parse(File(assets, QuranFile.ASSET).readText()), File(assets, MushafLayout.ASSET).readText())

    /** Shares the known width of a row among its words by their letters, as the font does about. */
    private fun planner(page: Int): MushafPlanner {
        val width = HashMap<String, Float>()
        for (line in layout.page(page).lines) {
            val letters = line.words.sumOf { it.drawn.length }
            val room = line.width - MushafFit.SPACE * (line.words.size - 1)
            line.words.forEach { width[it.drawn] = room * it.drawn.length / letters }
        }
        return MushafPlanner { width.getValue(it) }
    }

    @Test
    fun noWordIsCutAndNoTwoTouchOnAnyPageAtThreeWidths() {
        for (width in listOf(320f, 392f, 560f)) for (p in 1..MushafLayout.PAGES) {
            val plan = planner(p).plan(layout.page(p), width, 700f, 40f)
            plan.words.groupBy { it.row }.values.forEach { row ->
                assertTrue("page $p", row.minOf { it.left } >= -0.1f && row.maxOf { it.right } <= width + 0.1f)
                row.zipWithNext().forEach { (a, b) -> assertTrue("page $p: ${a.word.text} ${b.word.text}", a.left - b.right >= (MushafFit.SPACE - 0.03f) * a.size) }
            }
            assertEquals(layout.page(p).words, plan.words.map { it.word })
        }
    }

    @Test
    fun aTouchFindsItsWordAndTheTitleHasNone() {
        val plan = planner(350).plan(layout.page(350), 368f, 690f, 40f)
        for (w in plan.words) {
            val row = plan.rows[w.row]
            assertEquals(w, plan.at((w.left + w.right) / 2, (row.top + row.bottom) / 2))
        }
        assertTrue(plan.rows.first().row is MushafRow.Title)
        assertNull(plan.at(180f, 10f))
    }

    @Test
    fun aRowIsNeverLowerThanFortyAndThePageThenScrolls() {
        val plan = planner(350).plan(layout.page(350), 368f, 300f, 40f)
        assertEquals(600f, plan.height, 0.1f)
        assertTrue(plan.rows.all { it.bottom - it.top >= 40f })
    }

    @Test
    fun insideTheFrameTheTitleIsAtTheTopAndTheRowsInTheMiddle() {
        for (p in 1..2) {
            val plan = planner(p).plan(layout.page(p), 300f, 532f, 32f, 52f)
            assertEquals(532f, plan.height, 0.1f)
            assertEquals(0f, plan.rows[0].top, 0.1f)
            assertEquals("as much above the rows as below", plan.rows[1].top - plan.rows[0].bottom, plan.height - plan.rows.last().bottom, 0.1f)
            assertTrue("${plan.pageSize}", plan.pageSize in 17f..25f)
            assertNull(plan.at(150f, (plan.rows[0].bottom + plan.rows[1].top) / 2))
        }
    }

    @Test
    fun theColourBehindAnAyahHasOnePartInEachOfItsRows() {
        val plan = planner(350).plan(layout.page(350), 368f, 690f, 40f)
        val marks = plan.marks { it.surah == 24 && it.ayah == 2 }
        assertEquals(3, marks.size)
        assertEquals(368f, marks.first().right, 0.1f)
    }
}
