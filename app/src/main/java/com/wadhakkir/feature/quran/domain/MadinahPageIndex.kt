package com.wadhakkir.feature.quran.domain

import org.json.JSONObject

/**
 * Madinah Mushaf page references (604 pages, Hafs) for the text reader: the first ayah printed on every
 * page, plus sura and juz start pages. Bundled as `assets/quran/madinah_page_index.json` (about 6 KB).
 *
 * The index was derived from and verified against the official KFGQPC page images (verse markers and
 * sura banners, all 6236 ayat; juz margin ornaments), see docs/MUSHAF_VERIFICATION.md. It is used for
 * page numbers and page/juz navigation only; the page images themselves are not shipped.
 */
class MadinahPageIndex private constructor(
    /** pageFirstAyah[p - 1] = (sura, ayah) that page p begins with. */
    private val pageFirst: List<Pair<Int, Int>>,
    val suraStartPages: List<Int>,
    val juzStartPages: List<Int>,
    val suraAyahCounts: List<Int>,
) {
    val pageCount: Int get() = pageFirst.size

    /** Page holding sura:ayah, or null when the reference does not exist. */
    fun pageForAyah(sura: Int, ayah: Int): Int? {
        if (sura !in 1..SURA_COUNT || ayah < 1 || ayah > suraAyahCounts[sura - 1]) return null
        // Binary search for the last page whose first ayah is <= sura:ayah.
        var lo = 0
        var hi = pageFirst.lastIndex
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (compare(pageFirst[mid], sura, ayah) <= 0) lo = mid else hi = mid - 1
        }
        return lo + 1
    }

    /** First ayah printed on [page]. */
    fun firstAyahOf(page: Int): Pair<Int, Int> = pageFirst[page.coerceIn(1, pageCount) - 1]

    fun pageForSura(sura: Int): Int = suraStartPages[(sura - 1).coerceIn(0, SURA_COUNT - 1)]

    fun pageForJuz(juz: Int): Int = juzStartPages[(juz - 1).coerceIn(0, JUZ_COUNT - 1)]

    /** First ayah of juz [juz], as printed at its start page (juz may begin mid-page; this is the page start). */
    fun juzForPage(page: Int): Int {
        val p = page.coerceIn(1, pageCount)
        var juz = 1
        for (i in juzStartPages.indices) if (juzStartPages[i] <= p) juz = i + 1 else break
        return juz
    }

    private fun compare(a: Pair<Int, Int>, sura: Int, ayah: Int): Int =
        if (a.first != sura) a.first.compareTo(sura) else a.second.compareTo(ayah)

    companion object {
        const val ASSET_PATH = "quran/madinah_page_index.json"
        const val PAGE_COUNT = 604
        const val SURA_COUNT = 114
        const val JUZ_COUNT = 30
        const val AYAH_COUNT = 6236

        /** @throws IllegalArgumentException (or org.json.JSONException) for an incomplete or inconsistent index. */
        fun parse(json: String): MadinahPageIndex {
            val o = JSONObject(json)
            val arr = o.getJSONArray("pageFirstAyah")
            val pages = (0 until arr.length()).map { i -> arr.getJSONArray(i).let { it.getInt(0) to it.getInt(1) } }
            fun ints(name: String) = o.getJSONArray(name).let { a -> (0 until a.length()).map { a.getInt(it) } }
            val sura = ints("suraStartPages")
            val juz = ints("juzStartPages")
            val counts = ints("suraAyahCounts")
            require(pages.size == PAGE_COUNT) { "not a 604-page index" }
            require(counts.size == SURA_COUNT && counts.sum() == AYAH_COUNT) { "ayah counts do not total 6236" }
            require(sura.size == SURA_COUNT && juz.size == JUZ_COUNT) { "incomplete sura/juz starts" }
            require(pages.first() == (1 to 1)) { "page 1 must start at 1:1" }
            require(pages.zipWithNext().all { (a, b) -> b.first > a.first || (b.first == a.first && b.second > a.second) }) {
                "page starts not increasing"
            }
            require(pages.all { (s, a) -> s in 1..SURA_COUNT && a in 1..counts[s - 1] }) { "page start out of range" }
            require(juz.zipWithNext().all { (a, b) -> a < b } && juz.first() == 1 && juz.last() <= PAGE_COUNT) { "juz starts invalid" }
            val index = MadinahPageIndex(pages, sura, juz, counts)
            require((1..SURA_COUNT).all { s -> index.pageForAyah(s, 1) == sura[s - 1] }) { "sura starts disagree with page starts" }
            return index
        }
    }
}
