package com.wadhakkir.feature.quran.domain

/** One ayah as the reader shows it. [text] is the stored Uthmani text, never edited. */
data class ReadingAyah(val sura: Int, val ayah: Int, val text: String)

/** The ayat of one sura that fall on one Madinah page. */
data class ReadingPage(val page: Int, val ayat: List<ReadingAyah>)

/**
 * Display rules of the text reader. Pure, so they are unit-tested.
 *
 * The bundled Uthmani text (Tanzil, via Al Quran Cloud `quran-uthmani`) carries the basmala at the start
 * of ayah 1 of every sura except al-Fatiha (where the basmala IS ayah 1) and at-Tawbah (no basmala).
 * In the Hafs counting the basmala is not part of those ayat, so the reader shows it once, as the sura
 * heading line, and ayah 1 without it. Nothing else is touched, and the stored text is unchanged; the
 * heading uses the dataset's own basmala string, never a re-typed copy.
 */
object QuranReading {
    // Basmala at the very start of ayah 1, exactly as the dataset writes it (incl. its "بِّسْمِ" variant).
    private val LEADING_BASMALA = Regex("^\u0628(?:\u0650\u0651?|\u0651\u0650)\u0633\u0652\u0645\u0650 \u0671\u0644\u0644\u0651\u064E\u0647\u0650 \u0671\u0644\u0631\u0651\u064E\u062D\u0652\u0645\u064E\u0670\u0646\u0650 \u0671\u0644\u0631\u0651\u064E\u062D\u0650\u064A\u0645\u0650\\s+")

    /** The basmala heading of a sura and ayah 1's text without it. Heading is null for suras 1 and 9. */
    fun splitBasmala(sura: Int, ayah1Text: String): Pair<String?, String> {
        if (sura == 1 || sura == 9) return null to ayah1Text
        val m = LEADING_BASMALA.find(ayah1Text) ?: return null to ayah1Text
        return m.value.trimEnd() to ayah1Text.substring(m.range.last + 1)
    }

    /**
     * The ayat of one sura ready to display: ayah 1 without the leading basmala (returned separately),
     * grouped by Madinah page. Every ayah appears exactly once, in order.
     */
    fun layout(sura: Int, ayat: List<ReadingAyah>, index: MadinahPageIndex): Pair<String?, List<ReadingPage>> {
        val ordered = ayat.sortedBy { it.ayah }
        var basmala: String? = null
        val shown = ordered.map { a ->
            if (a.ayah == 1) {
                val (heading, body) = splitBasmala(sura, a.text)
                basmala = heading
                a.copy(text = body)
            } else {
                a
            }
        }
        val pages = shown.groupBy { index.pageForAyah(sura, it.ayah) ?: 0 }
            .toSortedMap()
            .map { (page, list) -> ReadingPage(page, list) }
        return basmala to pages
    }
}
