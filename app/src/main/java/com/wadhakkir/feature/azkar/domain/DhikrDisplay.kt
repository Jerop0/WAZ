package com.wadhakkir.feature.azkar.domain

import com.wadhakkir.feature.azkar.data.QuranPassage
import com.wadhakkir.feature.quran.domain.QuranPlace
import com.wadhakkir.feature.quran.domain.QuranQuotes
import java.text.Normalizer

/** A piece of a dhikr on the page: its words, or ayat from the Quran file with their numbers (null inside an ayah). */
sealed interface DhikrPart {
    data class Words(val text: String) : DhikrPart
    data class Ayat(val rows: List<Pair<Int?, String>>) : DhikrPart
}

/**
 * How a dhikr of حصن المسلم is shown. The stored text is never changed, and no word is: only the signs of the printed book go
 * («((», «))», «*»), and the number of repetitions at the end when the counter under it already says it. Ayat are taken from
 * the app's Quran file.
 */
object DhikrDisplay {
    private val QUOTED = Regex("\uFD3F([^\uFD3E]*)\uFD3E")
    private val MARKS = Regex("[\u064B-\u0652\u0670]")
    private val SPACES = Regex("[ \u00A0]+")
    private val LONG_LINE = Regex("\u0640{2,}")
    private val BEFORE_MARK = Regex(" +([،.؛:])")
    private val OLD_FORMS = Regex("[\uFB50-\uFD3D\uFD50-\uFDCF\uFE70-\uFEFC]")
    private val LAST_NOTE = Regex("\\s*\\(([^()]*)\\)\\s*[.]?\\s*$")

    /** The words of each count, without vowel marks, as the book writes them. */
    private val COUNTS = mapOf(
        3 to listOf("ثلاث مرات", "ثلاثا"), 4 to listOf("أربع مرات"), 7 to listOf("سبع مرات"), 10 to listOf("عشر مرات"), 100 to listOf("مائة مرة"),
    )

    /** The text without the signs of the book; ayat are still inside it, between their brackets. */
    fun clean(text: String, count: Int): String {
        var t = text.replace("((", "").replace("))", "")
        t = OLD_FORMS.replace(t) { Normalizer.normalize(it.value, Normalizer.Form.NFKC) }
        t = withoutCount(t, count)
        t = t.replace("*", " ").replace(LONG_LINE, "").replace(',', '،')
        t = BEFORE_MARK.replace(SPACES.replace(t, " "), "$1").trim()
        // The first chapters put the whole dhikr between single brackets.
        val inside = t.trimEnd('.', ' ')
        if (inside.startsWith("(") && inside.endsWith(")") && inside.indexOf(')') == inside.lastIndex) t = inside.substring(1, inside.lastIndex).trim()
        return t
    }

    /** «(مائةَ مرَّةٍ إذا أصبحَ)» becomes «(إذا أصبحَ)». An alternative («أَوْ مرة واحدة») stays whole: the counter does not say it. */
    private fun withoutCount(text: String, count: Int): String {
        val note = LAST_NOTE.find(text) ?: return text
        val inside = note.groupValues[1].trim()
        val bare = MARKS.replace(inside, "")
        val phrase = COUNTS[count]?.firstOrNull { bare == it || bare.startsWith("$it ") } ?: return text
        if (MARKS.replace(text.substring(0, note.range.first), "").trimEnd().endsWith("أو")) return text
        val rest = inside.split(' ').filter { it.isNotEmpty() }.drop(phrase.split(' ').size).joinToString(" ")
        return text.substring(0, note.range.first).trimEnd() + if (rest.isEmpty()) "" else " ($rest)"
    }

    /**
     * The dhikr in pieces. [passages] are its ayat in their order, [quran] gives the stored words of an ayah. An ayah that
     * cannot be found keeps the words of the book, in the mushaf font.
     */
    fun parts(text: String, count: Int, passages: List<QuranPassage>, quran: (surah: Int, ayah: Int) -> String?): List<DhikrPart> {
        val clean = clean(text, count)
        val found = QUOTED.findAll(clean).toList()
        // A quoted word that is not an ayah on its own («الم» as the name of a sura) has no passage: then none is replaced by its place.
        val inOrder = passages.takeIf { it.size == found.size }.orEmpty()
        return buildList {
            var from = 0
            found.forEachIndexed { i, match ->
                words(clean.substring(from, match.range.first))?.let(::add)
                add(DhikrPart.Ayat(inOrder.getOrNull(i)?.let { rows(it, quran) } ?: listOf(null to match.groupValues[1].trim())))
                from = match.range.last + 1
            }
            words(clean.substring(from))?.let(::add)
        }
    }

    private fun words(text: String): DhikrPart.Words? =
        text.trim().trimStart('.', '،', ' ').takeIf { t -> t.any { it.isLetter() } }?.let { DhikrPart.Words(it) }

    private fun rows(p: QuranPassage, quran: (Int, Int) -> String?): List<Pair<Int?, String>>? =
        QuranQuotes.parts(QuranPlace(p.surah, p.from, p.to, p.fromWord ?: 0, p.toWord ?: Int.MAX_VALUE), quran)
            // The number belongs to the end of the ayah, so a part that stops before it has none.
            ?.map { (if (it.whole) it.number else null) to it.text }
}
