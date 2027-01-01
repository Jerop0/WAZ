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
        BoxTab.SURAH -> listOf(QuranWork.MAQASED, QuranWork.NAMES, if (surah <= LAST_OF_FIRST_BOOK) QuranWork.MAKKI else QuranWork.MAKKI_LATER, QuranWork.COUNT, QuranWork.COUNT_LATER, QuranWork.VIRTUES).map { BoxLine.Text(it) }
        BoxTab.PAGE -> listOf(BoxLine.Text(QuranWork.FAWAED))
        BoxTab.AYAH -> listOf(
            BoxLine.Text(QuranWork.MOKHTASAR), BoxLine.Text(QuranWork.MOYASSAR), BoxLine.Text(QuranWork.SAADI), BoxLine.Text(QuranWork.KATHEER),
            BoxLine.Text(QuranWork.BAGHAWY), BoxLine.Text(QuranWork.TABARY),
            BoxLine.Text(QuranWork.NOZOOL, "النزول"), BoxLine.Text(QuranWork.SERAJ), BoxLine.Text(QuranWork.TAJWEED), BoxLine.Text(QuranWork.EERAB_AYAH, "الإعراب"), BoxLine.Text(QuranWork.EERAB_FULL), BoxLine.Translation,
        )
        BoxTab.WORD -> listOf(QuranWork.MEANING, QuranWork.EERAB, QuranWork.TASREEF, QuranWork.QERAAT, QuranWork.RASM, QuranWork.PLACE, QuranWork.PICTURE).map { BoxLine.Text(it) } +
            BoxLine.Count + BoxLine.Translation
    }

    /**
     * Only what has something to show: a book in the app, or one of the server that is on and answers. A rare book stands here once its
     * text is there. [answers] holds what is known already; [on] is null while the server was never reached.
     */
    fun shown(lines: List<BoxLine>, answers: Map<String, NoteAnswer>, on: Set<String>?): List<BoxLine> = lines.filter { line ->
        isOn(line, on) && (line !is BoxLine.Text || answers[line.id].let { it is NoteAnswer.Found || it == null && !line.work.isRare })
    }

    /** A book of the app is always on. Without the list of the server nothing is offered that only the server has. */
    fun isOn(line: BoxLine, on: Set<String>?): Boolean = when (line) {
        BoxLine.Count -> true
        BoxLine.Translation -> on != null
        is BoxLine.Text -> line.work.isBundled || on != null && line.work.id in on
    }

    /** Books of this tab are missing because there is no internet. */
    fun waitsForInternet(lines: List<BoxLine>, answers: Map<String, NoteAnswer>, on: Set<String>?): Boolean =
        lines.any { it is BoxLine.Text && !it.work.isBundled && (on == null || it.work.id in on && answers[it.id] == NoteAnswer.Silent) }

    /** The four parts of the small box, always in this order. They lie in the app. */
    val PARTS: List<QuranWork> = listOf(QuranWork.MEANING, QuranWork.EERAB, QuranWork.TASREEF, QuranWork.QERAAT)
}
