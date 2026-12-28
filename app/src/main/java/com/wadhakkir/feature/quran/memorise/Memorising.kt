package com.wadhakkir.feature.quran.memorise

import com.wadhakkir.feature.quran.domain.QuranQuotes
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import com.wadhakkir.feature.quran.mushaf.MushafWord
import kotlin.random.Random

enum class RevealBy(val labelAr: String) { WORD("كلمة كلمة"), AYAH("آية آية") }

/** «للحفظ»: the words of a page are hidden and come back one by one. [shown] is how many words of the page are seen. Pure. */
data class HiddenPage(val words: List<MushafWord>, val by: RevealBy = RevealBy.WORD, val shown: Int = 0) {
    private val places: Map<Triple<Int, Int, Int>, Int> = words.withIndex().associate { (i, w) -> Triple(w.surah, w.ayah, w.word) to i }

    /** For `MushafPageView(hidden = ...)`: drawn transparent, each word keeps its place. */
    fun hides(word: MushafWord): Boolean = (places[Triple(word.surah, word.ayah, word.word)] ?: -1) >= shown

    val allShown: Boolean get() = shown >= words.size

    fun next(): HiddenPage {
        if (allShown) return this
        if (by == RevealBy.WORD) return copy(shown = shown + 1)
        val now = words[shown]
        val end = words.indexOfLast { it.surah == now.surah && it.ayah == now.ayah }
        return copy(shown = end + 1)
    }

    fun back(): HiddenPage {
        if (shown == 0) return this
        if (by == RevealBy.WORD) return copy(shown = shown - 1)
        val last = words[shown - 1]
        return copy(shown = words.indexOfFirst { it.surah == last.surah && it.ayah == last.ayah })
    }

    fun hideAll(): HiddenPage = copy(shown = 0)
}

enum class QuizKind(val askAr: String) { COMPLETE("أكمل الآية"), NEXT("ما الآية التالية؟"), SURAH("في أي سورة؟") }

/** [shown] and every choice are words of the Quran file or a name of a sura. [answer] is a place in [choices]. */
data class QuizQuestion(val kind: QuizKind, val surah: Int, val ayah: Int, val shown: String, val choices: List<String>, val answer: Int)

/**
 * «اختبر حفظك»: questions only from the app's own text, and the answer is what the text itself has. A passage that stands in more
 * than one place is never asked about, and no choice repeats the right one.
 */
class QuizMaker(private val quran: List<List<String>>, private val names: List<String>) {
    private data class At(val surah: Int, val ayah: Int)

    private fun text(a: At) = quran[a.surah - 1][a.ayah - 1]
    private fun letters(t: String) = QuranQuotes.soft(t)
    private val all: List<At> = quran.flatMapIndexed { s, list -> list.indices.map { At(s + 1, it + 1) } }
    private val times: Map<String, Int> by lazy { all.groupingBy { letters(text(it)) }.eachCount() }
    private val whole: List<String> by lazy { all.map { letters(text(it)) } }

    private fun once(a: At) = times[letters(text(a))] == 1

    /** [from]..[to] are places (sura to ayah), both included. Fewer questions come back when the range is too short. */
    fun make(from: Pair<Int, Int>, to: Pair<Int, Int>, count: Int, random: Random): List<QuizQuestion> {
        fun order(a: At) = a.surah * 1000 + a.ayah
        val range = all.filter { order(it) in (from.first * 1000 + from.second)..(to.first * 1000 + to.second) }
        val asked = range.shuffled(random)
        val kinds = QuizKind.entries.filter { it != QuizKind.SURAH || range.map { a -> a.surah }.distinct().size > 1 }
        val out = ArrayList<QuizQuestion>()
        var turn = random.nextInt(kinds.size)
        for (a in asked) {
            if (out.size == count) break
            val q = (0 until kinds.size).firstNotNullOfOrNull { question(kinds[(turn + it) % kinds.size], a, range, random) } ?: continue
            out.add(q)
            turn = kinds.indexOf(q.kind) + 1
        }
        return out
    }

    private fun question(kind: QuizKind, a: At, range: List<At>, random: Random): QuizQuestion? = when (kind) {
        QuizKind.COMPLETE -> complete(a, range, random)
        QuizKind.NEXT -> {
            val next = At(a.surah, a.ayah + 1).takeIf { it.ayah <= quran[a.surah - 1].size }
            if (next == null || !once(a)) null else choices(text(next), pool(a, range, random).filter { it != a && it != next }.map(::text), random)?.let { (c, i) -> QuizQuestion(kind, a.surah, a.ayah, text(a), c, i) }
        }
        QuizKind.SURAH -> if (!once(a)) null else {
            val near = range.map { it.surah }.distinct().filter { it != a.surah }.shuffled(random) + names.indices.map { it + 1 }.filter { it != a.surah }.shuffled(random)
            choices(names[a.surah - 1], near.map { names[it - 1] }, random)?.let { (c, i) -> QuizQuestion(kind, a.surah, a.ayah, text(a), c, i) }
        }
    }

    private fun complete(a: At, range: List<At>, random: Random): QuizQuestion? {
        val words = MushafLayout.wordsOf(text(a))
        if (words.size < 5) return null
        val cut = (words.size + 1) / 2
        val begin = words.take(cut).joinToString(" ")
        val key = letters(begin)
        // Another ayah with the same beginning, or the same words inside it, would have an ending of its own.
        if (whole.count { key in it } != 1) return null
        val right = words.drop(cut).joinToString(" ")
        val others = pool(a, range, random).filter { it != a }.mapNotNull { o -> MushafLayout.wordsOf(text(o)).takeIf { it.size >= 5 }?.let { it.drop((it.size + 1) / 2).joinToString(" ") } }
        return choices(right, others, random)?.let { (c, i) -> QuizQuestion(QuizKind.COMPLETE, a.surah, a.ayah, begin, c, i) }
    }

    /** First the ayat beside it, then the rest of the range, then the whole Quran. */
    private fun pool(a: At, range: List<At>, random: Random): List<At> =
        (range.filter { it.surah == a.surah }.shuffled(random) + range.shuffled(random) + List(24) { all[random.nextInt(all.size)] }).distinct()

    private fun choices(right: String, others: List<String>, random: Random): Pair<List<String>, Int>? {
        val taken = HashSet<String>().apply { add(letters(right).ifEmpty { right }) }
        val wrong = others.filter { taken.add(letters(it).ifEmpty { it }) }.take(CHOICES - 1)
        if (wrong.size < CHOICES - 1) return null
        val list = (wrong + right).shuffled(random)
        return list to list.indexOf(right)
    }

    companion object { const val CHOICES = 4 }
}
