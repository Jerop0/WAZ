package com.wadhakkir.core.notifications

/**
 * The room Android gives the text of an expanded notification with buttons. Android cuts by height, in the middle
 * of a sentence if it must, so the texts are chosen to fit before they are sent. This is the estimate that chooses the
 * lines: about 202 dp from Android 12 and 161 dp before it, in the platform's own layouts, for lines of [LINE] times the size
 * of the text. [AlertHeight] then measures the chosen text with the phone's own font.
 */
data class AlertRoom(
    /** Lines of body text that fit. */
    val lines: Float,
    /** Letters in one line, vowel marks not counted. */
    val letters: Int,
    /** Size of the body text beside the phone's own: a little smaller on older phones, whose notifications are shorter. */
    val textScale: Float = 1f,
) {
    /** The same notification when the user enlarged the phone's text. */
    fun forFontScale(scale: Float): AlertRoom =
        if (scale <= 1f) this else copy(lines = lines / scale, letters = (letters / scale).toInt().coerceAtLeast(16))

    companion object {
        /** The short name above a section is written smaller than the text. */
        const val HEADING = 0.8f
        /** Height of a line beside the size of its text. The Arabic font of Android alone takes 1.67, and an ayah was cut. */
        const val LINE = 1.36f
        val MODERN = AlertRoom(lines = 10.45f, letters = 46)
        val BEFORE_ANDROID_12 = AlertRoom(lines = 9.2f, letters = 56, textScale = 0.9f)

        fun of(sdk: Int, fontScale: Float): AlertRoom = (if (sdk >= 31) MODERN else BEFORE_ANDROID_12).forFontScale(fontScale)
    }
}

/** Measures notification texts, and shortens the opening of a post at whole sentences. */
object AlertText {
    private val MARKS = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val SPACES = Regex("\\s+")
    private val SENTENCE_END = Regex("(?<=[.!?؟])\\s+")

    /** Letters in one row of the short form, the row's label included. The dashboard and tools/content use the same number. */
    const val ROW = 46

    fun fitsRow(label: String, text: String): Boolean = letters("$label: $text") <= ROW

    private fun letters(text: String): Int = MARKS.replace(text, "").trim().length

    /** How many lines [text] takes when a line holds [perLine] letters. */
    fun linesOf(text: String, perLine: Int): Int =
        text.lines().sumOf { ((letters(it) + perLine - 1) / perLine).coerceAtLeast(1) }

    /**
     * The first whole sentences of a post, up to [maxLetters]. Only a first sentence longer than that is
     * shortened, after a whole word and never inside an ayah or a quotation.
     */
    fun summary(text: String, maxLetters: Int = 160): String {
        val clean = text.replace(SPACES, " ").trim()
        val sentences = clean.split(SENTENCE_END)
        val kept = StringBuilder()
        for (sentence in sentences) {
            val next = if (kept.isEmpty()) sentence else "$kept $sentence"
            if (letters(next) > maxLetters) break
            kept.clear()
            kept.append(next)
        }
        if (kept.isNotEmpty()) return kept.toString()
        val short = StringBuilder()
        for (word in clean.split(' ')) {
            if (letters("$short $word") > maxLetters - 1) break
            if (short.isNotEmpty()) short.append(' ')
            short.append(word)
        }
        var cut = short.toString()
        for ((open, close) in listOf('﴿' to '﴾', '«' to '»')) {
            if (cut.lastIndexOf(open) > cut.lastIndexOf(close)) cut = cut.substringBeforeLast(open)
        }
        return cut.trimEnd(' ', ':', '،', '؛', '.') + "…"
    }
}
