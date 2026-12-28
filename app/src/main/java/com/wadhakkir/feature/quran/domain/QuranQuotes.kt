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

    /** [ayah]: the number written beside the quotation. Many ayat share their words, and then the place with this number is meant. */
    fun find(quotation: String, ayah: Int? = null): QuranPlace? {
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
        val said = if (ayah == null) null else (exact + near).firstOrNull { words[it.first].ayah == ayah }
        val found = said ?: exact.firstOrNull() ?: near.firstOrNull()?.takeIf { near.distinctBy(::textOf).size == 1 } ?: return null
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

    /** The letters of one ayah without spaces, and where each word begins. */
    private class Letters(words: List<String>) {
        val text: String = words.joinToString("")
        val starts: IntArray = IntArray(words.size).also { at -> var n = 0; words.forEachIndexed { i, w -> at[i] = n; n += w.length } }

        /**
         * «يا أيها» is one word in the Mushaf, so spaces do not count: the words must begin where a word begins. One word alone may
         * also stand inside a word, as «صلاة» in «الصلاة»; a few words, after a joined «و» or «ال».
         */
        fun has(wanted: String, single: Boolean): Boolean {
            var at = text.indexOf(wanted)
            while (at >= 0) {
                val word = starts.indexOfLast { it <= at }
                val into = at - starts[word]
                val end = if (word + 1 < starts.size) starts[word + 1] else text.length
                if (into == 0 || (if (single) at + wanted.length <= end else into <= JOINED)) return true
                at = text.indexOf(wanted, at + 1)
            }
            return false
        }
    }

    private val softLetters by lazy { quran.map { sura -> sura.map { Letters(it.split(' ').map(::soft)) } } }
    private val strongLetters by lazy { quran.map { sura -> sura.map { Letters(it.split(' ').map(::strong)) } } }

    /** The ayat that hold [words], however they are spelled: first those with the same letters, then those that agree without waw and ya. */
    fun search(words: String): List<QuranPlace> {
        val asked = words.trim().split(Regex("\\s+")).filter { soft(it).isNotEmpty() }
        val single = asked.size == 1
        fun among(letters: List<List<Letters>>, key: String, shortest: Int): List<QuranPlace> =
            if (key.length < shortest) emptyList()
            else letters.flatMapIndexed { s, sura -> sura.mapIndexedNotNull { a, l -> if (l.has(key, single)) QuranPlace(s + 1, a + 1, a + 1, 0, Int.MAX_VALUE) else null } }
        val same = among(softLetters, asked.joinToString("", transform = ::soft), 2)
        return (same + among(strongLetters, asked.joinToString("", transform = ::strong), 3)).distinct()
    }

    /** The words at [place], ayah by ayah. */
    fun read(place: QuranPlace): List<QuotedAyah> = parts(place) { s, a -> ayah(s, a) }.orEmpty()

    companion object {
        /** Fewer consonants than this say too little: «الم» is also the name of a sura. */
        private const val SHORTEST = 4

        /** The letters that join a word in front: «و», «ال», «فبال». */
        private const val JOINED = 3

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
