package com.wadhakkir.feature.quran.box

import com.wadhakkir.core.text.AyahText
import com.wadhakkir.feature.quran.mushaf.MushafBook
import com.wadhakkir.feature.quran.mushaf.MushafChoice
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** «مرات تكرارها»: where the same written word stands in our own text. */
data class Occurrences(val word: String, val places: List<MushafChoice>)

object WordPlaces {
    suspend fun of(book: MushafBook, at: MushafChoice): Occurrences? {
        val word = book.layout.word(at.surah, at.ayah, at.word ?: return null) ?: return null
        return withContext(Dispatchers.Default) { Occurrences(word, places(book.quran, word)) }
    }

    /** The words with the same letters; pause signs and vowel marks do not count. */
    fun places(quran: List<List<String>>, word: String): List<MushafChoice> {
        val letters = AyahText.letters(word)
        return quran.flatMapIndexed { s, ayat ->
            ayat.flatMapIndexed { a, text -> MushafLayout.wordsOf(text).mapIndexedNotNull { w, t -> if (AyahText.letters(t) == letters) MushafChoice(s + 1, a + 1, w + 1) else null } }
        }
    }
}
