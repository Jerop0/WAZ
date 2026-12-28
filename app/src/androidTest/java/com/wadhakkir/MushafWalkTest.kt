package com.wadhakkir

import android.content.Context
import android.graphics.Rect
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wadhakkir.feature.quran.mushaf.MushafBook
import com.wadhakkir.feature.quran.mushaf.MushafFit
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import com.wadhakkir.feature.quran.mushaf.MushafPlanner
import com.wadhakkir.feature.quran.mushaf.MushafRow
import com.wadhakkir.feature.quran.mushaf.MushafType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The whole Mushaf with the phone's own measure of the real font: all 604 pages at three widths. */
@RunWith(AndroidJUnit4::class)
class MushafWalkTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun noWordIsCutAndNoTwoTouchOnAnyPage() = runTest(timeout = kotlin.time.Duration.parse("5m")) {
        val book = MushafBook.open(context)
        val type = MushafType(ResourcesCompat.getFont(context, R.font.hafs_20)!!, ResourcesCompat.getFont(context, R.font.wazaker_naskh)!!)
        val problems = ArrayList<String>()
        var drawn = 0
        for (width in listOf(840f, 1032f, 1600f)) for (p in 1..MushafLayout.PAGES) {
            val page = book.layout.page(p)
            val plan = MushafPlanner(type::width).plan(page, width, 1700f, 105f)
            plan.words.groupBy { it.row }.values.forEach { row ->
                if (row.minOf { it.left } < -0.5f || row.maxOf { it.right } > width + 0.5f) problems += "$p at $width: a row is wider than the page"
                row.zipWithNext().forEach { (a, b) -> if (a.left - b.right < MushafFit.SPACE * 0.8f * a.size) problems += "$p at $width: «${a.word.text}» and «${b.word.text}» touch" }
            }
            drawn += plan.words.size
        }
        assertTrue("${problems.size}: ${problems.take(8)}", problems.isEmpty())
        assertEquals("every word at each width", 3 * book.quran.indices.sumOf { s -> book.quran[s].indices.sumOf { a -> book.layout.wordCount(s + 1, a + 1) } }, drawn)
    }

    @Test
    fun pageThreeHundredAndFiftyIsAsPrinted() = runTest {
        val lines = MushafBook.open(context).layout.page(350).rows.filterIsInstance<MushafRow.Line>()
        assertEquals(13, lines.size)
        assertEquals(1, lines.first().words.last().number)
        assertEquals(9, lines.last().words.first().number)
    }

    /** The joined letters of a word have ink of their own; the number adds one ring to it, never two. */
    @Test
    fun aNumberAddsOneRingToItsWord() = runTest {
        val book = MushafBook.open(context)
        val type = MushafType(ResourcesCompat.getFont(context, R.font.hafs_20)!!, ResourcesCompat.getFont(context, R.font.wazaker_naskh)!!)
        type.quran.textSize = 100f
        fun ring(n: Int) = Rect().also { r -> com.wadhakkir.core.text.AyahText.ring(n).let { type.quran.getTextBounds(it, 0, it.length, r) } }.width()
        val one = ring(3)
        for (n in listOf(18, 103, 110, 286)) assertTrue("$n: ${ring(n)} beside $one", ring(n) <= one * 1.15f)
        assertTrue(book.quran.isNotEmpty())
    }
}
