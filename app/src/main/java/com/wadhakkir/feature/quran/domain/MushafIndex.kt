package com.wadhakkir.feature.quran.domain

import org.json.JSONObject

/** One page image of the offline Mushaf package, with its published integrity data. */
data class MushafPage(
    val page: Int,
    /** Path relative to the package root, e.g. "pages/050.webp". */
    val file: String,
    val sha256: String,
    val bytes: Long,
    val width: Int,
    val height: Int,
    val firstSura: Int,
    val firstAya: Int,
)

/**
 * Parsed `manifest.json` of the 604-page Madinah Mushaf package (see tools/build_mushaf_package.py).
 * Navigation never guesses page boundaries: it only uses the published page/sura/juz index, and
 * [parse] rejects any manifest that is not a complete, consistent 604-page edition.
 */
data class MushafIndex(
    val edition: String,
    val titleAr: String,
    val pages: List<MushafPage>,
    /** suraStartPages[s - 1] = page where sura s begins. */
    val suraStartPages: List<Int>,
    /** juzStartPages[j - 1] = page where juz j begins. */
    val juzStartPages: List<Int>,
    val totalBytes: Long,
    val sourceSummary: String,
) {
    val pageCount: Int get() = pages.size

    fun pageForSura(sura: Int): Int = suraStartPages[(sura - 1).coerceIn(0, suraStartPages.lastIndex)]

    fun pageForJuz(juz: Int): Int = juzStartPages[(juz - 1).coerceIn(0, juzStartPages.lastIndex)]

    /** Sura shown at the top of [page]: the last sura that begins on or before it. */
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

        /** @throws IllegalArgumentException when the manifest is incomplete or inconsistent. */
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
            require(o.getInt("pageCount") == PAGE_COUNT && pages.size == PAGE_COUNT) { "not a 604-page edition" }
            require(pages.mapIndexed { i, p -> p.page == i + 1 }.all { it }) { "pages out of order" }
            require(pages.all { it.sha256.matches(SHA256) && it.bytes > 0 && it.file == "pages/%03d.webp".format(it.page) }) {
                "invalid page entry"
            }
            require(sura.size == SURA_COUNT && juz.size == JUZ_COUNT) { "incomplete navigation index" }
            require(sura.first() == 1 && juz.first() == 1) { "index must start on page 1" }
            require(sura.zipWithNext().all { (a, b) -> a <= b } && juz.zipWithNext().all { (a, b) -> a < b }) { "index not ordered" }
            require(sura.last() <= PAGE_COUNT && juz.last() <= PAGE_COUNT) { "index beyond the last page" }
            val source = o.optJSONObject("source")
            return MushafIndex(
                edition = o.getString("edition"),
                titleAr = o.optString("titleAr"),
                pages = pages,
                suraStartPages = sura,
                juzStartPages = juz,
                totalBytes = o.optLong("totalBytes", pages.sumOf { it.bytes }),
                sourceSummary = source?.optString("publisher").orEmpty(),
            )
        }

        private val SHA256 = Regex("^[0-9a-f]{64}$")
    }
}
