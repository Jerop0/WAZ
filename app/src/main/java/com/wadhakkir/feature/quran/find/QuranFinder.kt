package com.wadhakkir.feature.quran.find

import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.quran.domain.QuranQuotes
import com.wadhakkir.feature.quran.mushaf.MushafLayout

/** An ayah that was found, and the numbers of its words that were asked for (from 1). */
data class FoundAyah(val surah: Int, val ayah: Int, val words: Set<Int> = emptySet())

/** Everything one question finds. What is empty is not shown. */
data class QuranFound(
    val surahs: List<Int> = emptyList(),
    val place: Pair<Int, Int>? = null,
    val page: Int? = null,
    val root: String? = null,
    val rootWords: Int = 0,
    val ofRoot: List<FoundAyah> = emptyList(),
    val ayat: List<FoundAyah> = emptyList(),
    /** Typed in English letters: these ayat came from the translation. */
    val inTranslation: List<FoundAyah> = emptyList(),
) {
    val nothing: Boolean get() = surahs.isEmpty() && place == null && page == null && ofRoot.isEmpty() && ayat.isEmpty() && inTranslation.isEmpty()
}

/**
 * One field for the whole Quran: a word with or without tashkeel, a sura, «٢:٢٥٥» or «البقرة ٢٥٥», a page, a root, and Arabic in
 * English letters. Pure and offline. [names] are the 114 names of the suras.
 */
class QuranFinder(
    private val quran: List<List<String>>,
    private val names: List<String>,
    private val quotes: QuranQuotes,
    private val roots: QuranRoots,
    private val index: MadinahPageIndex,
) {
    private class LatinAyah(val surah: Int, val ayah: Int, val keys: List<String>) {
        val whole: String = LatinWords.joined(keys.joinToString("").toList())
    }

    private val latin: List<LatinAyah> by lazy {
        quran.flatMapIndexed { s, ayat -> ayat.mapIndexed { a, t -> LatinAyah(s + 1, a + 1, MushafLayout.wordsOf(t).map(LatinWords::ofArabic)) } }
    }
    private val nameKeys: List<String> = names.map(::nameKey)

    fun find(typed: String): QuranFound {
        val text = westernDigits(typed).trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) return QuranFound()
        val numbers = place(text)
        if (numbers != null) return numbers
        if (LatinWords.isLatin(text)) return QuranFound(ayat = inLatin(text), surahs = emptyList())
        val root = if (' ' in text) null else roots.named(text)
        val places = root?.let(roots::placesOf).orEmpty()
        return QuranFound(
            surahs = surahs(text),
            root = root, rootWords = places.size,
            ofRoot = places.groupBy { it.surah to it.ayah }.map { (at, list) -> FoundAyah(at.first, at.second, list.mapTo(LinkedHashSet()) { it.word }) },
            ayat = quotes.search(text).map { FoundAyah(it.surah, it.ayah, wordsIn(it.surah, it.ayah, text)) },
        )
    }

    /** How many words of the Quran are written exactly as this one, signs of pause aside. */
    fun sameWord(surah: Int, ayah: Int, word: Int): List<WordPlace> {
        val asked = MushafLayout.wordsOf(quran[surah - 1][ayah - 1]).getOrNull(word - 1)?.let(::written) ?: return emptyList()
        return quran.flatMapIndexed { s, ayat ->
            ayat.flatMapIndexed { a, t -> MushafLayout.wordsOf(t).mapIndexedNotNull { w, x -> if (written(x) == asked) WordPlace(s + 1, a + 1, w + 1) else null } }
        }
    }

    private fun place(text: String): QuranFound? {
        Regex("(\\d{1,3})\\s*[:،,/ ]\\s*(\\d{1,3})").matchEntire(text)?.let { m ->
            val at = m.groupValues[1].toInt() to m.groupValues[2].toInt()
            return if (exists(at)) QuranFound(place = at) else QuranFound()
        }
        Regex("(?:صفحة|الصفحة|ص|page)\\s*(\\d{1,3})", RegexOption.IGNORE_CASE).matchEntire(text)?.let { m ->
            return QuranFound(page = m.groupValues[1].toInt().takeIf { it in 1..index.pageCount })
        }
        Regex("\\d{1,3}").matchEntire(text)?.let {
            val n = text.toInt()
            return QuranFound(page = n.takeIf { it in 1..index.pageCount }, surahs = listOfNotNull(n.takeIf { it in 1..names.size }))
        }
        Regex("(.+?)\\s*[:،,]?\\s*(?:الآية|آية|اية|الاية)?\\s*(\\d{1,3})").matchEntire(text)?.let { m ->
            val surah = nameKeys.indexOf(nameKey(m.groupValues[1])) + 1
            val at = surah to m.groupValues[2].toInt()
            if (surah > 0) return if (exists(at)) QuranFound(place = at) else QuranFound(surahs = listOf(surah))
        }
        return null
    }

    private fun exists(at: Pair<Int, Int>) = at.second in 1..(quran.getOrNull(at.first - 1)?.size ?: 0)

    private fun surahs(text: String): List<Int> {
        val key = nameKey(text)
        if (key.isEmpty()) return emptyList()
        val same = nameKeys.indices.filter { nameKeys[it] == key }
        return (same + if (key.length < 2) emptyList() else nameKeys.indices.filter { nameKeys[it].startsWith(key) }).distinct().map { it + 1 }
    }

    private fun inLatin(text: String): List<FoundAyah> {
        val keys = LatinWords.ofLatin(text)
        return latin.mapNotNull { l -> keys.firstNotNullOfOrNull { key -> if (key !in l.whole) null else run(l.keys, key) { LatinWords.joined(it.toList()) } }?.let { FoundAyah(l.surah, l.ayah, it) } }
    }

    private fun wordsIn(surah: Int, ayah: Int, asked: String): Set<Int> {
        val words = MushafLayout.wordsOf(quran[surah - 1][ayah - 1])
        for (letters in listOf(QuranQuotes::soft, QuranQuotes::strong)) run(words.map(letters), letters(asked)) { it }?.let { return it }
        return emptySet()
    }

    /** The shortest run of words whose letters together hold [key]; it begins as near as possible to the start of a word. */
    private fun run(words: List<String>, key: String, join: (String) -> String): Set<Int>? {
        if (key.isEmpty()) return null
        var best: IntRange? = null
        for (first in words.indices) {
            var letters = ""
            for (last in first until words.size) {
                letters = join(letters + words[last])
                if (letters.length > key.length + 24) break
                val at = letters.indexOf(key)
                if (at < 0) continue
                if (at <= JOINED || first == last) {
                    val now = first..last
                    if (best == null || now.last - now.first < best!!.last - best!!.first) best = now
                }
                break
            }
        }
        return best?.mapTo(LinkedHashSet()) { it + 1 }
    }

    companion object {
        /** «و», «ال», «فبال» in front of the word. */
        private const val JOINED = 3
        private val WAQF = Regex("[\u06D6-\u06DE\u0640 \u00A0]")
        private val NOT_LETTER = Regex("[^\u0621-\u064A]")

        private fun written(word: String) = WAQF.replace(word, "")

        internal fun nameKey(name: String): String = NOT_LETTER.replace(name.trim().removePrefix("سورة ").replace(Regex("[أإآٱ]"), "ا").replace('ة', 'ه').replace('ى', 'ي'), "")
            .removePrefix("ال")

        internal fun westernDigits(text: String): String = buildString(text.length) {
            text.forEach { c -> append(if (c in '٠'..'٩') '0' + (c - '٠') else if (c in '۰'..'۹') '0' + (c - '۰') else c) }
        }
    }
}
