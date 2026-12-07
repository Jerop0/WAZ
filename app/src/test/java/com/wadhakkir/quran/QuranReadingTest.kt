package com.wadhakkir.quran

import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.quran.domain.QuranReading
import com.wadhakkir.feature.quran.domain.ReadingAyah
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The text reader's display rules, run over the real bundled Quran text (114 suras, 6236 ayat). */
class QuranReadingTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val text = JSONObject(File(assets, "quran/quran_uthmani.json").readText())
    private val index = MadinahPageIndex.parse(File(assets, MadinahPageIndex.ASSET_PATH).readText())

    private fun ayat(sura: Int): List<ReadingAyah> {
        val arr = text.getJSONArray(sura.toString())
        return (0 until arr.length()).map { ReadingAyah(sura, it + 1, arr.getString(it)) }
    }

    @Test
    fun bundledTextIsCompleteAndMatchesTheMadinahAyahCounts() {
        assertEquals(6236, (1..114).sumOf { text.getJSONArray(it.toString()).length() })
        (1..114).forEach { assertEquals("sura $it", index.suraAyahCounts[it - 1], text.getJSONArray(it.toString()).length()) }
    }

    @Test
    fun everyAyahAppearsExactlyOnceInOrderAndOnItsMadinahPage() {
        for (s in 1..114) {
            val (_, pages) = QuranReading.layout(s, ayat(s), index)
            val shown = pages.flatMap { it.ayat.map { a -> a.ayah } }
            assertEquals("sura $s", (1..index.suraAyahCounts[s - 1]).toList(), shown)
            pages.forEach { p -> p.ayat.forEach { a -> assertEquals(p.page, index.pageForAyah(s, a.ayah)) } }
            assertEquals(pages.map { it.page }.sorted(), pages.map { it.page })
        }
    }

    @Test
    fun theBasmalaIsShownOnceForEverySuraExceptAlFatihaAndAtTawbah() {
        for (s in 1..114) {
            val raw = ayat(s)
            val (basmala, pages) = QuranReading.layout(s, raw, index)
            val first = pages.first().ayat.first().text
            when (s) {
                1 -> { assertNull(basmala); assertEquals(raw[0].text, first) } // the basmala IS 1:1
                9 -> { assertNull(basmala); assertEquals(raw[0].text, first) } // no basmala
                else -> {
                    assertNotNull("sura $s", basmala)
                    // Heading + ayah 1 together are exactly the stored ayah 1: nothing added or lost.
                    assertEquals(raw[0].text, basmala + " " + first)
                    assertFalse("basmala repeated in sura $s", first.contains(basmala!!))
                    assertTrue(first.isNotBlank())
                }
            }
        }
    }

    @Test
    fun onlyTheLeadingBasmalaOfAyahOneIsMoved() {
        // 27:30 contains the basmala inside the ayah: it is Quran text and stays.
        val (_, pages) = QuranReading.layout(27, ayat(27), index)
        val a30 = pages.flatMap { it.ayat }.first { it.ayah == 30 }
        assertEquals(ayat(27)[29].text, a30.text)
        assertTrue(QuranReading.splitBasmala(27, a30.text).first == null || a30.text.startsWith("بِسْمِ"))
        assertEquals(null to "نص", QuranReading.splitBasmala(2, "نص"))
    }

    @Test
    fun alMuminunStartsOnPage342WithOneBasmala() {
        val (basmala, pages) = QuranReading.layout(23, ayat(23), index)
        assertNotNull(basmala)
        assertEquals(342, pages.first().page)
        assertEquals(17, pages.first().ayat.size)
        assertTrue(pages.first().ayat.first().text.startsWith("قَدْ أَفْلَحَ"))
    }
}
