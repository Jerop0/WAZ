package com.wadhakkir.feature.quran.find

import android.content.Context

/** A word of the Quran by its place; [word] counts from 1 in its ayah, as [com.wadhakkir.feature.quran.mushaf.MushafLayout.wordsOf] does. */
data class WordPlace(val surah: Int, val ayah: Int, val word: Int)

/**
 * The roots of the words. The app has none: the only list we had was a corrected copy of the Quranic Arabic Corpus, whose terms
 * do not clearly allow a changed copy inside an app (progress/TASK-1.2.0.md). Without roots every line about them stays away.
 */
class QuranRoots private constructor() {
    fun rootOf(@Suppress("UNUSED_PARAMETER") place: WordPlace): String? = null
    fun placesOf(@Suppress("UNUSED_PARAMETER") root: String): List<WordPlace> = emptyList()

    companion object {
        private val none = QuranRoots()

        suspend fun open(@Suppress("UNUSED_PARAMETER") context: Context): QuranRoots = none

        fun countAr(root: String, n: Int, digits: (Long) -> String): String =
            "وردت مادة ($root) في " + when (n) { 1 -> "كلمة واحدة"; 2 -> "كلمتين"; else -> digits(n.toLong()) + if (n % 100 in 3..10) " كلمات" else " كلمة" }
    }
}
