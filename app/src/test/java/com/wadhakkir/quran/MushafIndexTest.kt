package com.wadhakkir.quran

import com.wadhakkir.feature.quran.domain.LegacyAyahRef
import com.wadhakkir.feature.quran.domain.LegacyPlacement
import com.wadhakkir.feature.quran.domain.MushafIndex
import com.wadhakkir.feature.quran.domain.MushafLegacyMapping
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The bundled, pinned index of the official KFGQPC Madinah Mushaf (Hafs, 1441 release). Expected values
 * were read off the official page images (see docs/MUSHAF_VERIFICATION.md), including pages where the
 * widely used Tanzil page index differs from this edition.
 */
class MushafIndexTest {
    private val json: String = listOf("src/main/assets/quran/mushaf_manifest.json", "app/src/main/assets/quran/mushaf_manifest.json")
        .map(::File).first { it.isFile }.readText()
    private val index = MushafIndex.parse(json)

    @Test
    fun bundledManifestIsTheVerifiedOfficialEdition() {
        assertEquals("kfgqpc-madinah-hafs-1441-v1", index.edition)
        assertEquals(604, index.pageCount)
        assertEquals("c2fa8d93a7c4f689b58eb32756e1ae56cd1b7ce4826f63e09723be8b092224fb", index.archiveSha256)
        assertEquals("https://qurancomplex.gov.sa/mushaf-printing", index.officialPage)
        assertTrue(index.pages.all { it.width == 1440 })
        assertEquals(index.pages.sumOf { it.bytes }, index.totalBytes)
        assertEquals(
            "C2FA8D93A7C4F689B58EB32756E1AE56CD1B7CE4826F63E09723BE8B092224FB",
            JSONObject(json).getJSONObject("source").getString("publishedSha256"),
        )
    }

    @Test
    fun suraStartsMatchTheOfficialPages() {
        val expected = mapOf(1 to 1, 2 to 2, 3 to 50, 9 to 187, 18 to 293, 23 to 342, 36 to 440, 67 to 562, 78 to 582, 114 to 604)
        expected.forEach { (sura, page) -> assertEquals("sura $sura", page, index.pageForSura(sura)) }
        assertEquals(23, index.suraForPage(342))
    }

    @Test
    fun juzStartsMatchTheMarginJuzOrnaments() {
        assertEquals(
            listOf(1, 22, 42, 62, 82, 102, 121, 142, 162, 182, 201, 222, 242, 262, 282, 302, 322, 342, 362, 382,
                402, 422, 442, 462, 482, 502, 522, 542, 562, 582),
            index.juzStartPages,
        )
        assertEquals(18, index.juzForPage(342))
        assertEquals(26, index.juzForPage(502))
    }

    @Test
    fun ayahToPageFollowsThisEditionNotTanzil() {
        assertEquals(342, index.pageForAyah(23, 1))
        assertEquals(342, index.pageForAyah(23, 17))
        assertEquals(343, index.pageForAyah(23, 18))
        assertEquals(121, index.pageForAyah(5, 78))   // Tanzil: 5:77 starts page 121; the official page starts at 5:78
        assertEquals(120, index.pageForAyah(5, 77))
        assertEquals(121, index.pageForAyah(5, 82))   // juz 7 begins mid-page 121
        assertEquals(598, index.pageForAyah(96, 13))  // Tanzil places 96:13 on page 597
        assertEquals(599, index.pageForAyah(98, 6))
        assertEquals(1, index.pageForAyah(1, 7))
        assertEquals(2, index.pageForAyah(2, 5))
        assertEquals(3, index.pageForAyah(2, 6))
        assertEquals(604, index.pageForAyah(114, 6))
    }

    @Test
    fun nonexistentReferencesAreNotGuessed() {
        assertNull(index.pageForAyah(2, 287))
        assertNull(index.pageForAyah(0, 1))
        assertNull(index.pageForAyah(115, 1))
        assertNull(index.pageForAyah(1, 0))
    }

    @Test
    fun legacyBookmarksArePlacedOnTheirVerifiedPageOrKeptUnmapped() {
        assertEquals(LegacyPlacement.OnPage(LegacyAyahRef(2, 255), 42), MushafLegacyMapping.place(LegacyAyahRef(2, 255), index))
        val bad = LegacyAyahRef(2, 400)
        assertEquals(LegacyPlacement.Unmapped(bad), MushafLegacyMapping.place(bad, index))
    }

    @Test
    fun legacyLastReadIsMigratedOnlyWhenTheMushafHasNoPositionYet() {
        assertEquals(342, MushafLegacyMapping.resumePage(null, 23, 5, index))
        assertNull(MushafLegacyMapping.resumePage(17, 23, 5, index)) // the Mushaf's own last page wins
        assertNull(MushafLegacyMapping.resumePage(null, 0, 0, index)) // nothing saved
        assertNull(MushafLegacyMapping.resumePage(null, 2, 999, index)) // invalid: not guessed
    }

    @Test(expected = IllegalArgumentException::class)
    fun aTruncatedManifestIsRejected() {
        val o = JSONObject(json)
        val pages = o.getJSONArray("pages")
        pages.remove(pages.length() - 1)
        o.put("pages", pages)
        MushafIndex.parse(o.toString())
    }

    @Test(expected = IllegalArgumentException::class)
    fun aShiftedSuraStartIsRejected() {
        val o = JSONObject(json)
        o.getJSONArray("suraStartPages").put(22, 341)
        MushafIndex.parse(o.toString())
    }
}
