package com.wadhakkir.feature.quran.domain

/** One ayah as the reader shows it. [text] is the stored Uthmani text, never edited. */
data class ReadingAyah(val sura: Int, val ayah: Int, val text: String)

/** The ayat of one sura that fall on one Madinah page. */
data class ReadingPage(val page: Int, val ayat: List<ReadingAyah>)

/**
 * Display rules of the text reader. Pure, so they are unit-tested. The Quran file has the basmala only where it is an ayah,
 * at the start of al-Fatiha. The other suras, except at-Tawbah, show it once as a line of its own above ayah 1.
 */
object QuranReading {
    /** Whether [sura] has the basmala as a line above its first ayah. */
    fun hasBasmalaLine(sura: Int): Boolean = sura != 1 && sura != 9

    /** The ayat of one sura grouped by Madinah page. Every ayah appears exactly once, in order. */
    fun pages(sura: Int, ayat: List<ReadingAyah>, index: MadinahPageIndex): List<ReadingPage> =
        ayat.sortedBy { it.ayah }.groupBy { index.pageForAyah(sura, it.ayah) ?: 0 }.toSortedMap().map { (page, list) -> ReadingPage(page, list) }
}
