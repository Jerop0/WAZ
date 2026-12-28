package com.wadhakkir.feature.quran.domain

/** Words of the Quran by their place: [from] until [to] are words of the ayat [ayah]..[lastAyah], counted from 0 in the first one. */
data class QuranPlace(val surah: Int, val ayah: Int, val lastAyah: Int, val from: Int, val to: Int)

/** One ayah of a quotation, or a part of it. [whole] when its last word is the last of the ayah. */
data class QuotedAyah(val number: Int, val text: String, val whole: Boolean)

/**
 * Finds where a quoted ayah stands in the Quran file, whatever spelling the quotation has: the older posts use the text of
 * another font or everyday spelling. The search compares consonants, then takes the place whose waw and ya agree as well. When
 * different words could be meant it finds nothing: a wrong ayah is worse than the older letters. Built once, off the main thread.
 */
class QuranQuotes(private val quran: List<List<String>>) {
    private class Word(val surah: Int, val ayah: Int, val index: Int, val text: String)

    private val words = ArrayList<Word>(78_000)
    private val firstLetter: IntArray
    private val owner: IntArray
    private val letters: String

    init {
        val all = StringBuilder(330_000)
        val owners = ArrayList<Int>(330_000)
        val firsts = ArrayList<Int>(78_000)
        quran.forEachIndexed { s, ayat ->
            ayat.forEachIndexed { a, text ->
                text.split(' ').forEachIndexed { w, word ->
                    firsts.add(all.length)
                    val key = strong(word)
                    repeat(key.length) { owners.add(words.size) }
                    all.append(key)
                    words.add(Word(s + 1, a + 1, w, word))
                }
            }
        }
        letters = all.toString()
        owner = owners.toIntArray()
        firstLetter = firsts.toIntArray()
    }

    fun ayah(surah: Int, ayah: Int): String? = quran.getOrNull(surah - 1)?.getOrNull(ayah - 1)

    fun find(quotation: String): QuranPlace? {
        val key = strong(quotation)
        if (key.length < SHORTEST) return null
        val wanted = soft(quotation)
        val exact = ArrayList<IntRange>()
        val near = ArrayList<IntRange>()
        var at = letters.indexOf(key)
        while (at >= 0) {
            val first = owner[at]
            val last = owner[at + key.length - 1]
            val end = if (last + 1 < firstLetter.size) firstLetter[last + 1] else letters.length
            if (firstLetter[first] == at && end == at + key.length) {
                val range = widened(first, last, wanted)
                if (range != null) exact.add(range) else near.add(first..last)
            }
            at = letters.indexOf(key, at + 1)
        }
        val found = exact.firstOrNull() ?: near.firstOrNull()?.takeIf { near.distinctBy(::textOf).size == 1 } ?: return null
        val a = words[found.first]
        val b = words[found.last]
        if (a.surah != b.surah) return null
        val before = (a.ayah until b.ayah).sumOf { quran[a.surah - 1][it - 1].split(' ').size }
        return QuranPlace(a.surah, a.ayah, b.ayah, a.index, before + b.index + 1)
    }

    /** A word at the edge may have no consonant of its own («أَوۡ»): it is taken when the waw and ya say so. */
    private fun widened(first: Int, last: Int, wanted: String): IntRange? {
        for (a in first downTo (first - 2).coerceAtLeast(0)) for (b in last..(last + 2).coerceAtMost(words.lastIndex)) {
            if (words[a].surah == words[b].surah && soft(textOf(a..b)) == wanted) return a..b
        }
        return null
    }

    private fun textOf(range: IntRange): String = range.joinToString(" ") { words[it].text }

    /** The words at [place], ayah by ayah. */
    fun read(place: QuranPlace): List<QuotedAyah> = parts(place) { s, a -> ayah(s, a) }.orEmpty()

    companion object {
        /** Fewer consonants than this say too little: «الم» is also the name of a sura. */
        private const val SHORTEST = 4

        private val NOT_STRONG = Regex("[^\u0628\u062A-\u063A\u0641-\u0647]")
        private val NOT_SOFT = Regex("[^\u0628\u062A-\u063A\u0641-\u0648\u064A]")

        internal fun strong(t: String): String = NOT_STRONG.replace(t.replace('\u0629', '\u0647'), "")
        internal fun soft(t: String): String = NOT_SOFT.replace(
            t.replace('\u0629', '\u0647').replace('\u0649', '\u064A').replace('\u0624', '\u0648').replace('\u0626', '\u064A'), "",
        )

        /** The text of [place] through [ayahOf]; null when an ayah is missing there. */
        fun parts(place: QuranPlace, ayahOf: (surah: Int, ayah: Int) -> String?): List<QuotedAyah>? {
            var at = 0
            return (place.ayah..place.lastAyah).mapNotNull { n ->
                val all = (ayahOf(place.surah, n) ?: return null).split(' ')
                val here = (at until at + all.size).filter { it in place.from until place.to }.map { all[it - at] }
                at += all.size
                if (here.isEmpty()) null else QuotedAyah(n, here.joinToString(" "), whole = place.to >= at)
            }
        }
    }
}
