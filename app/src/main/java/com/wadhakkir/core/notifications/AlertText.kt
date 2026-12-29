package com.wadhakkir.core.notifications

/** How the text of a notification is set; [AlertHeight] measures it with the phone's own font. */
object AlertRoom {
    /** Height of a line beside the size of its text. The Arabic font of Android alone takes 1.67, and an ayah was cut. */
    const val LINE = 1.36f
}

/** Shortens the opening of a post at whole sentences, for the lists of the app. No notification uses it. */
object AlertText {
    private val MARKS = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val SPACES = Regex("\\s+")
    private val SENTENCE_END = Regex("(?<=[.!?؟])\\s+")

    private fun letters(text: String): Int = MARKS.replace(text, "").trim().length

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
