package com.wadhakkir.azkar

import com.wadhakkir.feature.azkar.data.AzkarJson
import com.wadhakkir.feature.azkar.domain.AdhkarReading
import com.wadhakkir.feature.azkar.domain.DhikrDisplay
import com.wadhakkir.feature.azkar.domain.DhikrPart
import com.wadhakkir.feature.quran.data.QuranFile
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One dhikr at a time: its counter, and its words without the signs of the printed book. */
class DhikrReadingTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val quran = QuranFile.parse(File(assets, QuranFile.ASSET).readText())
    private val passages = AzkarJson.parsePassages(File(assets, "adhkar/quran_refs.json").readText())
    private val items = listOf("adhkar/adhkar.json", "adhkar/hisn_full.json").flatMap { AzkarJson.parseSections(File(assets, it).readText()) }.flatMap { it.items }

    @Test
    fun theCounterGoesOnToWhatIsLeftAndEndsWhenAllIsDone() {
        val targets = listOf(1, 3, 1)
        assertEquals(1, AdhkarReading.start(targets, mapOf(0 to 1)))
        assertEquals(1, AdhkarReading.start(targets, mapOf(0 to 1, 1 to 2)))
        assertEquals(2, AdhkarReading.next(1, targets, mapOf(0 to 1, 1 to 3)))
        assertEquals("what was skipped comes back", 0, AdhkarReading.next(2, targets, mapOf(1 to 3, 2 to 1)))
        assertNull(AdhkarReading.next(2, targets, mapOf(0 to 1, 1 to 3, 2 to 1)))
        assertEquals(2, AdhkarReading.doneOf(targets, mapOf(0 to 1, 1 to 3)))
    }

    @Test
    fun noSignOfTheBookIsLeftAndNoWordIsLost() {
        val signs = Regex("\\(\\(|\\)\\)|\\*")
        for (item in items) {
            val shown = DhikrDisplay.parts(item.text, item.count, passages[item.ref].orEmpty()) { s, a -> quran.getOrNull(s - 1)?.getOrNull(a - 1) }
            assertTrue("${item.ref}", shown.isNotEmpty())
            for (p in shown.filterIsInstance<DhikrPart.Words>()) assertFalse("${item.ref}: ${p.text}", signs.containsMatchIn(p.text))
        }
    }

    @Test
    fun theNumberGoesOnlyWhenTheCounterSaysIt() {
        assertEquals("سُبْحَانَ اللهِ", DhikrDisplay.clean("((سُبْحَانَ اللهِ)) (مائة مرة)", 100))
        assertTrue(DhikrDisplay.clean("((سُبْحَانَ اللهِ)) (مائة مرة)", 1).contains("مائة مرة"))
    }

    @Test
    fun anAyahInsideADhikrComesFromTheQuranFile() {
        val known = quran.flatten()
        var seen = 0
        for (item in items) for (part in DhikrDisplay.parts(item.text, item.count, passages[item.ref].orEmpty()) { s, a -> quran.getOrNull(s - 1)?.getOrNull(a - 1) }) {
            if (part is DhikrPart.Ayat) part.rows.filter { it.first != null }.forEach { (_, text) ->
                assertTrue("${item.ref}: $text", known.any { it.endsWith(text) })
                seen++
            }
        }
        assertTrue("$seen", seen > 20)
    }
}
