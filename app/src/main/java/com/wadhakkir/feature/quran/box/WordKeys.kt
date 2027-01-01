package com.wadhakkir.feature.quran.box

/**
 * Compares a word in ordinary spelling with the same word in the Uthmani one. No vowel mark, no hamza and no alif counts, also
 * not the small alif and the waw or ya that carries it. [close] leaves out every waw and ya as well and reads an open ta as a
 * closed one: it is asked only when [exact] finds nothing in the whole ayah, because it also joins words that differ.
 */
object WordKeys {
    private const val LETTER = "\u0621-\u063A\u0641-\u064A"
    private val CARRIES_ALIF = Regex("[\u0648\u0649][\u06DF-\u06E1\u064B-\u0652\u06EA]*\u0670(?=[^$LETTER]*[$LETTER])")
    private val NOT_LETTER = Regex("[^$LETTER]")
    private val HAMZA_OR_ALIF = Regex("[\u0621-\u0627]")
    private val WAW_OR_YA = Regex("[\u0648\u064A]")
    private val TWICE = Regex("(.)\\1+")

    private fun letters(word: String): String =
        HAMZA_OR_ALIF.replace(NOT_LETTER.replace(CARRIES_ALIF.replace(word, ""), "").replace('\u0629', '\u0647').replace('\u0649', '\u064A'), "")

    // «الليل» has two lams in ordinary spelling and one in ours.
    fun exact(word: String): String = letters(word).replace("\u0644\u0644", "\u0644")
    fun close(word: String): String = TWICE.replace(WAW_OR_YA.replace(letters(word), ""), "$1").replace('\u062A', '\u0647')

    /** «وَيَبۡصُۜطُ»: a small sin over the sad says that it is read with a sin, and ordinary spelling writes it so. */
    private val SAD_READ_AS_SIN = Regex("\u0635(?=[^$LETTER]*\u06DC)")
    private fun withSin(word: String): String = SAD_READ_AS_SIN.replace(word, "\u0633")

    fun same(a: String, b: String): Boolean = exact(a) == exact(b) || close(a) == close(b) || exact(withSin(a)) == exact(withSin(b))

    /** Whether a meaning does not begin with the word itself: «ضعاف العقول», and not «الطير: اسم جنس» or a title. */
    fun standsAlone(meaning: String): Boolean = !meaning.startsWith("---") && meaning.indexOf(':').let { it < 0 || it > LONGEST_HEAD }

    /** Letters of a word or a short phrase in front of its meaning. */
    private const val LONGEST_HEAD = 30
}
