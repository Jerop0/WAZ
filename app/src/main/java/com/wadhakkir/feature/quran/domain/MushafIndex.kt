package com.wadhakkir.feature.quran.domain

import org.json.JSONObject

/** One official page image of the offline Mushaf package, with its pinned integrity data. */
data class MushafPage(
    val page: Int,
    /** Path relative to the package root, e.g. "pages/050.webp". */
    val file: String,
    val sha256: String,
    val bytes: Long,
    val width: Int,
    val height: Int,
    /** First ayah printed on this page (every Madinah page begins at an ayah). */
    val firstSura: Int,
    val firstAya: Int,
)

/**
 * The verified manifest of the official 604-page Madinah Mushaf (KFGQPC, Hafs), bundled in the APK at
 * `assets/quran/mushaf_manifest.json` and pinned: downloaded pages must match its hashes.
 *
 * The page index (first ayah of every page, sura and juz start pages) was derived from the official
 * page images and verified (tools/verify_mushaf_package.py), so [pageForAyah] is an exact mapping for
 * this edition, not a guess. [parse] rejects anything that is not a complete, consistent 604-page index.
 */
data class MushafIndex(
    val edition: String,
    val titleAr: String,
    val attributionAr: String,
    val pages: List<MushafPage>,
    /** suraStartPages[s - 1] = page where sura s begins. */
    val suraStartPages: List<Int>,
    /** juzStartPages[j - 1] = page where juz j begins. */
    val juzStartPages: List<Int>,
    val suraAyahCounts: List<Int>,
    val totalBytes: Long,
    val officialPage: String,
    val archiveSha256: String,
) {
    val pageCount: Int get() = pages.size

    fun pageForSura(sura: Int): Int = suraStartPages[(sura - 1).coerceIn(0, suraStartPages.lastIndex)]

    fun pageForJuz(juz: Int): Int = juzStartPages[(juz - 1).coerceIn(0, juzStartPages.lastIndex)]

    /** Page holding sura:aya in this edition, or null when the reference does not exist. */
    fun pageForAyah(sura: Int, aya: Int): Int? {
        if (sura !in 1..SURA_COUNT || aya < 1 || aya > suraAyahCounts[sura - 1]) return null
        var result = 1
        for (p in pages) {
            if (p.firstSura < sura || (p.firstSura == sura && p.firstAya <= aya)) result = p.page else break
        }
        return result
    }

    /** Sura in effect at the top of [page]: the last sura that begins on or before it. */
    fun suraForPage(page: Int): Int {
        val p = page.coerceIn(1, PAGE_COUNT)
        var sura = 1
        for (i in suraStartPages.indices) if (suraStartPages[i] <= p) sura = i + 1 else break
        return sura
    }

    fun juzForPage(page: Int): Int {
        val p = page.coerceIn(1, PAGE_COUNT)
        var juz = 1
        for (i in juzStartPages.indices) if (juzStartPages[i] <= p) juz = i + 1 else break
        return juz
    }

    companion object {
        const val PAGE_COUNT = 604
        const val SURA_COUNT = 114
        const val JUZ_COUNT = 30
        const val AYAH_COUNT = 6236
        const val ASSET_PATH = "quran/mushaf_manifest.json"

        /** @throws IllegalArgumentException (or org.json.JSONException) when the manifest is not a complete index. */
        fun parse(json: String): MushafIndex {
            val o = JSONObject(json)
            val arr = o.getJSONArray("pages")
            val pages = (0 until arr.length()).map { i ->
                val p = arr.getJSONObject(i)
                MushafPage(
                    page = p.getInt("page"),
                    file = p.getString("file"),
                    sha256 = p.getString("sha256").lowercase(),
                    bytes = p.getLong("bytes"),
                    width = p.getInt("width"),
                    height = p.getInt("height"),
                    firstSura = p.getInt("firstSura"),
                    firstAya = p.getInt("firstAya"),
                )
            }
            val sura = o.getJSONArray("suraStartPages").let { a -> (0 until a.length()).map { a.getInt(it) } }
            val juz = o.getJSONArray("juzStartPages").let { a -> (0 until a.length()).map { a.getInt(it) } }
            val counts = o.getJSONArray("suraAyahCounts").let { a -> (0 until a.length()).map { a.getInt(it) } }
            require(o.getInt("pageCount") == PAGE_COUNT && pages.size == PAGE_COUNT) { "not a 604-page edition" }
            require(pages.mapIndexed { i, p -> p.page == i + 1 }.all { it }) { "pages out of order" }
            require(pages.all { it.sha256.matches(SHA256) && it.bytes > 0 && it.file == "pages/%03d.webp".format(it.page) }) {
                "invalid page entry"
            }
            require(counts.size == SURA_COUNT && counts.sum() == AYAH_COUNT) { "ayah counts do not total 6236" }
            require(sura.size == SURA_COUNT && juz.size == JUZ_COUNT) { "incomplete navigation index" }
            require(sura.first() == 1 && juz.first() == 1 && pages.first().let { it.firstSura == 1 && it.firstAya == 1 }) {
                "index must start on page 1"
            }
            require(sura.zipWithNext().all { (a, b) -> a <= b } && juz.zipWithNext().all { (a, b) -> a < b }) { "index not ordered" }
            require(sura.last() <= PAGE_COUNT && juz.last() <= PAGE_COUNT) { "index beyond the last page" }
            require(
                pages.zipWithNext().all { (a, b) ->
                    b.firstSura > a.firstSura || (b.firstSura == a.firstSura && b.firstAya > a.firstAya)
                },
            ) { "page first ayat not increasing" }
            require(pages.all { it.firstSura in 1..SURA_COUNT && it.firstAya in 1..counts[it.firstSura - 1] }) { "page ayah out of range" }
            // Each sura's start page must be the page holding its first ayah.
            require((1..SURA_COUNT).all { s -> pageOf(pages, s, 1) == sura[s - 1] }) { "sura starts disagree with page ayat" }
            val source = o.optJSONObject("source")
            return MushafIndex(
                edition = o.getString("edition"),
                titleAr = o.optString("titleAr"),
                attributionAr = o.optString("attributionAr"),
                pages = pages,
                suraStartPages = sura,
                juzStartPages = juz,
                suraAyahCounts = counts,
                totalBytes = o.optLong("totalBytes", pages.sumOf { it.bytes }),
                officialPage = source?.optString("officialPage").orEmpty(),
                archiveSha256 = source?.optString("archiveSha256").orEmpty(),
            )
        }

        private fun pageOf(pages: List<MushafPage>, sura: Int, aya: Int): Int {
            var result = 1
            for (p in pages) {
                if (p.firstSura < sura || (p.firstSura == sura && p.firstAya <= aya)) result = p.page else break
            }
            return result
        }

        private val SHA256 = Regex("^[0-9a-f]{64}$")
    }
}
