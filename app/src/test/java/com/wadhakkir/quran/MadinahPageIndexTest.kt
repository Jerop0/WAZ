package com.wadhakkir.quran

import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.quran.ui.JUZ_STARTS
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * The bundled Madinah page index (verified against the official KFGQPC page images, see
 * docs/MUSHAF_VERIFICATION.md). Expected values were read off the official pages, including pages
 * where the widely used Tanzil page index differs from this edition.
 */
class MadinahPageIndexTest {
    private val json = listOf("src/main/assets", "app/src/main/assets").map { File(it, MadinahPageIndex.ASSET_PATH) }.first { it.isFile }.readText()
    private val index = MadinahPageIndex.parse(json)

    @Test
    fun ayahToPageFollowsTheVerifiedEdition() {
        assertEquals(604, index.pageCount)
        assertEquals(342, index.pageForAyah(23, 1))
        assertEquals(342, index.pageForAyah(23, 17))
        assertEquals(343, index.pageForAyah(23, 18))
        assertEquals(121, index.pageForAyah(5, 78))
        assertEquals(120, index.pageForAyah(5, 77))
        assertEquals(598, index.pageForAyah(96, 13))
        assertEquals(599, index.pageForAyah(98, 6))
        assertEquals(1, index.pageForAyah(1, 7))
        assertEquals(2, index.pageForAyah(2, 5))
        assertEquals(3, index.pageForAyah(2, 6))
        assertEquals(604, index.pageForAyah(114, 6))
    }

    @Test
    fun pageNavigationOpensAtThePagesFirstAyah() {
        assertEquals(23 to 1, index.firstAyahOf(342))
        assertEquals(96 to 13, index.firstAyahOf(598))
        assertEquals(1 to 1, index.firstAyahOf(1))
        for (p in 1..604) {
            val (s, a) = index.firstAyahOf(p)
            assertEquals("page $p", p, index.pageForAyah(s, a))
        }
    }

    @Test
    fun suraAndJuzStartsMatchTheOfficialPages() {
        mapOf(1 to 1, 2 to 2, 9 to 187, 18 to 293, 23 to 342, 36 to 440, 114 to 604).forEach { (s, p) ->
            assertEquals("sura $s", p, index.pageForSura(s))
        }
        assertEquals(18, index.juzForPage(342))
        assertEquals(30, JUZ_STARTS.size)
        // Every juz start ayah used by the reader lies on the verified juz start page (margin ornament).
        JUZ_STARTS.forEachIndexed { i, (s, a) -> assertEquals("juz ${i + 1}", index.pageForJuz(i + 1), index.pageForAyah(s, a)) }
    }

    @Test
    fun nonexistentReferencesAreNotGuessed() {
        assertNull(index.pageForAyah(2, 287))
        assertNull(index.pageForAyah(0, 1))
        assertNull(index.pageForAyah(115, 1))
        assertNull(index.pageForAyah(1, 0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun aShiftedSuraStartIsRejected() {
        val o = JSONObject(json)
        o.getJSONArray("suraStartPages").put(22, 341)
        MadinahPageIndex.parse(o.toString())
    }
}
