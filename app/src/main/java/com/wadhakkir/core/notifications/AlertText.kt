package com.wadhakkir.core.notifications

/**
 * Makes a notification text fit the room Android gives it. An expanded notification shows about ten lines and
 * cuts whatever is left in the middle of a sentence. Here whole lines are kept in their order and the ones that
 * would not fit are left out, so the reader never sees half a sentence. The full text is in the post itself.
 */
object AlertText {
    /** One line less than phones usually show, for a larger font or an action button. */
    const val MAX_LINES = 9
    /** Letters in one line of an expanded notification, vowel marks not counted. */
    const val LINE_LETTERS = 46

    private val MARKS = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val SPACES = Regex("\\s+")
    private val SENTENCE_END = Regex("(?<=[.!?؟])\\s+")

    private fun letters(text: String): Int = MARKS.replace(text, "").trim().length

    /** How many screen lines [text] takes. */
    fun linesOf(text: String): Int =
        text.lines().sumOf { ((letters(it) + LINE_LETTERS - 1) / LINE_LETTERS).coerceAtLeast(1) }

    /** The first whole lines of [text] that fit in [maxLines]. */
    fun fit(text: String, maxLines: Int = MAX_LINES): String {
        val parts = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val kept = mutableListOf<String>()
        var used = 0
        for (part in parts) {
            used += linesOf(part)
            if (used > maxLines) break
            kept += part
        }
        return if (kept.isEmpty()) summary(parts.firstOrNull().orEmpty(), maxLines * LINE_LETTERS) else kept.joinToString("\n")
    }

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
