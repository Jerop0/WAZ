package com.wadhakkir.feature.quran.domain

import com.wadhakkir.feature.quran.data.QuranAyahEntity

/** A coherent Quran passage for a reminder: whole ayat only, never cut mid-ayah. */
data class QuranPassage(
    val surah: Int,
    val startAyah: Int,
    val endAyah: Int,
    val text: String,
    val surahNameAr: String,
)

/**
 * Builds a coherent reminder passage around a preferred ayah. Rules (from the product spec):
 *  - never cut an ayah in the middle — passages are whole ayat only;
 *  - aim for about [MAX_WORDS] Arabic words or fewer by adding adjacent complete ayat for context;
 *  - if the single preferred ayah already exceeds the limit, show that complete ayah alone.
 * Pure and JVM-tested; it only arranges text it is given and never alters Quran wording.
 */
object QuranPassageAssembler {
    const val MAX_WORDS = 100

    private fun words(s: String): Int = s.trim().split(WHITESPACE).count { it.isNotBlank() }
    private val WHITESPACE = Regex("\\s+")

    fun assemble(surahAyat: List<QuranAyahEntity>, surahNameAr: String, focusAyah: Int): QuranPassage? {
        if (surahAyat.isEmpty()) return null
        val sorted = surahAyat.sortedBy { it.ayah }
        var lo = sorted.indexOfFirst { it.ayah == focusAyah }
        if (lo < 0) return null
        var hi = lo
        var total = words(sorted[lo].textAr)

        // Grow by whole ayat, alternating forward (continuation) then backward (lead-in), while
        // staying within the word budget. A single over-long ayah is returned whole.
        var addForward = true
        while (total < MAX_WORDS) {
            val canForward = hi + 1 <= sorted.lastIndex
            val canBackward = lo - 1 >= 0
            if (!canForward && !canBackward) break
            val goForward = when {
                addForward && canForward -> true
                !canForward -> false
                !canBackward -> true
                else -> false
            }
            val idx = if (goForward) hi + 1 else lo - 1
            val w = words(sorted[idx].textAr)
            if (total + w > MAX_WORDS) break
            total += w
            if (goForward) hi = idx else lo = idx
            addForward = !addForward
        }

        val slice = sorted.subList(lo, hi + 1)
        val text = slice.joinToString(" ") { "${it.textAr} ﴿${arabicNumber(it.ayah)}﴾" }
        return QuranPassage(
            surah = sorted[lo].surah,
            startAyah = slice.first().ayah,
            endAyah = slice.last().ayah,
            text = text,
            surahNameAr = surahNameAr,
        )
    }

    /** Western digits → Arabic-Indic, for the verse-end markers in notification text. */
    private fun arabicNumber(n: Int): String =
        n.toString().map { c -> if (c in '0'..'9') ('٠' + (c - '0')) else c }.joinToString("")
}
