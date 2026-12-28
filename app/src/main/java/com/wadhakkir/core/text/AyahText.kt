package com.wadhakkir.core.text

import com.wadhakkir.core.time.WaDates

/** How ayat are written on the screen. The words always come from the one Quran file of the app, made for the Hafs font. */
object AyahText {
    /**
     * The ayah and its number after a no-break space: the font itself draws the ring around the digits. Some Android versions
     * hand the font a number of two or three digits turned round, and it then draws two rings (103 as 30 and 1). The two signs
     * around the digits fix their direction. They are for drawing only: a text that is copied, shared or notified never has them.
     */
    fun numbered(text: String, number: Int): String = text + '\u00A0' + ring(number)

    /** The number alone, in its ring. The font has rings for the numbers of ayat, up to 286. */
    fun ring(number: Int): String = "\u202E" + WaDates.digits(number.toString()) + '\u202C'

    /**
     * A piece of a mixed text: ordinary words, or an ayah. [numbered]: the quotation ended with an ayah number. [ayah]: the number
     * that the text itself gives, in the reference after the quotation or in the brackets that close it. [asWritten]: what stands
     * in the text, for an ayah that is not found in the Quran file.
     */
    data class Piece(val text: String, val quran: Boolean, val numbered: Boolean = false, val ayah: Int? = null, val asWritten: String = text)

    // A quotation, possibly with a number in brackets of its own at its end: «﴿… ﴿49﴾﴾».
    private val QUOTED = Regex("\uFD3F((?:[^\uFD3E\uFD3F]|\uFD3F[0-9\u0660-\u0669]+\uFD3E)*)\uFD3E")
    private val INNER_NUMBER = Regex("\uFD3F[0-9\u0660-\u0669]+\uFD3E")

    // «[سورة الفاتحة، الآية 3]», «[الفاتحة: ٣]», «[سورة البقرة، الآيات 285-286]»: the first number.
    private val REFERENCE = Regex("^\\s*[\\[(]\\s*[^\\[\\]():،0-9\u0660-\u0669]+[:،]\\s*(?:الآي(?:ة|ات|تان)\\s*)?([0-9\u0660-\u0669]+)")

    // Ayat one after the other without brackets of their own, each closed by its number: «... ﴿1﴾ ... ﴿2﴾».
    private val CLOSED = Regex("([^\\n\uFD3E\uFD3F]+)\uFD3F([0-9\u0660-\u0669]+)\uFD3E")

    /** Splits [text] at its ornate brackets, which stay with the ordinary words. */
    fun pieces(text: String): List<Piece> = buildList {
        var from = 0
        for (match in QUOTED.findAll(text)) {
            val inside = match.groups[1] ?: continue
            val words = INNER_NUMBER.replace(inside.value, "").trim()
            if (words.none { it.isLetter() }) continue
            addAll(closed(text.substring(from, inside.range.first)))
            val said = REFERENCE.find(text.substring(match.range.last + 1))?.groupValues?.get(1)?.toIntOrNull()
            add(Piece(words, true, INNER_NUMBER.containsMatchIn(inside.value), said))
            from = inside.range.last + 1
        }
        if (from < text.length) addAll(closed(text.substring(from)))
    }.filter { it.text.isNotEmpty() }

    private fun closed(text: String): List<Piece> = buildList {
        var from = 0
        for (match in CLOSED.findAll(text)) {
            if (from < match.range.first) add(Piece(text.substring(from, match.range.first), false))
            val words = match.groupValues[1]
            add(Piece(words.trim(), true, true, match.groupValues[2].toIntOrNull(), match.value))
            from = match.range.last + 1
        }
        if (from < text.length) add(Piece(text.substring(from), false))
    }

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
