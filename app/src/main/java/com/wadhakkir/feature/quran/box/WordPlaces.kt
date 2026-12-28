package com.wadhakkir.feature.quran.box

import android.content.Context
import com.wadhakkir.core.text.AyahText
import com.wadhakkir.feature.quran.find.QuranRoots
import com.wadhakkir.feature.quran.find.WordPlace
import com.wadhakkir.feature.quran.mushaf.MushafBook
import com.wadhakkir.feature.quran.mushaf.MushafChoice
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** «مرات تكرارها»: the places of the root (Quranic Arabic Corpus), and how often the same written word stands in our own text. */
data class Occurrences(val root: String?, val places: List<WordPlace>, val word: String, val same: Int)

object WordPlaces {
    suspend fun of(context: Context, book: MushafBook, at: MushafChoice): Occurrences? {
        val number = at.word ?: return null
        val word = book.layout.word(at.surah, at.ayah, number) ?: return null
        val roots = QuranRoots.open(context)
        return withContext(Dispatchers.Default) {
            val root = roots.rootOf(WordPlace(at.surah, at.ayah, number))
            Occurrences(root, root?.let(roots::placesOf).orEmpty(), word, sameWord(book.quran, word))
        }
    }

    /** The words with the same letters; pause signs and vowel marks do not count. */
    fun sameWord(quran: List<List<String>>, word: String): Int {
        val letters = AyahText.letters(word)
        return quran.sumOf { ayat -> ayat.sumOf { text -> MushafLayout.wordsOf(text).count { AyahText.letters(it) == letters } } }
    }
}
