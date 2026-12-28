package com.wadhakkir.core.text

import com.wadhakkir.core.time.WaDates

/** How ayat are written on the screen. The words always come from the one Quran file of the app, made for the Hafs font. */
object AyahText {
    /** The ayah and its number after a no-break space: the font itself draws the ring around the digits. */
    fun numbered(text: String, number: Int): String = text + '\u00A0' + WaDates.digits(number.toString())

    /** A piece of a mixed text: ordinary words, or what stood between ﴿ and ﴾. [number]: the quotation ended with an ayah number. */
    data class Piece(val text: String, val quran: Boolean, val numbered: Boolean = false)

    // A quotation, possibly with a number in brackets of its own at its end: «﴿… ﴿49﴾﴾».
    private val QUOTED = Regex("\uFD3F((?:[^\uFD3E\uFD3F]|\uFD3F[0-9\u0660-\u0669]+\uFD3E)*)\uFD3E")
    private val INNER_NUMBER = Regex("\uFD3F[0-9\u0660-\u0669]+\uFD3E")

    /** Splits [text] at its ornate brackets, which stay with the ordinary words. */
    fun pieces(text: String): List<Piece> = buildList {
        var from = 0
        for (match in QUOTED.findAll(text)) {
            val inside = match.groups[1] ?: continue
            val words = INNER_NUMBER.replace(inside.value, "").trim()
            if (words.none { it.isLetter() }) continue
            add(Piece(text.substring(from, inside.range.first), false))
            add(Piece(words, true, INNER_NUMBER.containsMatchIn(inside.value)))
            from = inside.range.last + 1
        }
        if (from < text.length) add(Piece(text.substring(from), false))
    }.filter { it.text.isNotEmpty() }

    // ---- a quotation that is not found in the Quran file ----------------------------------------------------------

    private val PAIRS = listOf(
        "\u064B\u06ED" to "\u08F0", "\u064C\u06ED" to "\u08F1", "\u064D\u06E2" to "\u08F2",
        "\u064B\u06E2" to "\u064E\u06E2", "\u064C\u06E2" to "\u064F\u06E2", "\u064D\u06ED" to "\u0650\u06ED",
        "\u06EA" to "\u065C", "\u06EB" to "\u06EC",
    )
    private const val JOINS = "\u0628\u062A-\u062E\u0633-\u063A\u0641-\u0647\u064A\u0626"
    private const val VOWEL = "\u064B-\u0652"
    private val SEATED_HAMZA = Regex("([$JOINS][$VOWEL]*)\u0621(?=\u064E\u0627)")
    private val SMALL_YA = Regex("([$JOINS][$VOWEL\u0670]*)\u06E6([$VOWEL]*)(?=[\u0621-\u064A])")
    private val SPACE_BEFORE_WAQF = Regex(" (?=[\u06D6-\u06DC])")

    /** The older Uthmani text as the text font writes it (quran/display_rules.py of the 1.2.0 pack). No letter or vowel changes. */
    fun forTextFont(old: String): String {
        var t = PAIRS.fold(old) { text, (from, to) -> text.replace(from, to) }
        t = SEATED_HAMZA.replace(t, "$1\u0640\u0654")
        t = SMALL_YA.replace(t, "$1\u0640$2\u06E7")
        t = t.replace("\u0646\u064F\u06E8", "\u0646\u064F\u0640\u06E8").replace("\u06E5\u0653\u0640", "\u08F3\u0653\u0640")
        return SPACE_BEFORE_WAQF.replace(t, "")
    }

    private val NOT_A_LETTER = Regex("[^\u0621-\u063A\u0641-\u064A\u0670\u0671]")

    /** The letters as read: a seated hamza and a hamza on the line are the same letter. */
    fun letters(text: String): String = NOT_A_LETTER.replace(text.replace("\u0640\u0654", "\u0621").replace("\u0640", ""), "")
}
