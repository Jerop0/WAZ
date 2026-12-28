package com.wadhakkir.feature.quran.find

/**
 * Arabic written in English letters: «alhamd», «bismillah». Both sides are reduced to the consonants that an English spelling
 * keeps apart, so the many ways to write one word meet. It only finds; it never shows a word in Latin letters.
 */
object LatinWords {
    private val ARABIC = buildMap {
        put('ب', 'b'); put('ت', 't'); put('ث', 'T'); put('ج', 'j'); put('ح', 'h'); put('خ', 'K'); put('د', 'd'); put('ذ', 'Z')
        put('ر', 'r'); put('ز', 'Z'); put('س', 's'); put('ش', 'S'); put('ص', 's'); put('ض', 'd'); put('ط', 't'); put('ظ', 'Z')
        put('غ', 'G'); put('ف', 'f'); put('ق', 'k'); put('ك', 'k'); put('ل', 'l'); put('م', 'm'); put('ن', 'n'); put('ه', 'h'); put('ة', 'h')
    }
    private val PAIRS = listOf("sh" to 'S', "th" to 'T', "kh" to 'K', "gh" to 'G', "dh" to 'Z')
    private val SINGLE = mapOf(
        'b' to 'b', 't' to 't', 'j' to 'j', 'g' to 'j', 'h' to 'h', 'd' to 'd', 'r' to 'r', 'z' to 'Z', 's' to 's', 'f' to 'f', 'v' to 'f',
        'q' to 'k', 'k' to 'k', 'c' to 'k', 'l' to 'l', 'm' to 'm', 'n' to 'n', 'p' to 'b',
    )

    fun isLatin(text: String): Boolean = text.any { it in 'a'..'z' || it in 'A'..'Z' } && text.none { it in '\u0621'..'\u064A' }

    /** The key of an Arabic word. Two equal letters beside each other are one, as in «الله» and «allah». */
    fun ofArabic(word: String): String = joined(word.mapNotNull { ARABIC[it] })

    /** The possible keys of what was typed: «dh» also stands for ض, «th» for ذ, and a last «t» for ة. */
    fun ofLatin(text: String): Set<String> {
        val letters = text.lowercase().filter { it in 'a'..'z' }
        val out = ArrayList<Char>()
        var i = 0
        while (i < letters.length) {
            val pair = PAIRS.firstOrNull { letters.startsWith(it.first, i) }
            if (pair != null) { out.add(pair.second); i += 2 } else { SINGLE[letters[i]]?.let(out::add); i++ }
        }
        val key = joined(out)
        return buildSet {
            add(key)
            if ("dh" in letters) add(joined(key.replace('Z', 'd').toList()))
            if ("th" in letters) add(joined(key.replace('T', 'Z').toList()))
            if (key.endsWith('t')) add(key.dropLast(1) + 'h')
            // «arrahman»: the lam of «ال» is not heard before these letters, but it is written.
            if (letters.length > 3 && letters[0] == 'a' && letters[1] == letters[2] && letters[1] != 'l') add("l$key")
        }.filterTo(LinkedHashSet()) { it.length >= SHORTEST }
    }

    fun joined(letters: List<Char>): String = buildString { letters.forEach { if (isEmpty() || last() != it) append(it) } }

    const val SHORTEST = 3
}
