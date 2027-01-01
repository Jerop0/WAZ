package com.wadhakkir.feature.quran.box

import com.wadhakkir.feature.quran.mushaf.NoteAnswer
import com.wadhakkir.feature.quran.mushaf.QuranNote
import com.wadhakkir.feature.quran.mushaf.QuranNotes
import com.wadhakkir.feature.quran.mushaf.QuranWork

/**
 * Compares a word in ordinary spelling with the same word in the Uthmani one. No vowel mark, no hamza and no alif counts, also
 * not the small alif and the waw or ya that carries it. [close] leaves out every waw and ya as well and reads an open ta as a
 * closed one: it is asked only when [exact] finds nothing in the whole ayah, because it also joins words that differ.
 */
object WordKeys {
    private const val LETTER = "\u0621-\u063A\u0641-\u064A"
    private val CARRIES_ALIF = Regex("[\u0648\u0649][\u06DF-\u06E1\u064B-\u0652\u06EA]*\u0670(?=[^$LETTER]*[$LETTER])")
    private val NOT_LETTER = Regex("[^$LETTER]")
    private val HAMZA_OR_ALIF = Regex("[\u0621-\u0627]")
    private val WAW_OR_YA = Regex("[\u0648\u064A]")
    private val TWICE = Regex("(.)\\1+")

    private fun letters(word: String): String =
        HAMZA_OR_ALIF.replace(NOT_LETTER.replace(CARRIES_ALIF.replace(word, ""), "").replace('\u0629', '\u0647').replace('\u0649', '\u064A'), "")

    // «الليل» has two lams in ordinary spelling and one in ours.
    fun exact(word: String): String = letters(word).replace("\u0644\u0644", "\u0644")
    fun close(word: String): String = TWICE.replace(WAW_OR_YA.replace(letters(word), ""), "$1").replace('\u062A', '\u0647')

    /** «وَيَبۡصُۜطُ»: a small sin over the sad says that it is read with a sin, and ordinary spelling writes it so. */
    private val SAD_READ_AS_SIN = Regex("\u0635(?=[^$LETTER]*\u06DC)")
    private fun withSin(word: String): String = SAD_READ_AS_SIN.replace(word, "\u0633")

    fun same(a: String, b: String): Boolean = exact(a) == exact(b) || close(a) == close(b) || exact(withSin(a)) == exact(withSin(b))

    /** Where [phrase] stands in the words of an ayah, counted from 1. «يا أيها» is one word in the Mushaf, so spaces do not count. */
    fun places(phrase: String, words: List<String>): List<IntRange> = find(phrase, words, ::exact).ifEmpty { find(phrase, words, ::close) }.ifEmpty { find(phrase, words.map(::withSin), ::exact) }

    private fun find(phrase: String, words: List<String>, key: (String) -> String): List<IntRange> {
        val wanted = phrase.trim().split(WHITE).joinToString("", transform = key)
        if (wanted.isEmpty()) return emptyList()
        val keys = words.map(key)
        return keys.indices.mapNotNull { from ->
            var got = ""
            var to = from
            while (to < keys.size) {
                got += keys[to]
                if (got == wanted) return@mapNotNull from + 1..to + 1
                if (!wanted.startsWith(got)) return@mapNotNull null
                to++
            }
            null
        }
    }

    private val WHITE = Regex("\\s+")
}

/** One entry of «السراج»: a word or a phrase of the ayah, its meaning, and the words it is about. Without a place it was not found in the ayah. */
data class MeaningEntry(val phrase: String, val text: String, val places: List<IntRange>)

/** A text in the box with the name of its book. [phrase] stands in front when the entry is about more than the touched word. */
data class BookText(val text: String, val book: String, val phrase: String? = null)

/** What «المعنى» shows. Never the entry of a neighbour as if it were this word's. */
sealed interface WordMeaning {
    data object Loading : WordMeaning
    /** Nothing kept and no answer: the internet is needed once. */
    data object Offline : WordMeaning
    data object Empty : WordMeaning
    /** The meaning of this word, «معاني الكلمات» first and «السراج» below it. [incomplete]: the other book did not answer. */
    data class Own(val texts: List<BookText>, val incomplete: Boolean) : WordMeaning
    /** No book explains the word: the meaning of the whole ayah, and the words of it that have an entry. */
    data class OfAyah(val note: QuranNote, val others: List<MeaningEntry>) : WordMeaning
}

object WordMeanings {
    /** The entries «word: meaning» of one ayah. A line without a word goes on with the entry above it. */
    fun entries(text: String, words: List<String>): List<MeaningEntry> = buildList {
        for ((phrase, meaning) in QuranNotes.meanings(text)) when {
            phrase.isNotEmpty() -> add(MeaningEntry(phrase, meaning, WordKeys.places(phrase, words)))
            isEmpty() -> add(MeaningEntry("", meaning, emptyList()))
            else -> add(removeAt(lastIndex).let { it.copy(text = it.text + "\n" + meaning) })
        }
    }

    /** The entries about the word [number]. A word that stands twice with two entries has the one of the same turn; else all are shown. */
    fun about(entries: List<MeaningEntry>, number: Int): List<MeaningEntry> = entries.filter { e ->
        val turn = e.places.indexOfFirst { number in it }
        if (turn < 0) return@filter false
        val alike = entries.filter { it.places == e.places }
        alike.size == 1 || alike.size != e.places.size || alike.indexOfFirst { it === e } == turn
    }

    /** [answers] by the name of the book; [on] the books that the dashboard shows, null when that is not known. */
    fun of(answers: Map<String, NoteAnswer>, on: Set<String>?, words: List<String>, number: Int): WordMeaning {
        fun answer(work: QuranWork): NoteAnswer? = if (on == null || work.id in on) answers[work.id] else NoteAnswer.Nothing
        val book = answer(QuranWork.MEANING)
        val all = answer(QuranWork.MAANI)
        val entries = (book as? NoteAnswer.Found)?.let { entries(it.note.text, words) }.orEmpty()
        val texts = listOfNotNull((all as? NoteAnswer.Found)?.note?.takeIf { it.text.isNotBlank() }?.let { BookText(it.text, it.book) }) +
            about(entries, number).map { e -> BookText(e.text, (book as NoteAnswer.Found).note.book, e.phrase.takeIf { e.places.any { p -> number in p && p.first != p.last } }) }
        if (texts.isNotEmpty()) return WordMeaning.Own(texts, incomplete = book == NoteAnswer.Silent || all == NoteAnswer.Silent)
        if (book == null || all == null) return WordMeaning.Loading
        if (book == NoteAnswer.Silent || all == NoteAnswer.Silent) return WordMeaning.Offline
        return when (val ayah = answer(QuranWork.MOYASSAR)) {
            null -> WordMeaning.Loading
            NoteAnswer.Silent -> WordMeaning.Offline
            NoteAnswer.Nothing -> WordMeaning.Empty
            is NoteAnswer.Found -> WordMeaning.OfAyah(ayah.note, entries)
        }
    }

    /** Whether the meaning of the ayah has to be brought: both books answered, and neither explains the word. */
    fun needsAyah(answers: Map<String, NoteAnswer>, on: Set<String>?, words: List<String>, number: Int): Boolean =
        QuranWork.MOYASSAR.id !in answers && QuranWork.MEANING.id.let { it in answers || on != null && it !in on } && QuranWork.MAANI.id.let { it in answers || on != null && it !in on } &&
            of(answers, on, words, number) == WordMeaning.Loading
}
