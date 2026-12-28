package com.wadhakkir.quran.v120

import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.quran.domain.QuranQuotes
import com.wadhakkir.feature.quran.find.FoundAyah
import com.wadhakkir.feature.quran.find.QuranFinder
import com.wadhakkir.feature.quran.find.QuranQuarters
import com.wadhakkir.feature.quran.find.QuranRoots
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import com.wadhakkir.feature.quran.ui.JUZ_STARTS
import java.io.File
import java.util.zip.GZIPInputStream
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranFinderTest {
    private companion object {
        val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
        val quran = QuranFile.parse(File(assets, QuranFile.ASSET).readText())
        val index = MadinahPageIndex.parse(File(assets, MadinahPageIndex.ASSET_PATH).readText())
        val names = JSONArray(File(assets, "quran/surahs.json").readText()).let { a -> List(a.length()) { a.getJSONObject(it).getString("name") } }
        val roots = QuranRoots.parse(GZIPInputStream(File(assets, QuranRoots.ASSET).inputStream()).bufferedReader().use { it.readText() })
        val finder = QuranFinder(quran, names, QuranQuotes(quran), roots, index)
    }

    @Test
    fun everyJuzHasEightQuartersAndTheyBeginWhereTheIndexSays() {
        val quarters = QuranQuarters.of(quran)
        assertEquals(240, quarters.size)
        // Juz 4 begins on the page of 3:92, and its first sign stands at 3:93.
        JUZ_STARTS.forEachIndexed { i, start -> if (i != 3) assertEquals("juz ${i + 1}", start, quarters[i * 8].let { it.surah to it.ayah }) }
        assertEquals(3 to 93, quarters[24].let { it.surah to it.ayah })
        assertEquals(114, QuranQuarters.at(quarters, 114, 6).number / 240 * 114)
    }

    @Test
    fun everyPlaceOfARootIsAWordOfTheQuran() {
        assertEquals(1651, roots.count)
        var places = 0
        roots.all().forEach { (root, list) -> list.forEach { p ->
            assertTrue("$root $p", p.word in 1..MushafLayout.wordsOf(quran[p.surah - 1][p.ayah - 1]).size)
            places++
        } }
        assertEquals(50269, places)
        assertEquals(129, finder.find("نظر").rootWords)
        assertEquals("وردت مادة (نظر) في 129 كلمة", QuranRoots.countAr("نظر", 129) { "$it" })
    }

    @Test
    fun aPlaceIsFoundInEveryWayItIsWritten() {
        for (typed in listOf("٢:٢٥٥", "2:255", "2 255", "البقرة 255", "سورة البقرة، الآية ٢٥٥", "البقره آية ٢٥٥")) assertEquals(typed, 2 to 255, finder.find(typed).place)
        assertNull(finder.find("٢:٢٨٧").place)
        assertEquals(350, finder.find("صفحة ٣٥٠").page)
        finder.find("٥٠").let { assertEquals(50, it.page); assertEquals(listOf(50), it.surahs) }
        assertEquals(24, finder.find("النور").surahs.first())
    }

    @Test
    fun wordsAreFoundWithAndWithoutTashkeelAndAreNamed() {
        assertEquals(FoundAyah(1, 2, setOf(1)), finder.find("الحمد").ayat.first())
        assertEquals(FoundAyah(1, 2, setOf(1, 2)), finder.find("ٱلۡحَمۡدُ لِلَّهِ").ayat.first())
        assertTrue(finder.find("الصلاة").ayat.any { it.surah == 2 && it.ayah == 3 })
        for (found in finder.find("الصلاة").ayat) assertTrue("$found", found.words.isNotEmpty())
    }

    @Test
    fun arabicInEnglishLetters() {
        assertEquals(1 to 2, finder.find("alhamdu lillah").ayat.first().let { it.surah to it.ayah })
        assertTrue(finder.find("alhamd").ayat.any { it == FoundAyah(1, 2, setOf(1)) })
        assertEquals(1 to 1, finder.find("bismillah").ayat.first().let { it.surah to it.ayah })
        assertTrue(finder.find("ar-rahman").ayat.any { it.surah == 55 && it.ayah == 1 })
    }

    @Test
    fun theSameWordIsCountedFromOurOwnText() {
        val places = finder.sameWord(1, 4, 1)
        assertTrue(places.any { it.surah == 1 && it.ayah == 4 && it.word == 1 })
        places.forEach { p -> assertTrue(p.word in 1..MushafLayout.wordsOf(quran[p.surah - 1][p.ayah - 1]).size) }
    }
}
