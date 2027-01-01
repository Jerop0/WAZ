package com.wadhakkir.feature.quran.box

import com.wadhakkir.feature.quran.mushaf.NoteAnswer
import com.wadhakkir.feature.quran.mushaf.QuranWork

enum class BoxTab(val labelAr: String) { SURAH("السورة"), PAGE("الصفحة"), AYAH("الآية"), WORD("الكلمة") }

/** One name in the second line of the full box: a text of the server, the translation, or the count from the app itself. */
sealed interface BoxLine {
    val id: String
    val labelAr: String

    data class Text(val work: QuranWork, override val labelAr: String = work.labelAr) : BoxLine { override val id: String get() = work.id }
    data object Translation : BoxLine { override val id = "translation"; override val labelAr = "الترجمة" }
    data object Count : BoxLine { override val id = "count"; override val labelAr = "مرات تكرارها" }
}

object BoxLines {
    private const val LAST_OF_FIRST_BOOK = 17

    /** Whether a surah is of Makkah or Madinah stands in two books: one until al-Isra, the other from al-Kahf. */
    fun of(tab: BoxTab, surah: Int): List<BoxLine> = when (tab) {
        BoxTab.SURAH -> listOf(QuranWork.NAMES, if (surah <= LAST_OF_FIRST_BOOK) QuranWork.MAKKI else QuranWork.MAKKI_LATER, QuranWork.COUNT, QuranWork.COUNT_LATER, QuranWork.VIRTUES).map { BoxLine.Text(it) }
        BoxTab.PAGE -> listOf(BoxLine.Text(QuranWork.FAWAED))
        BoxTab.AYAH -> listOf(
            BoxLine.Text(QuranWork.MOKHTASAR), BoxLine.Text(QuranWork.MOYASSAR), BoxLine.Text(QuranWork.SAADI), BoxLine.Text(QuranWork.KATHEER),
            BoxLine.Text(QuranWork.BAGHAWY), BoxLine.Text(QuranWork.TABARY),
            BoxLine.Text(QuranWork.NOZOOL, "النزول"), BoxLine.Text(QuranWork.TAJWEED), BoxLine.Text(QuranWork.EERAB_AYAH, "الإعراب"), BoxLine.Text(QuranWork.EERAB_FULL), BoxLine.Translation,
        )
        BoxTab.WORD -> listOf(QuranWork.MEANING, QuranWork.EERAB, QuranWork.TASREEF, QuranWork.QERAAT, QuranWork.PICTURE, QuranWork.PLACE).map { BoxLine.Text(it) } +
            BoxLine.Count + BoxLine.Translation
    }

    /** A line whose book has nothing here is not shown, nor one that the dashboard has off. [answers] holds what is known already. */
    fun shown(lines: List<BoxLine>, answers: Map<String, NoteAnswer>, on: Set<String>?): List<BoxLine> =
        lines.filter { (it == MEANING || answers[it.id] != NoteAnswer.Nothing) && isOn(it, on) }

    /** «المعنى» has two books, and stays while the dashboard shows one of them. */
    fun isOn(line: BoxLine, on: Set<String>?): Boolean =
        line !is BoxLine.Text || on == null || line.work.id in on || line == MEANING && QuranWork.MAANI.id in on

    /** The four parts of the small box, always in this order. */
    val PARTS: List<QuranWork> = listOf(QuranWork.MEANING, QuranWork.EERAB, QuranWork.TASREEF, QuranWork.QERAAT)
    val MEANING: BoxLine = BoxLine.Text(QuranWork.MEANING)

    /** What has to be asked for [lines]: the meaning of a word comes from two books. */
    fun asked(lines: List<BoxLine>): List<BoxLine> = lines.flatMap { if (it == MEANING) listOf(it, BoxLine.Text(QuranWork.MAANI)) else listOf(it) }
}
