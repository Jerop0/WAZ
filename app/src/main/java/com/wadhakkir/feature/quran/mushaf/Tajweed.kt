package com.wadhakkir.feature.quran.mushaf

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** One rule of recitation as the scheme names it. [color] is the scheme's own, #RRGGBB. */
data class TajweedRule(val id: String, val nameAr: String, val color: String)

/** Characters [start] until [end] of a word take the colour of [rule]. [drawn] is false for what cannot be coloured without breaking a letter. */
data class TajweedSpan(val start: Int, val end: Int, val rule: TajweedRule, val drawn: Boolean)

/** The colours of Dar al-Ma'rifa's scheme (CC BY 4.0), matched to our text: which characters of which word have which rule. */
class Tajweed(val rules: List<TajweedRule>, private val ayat: Map<String, IntArray>) {
    /** One line of the legend for each colour, in the order of the scheme. */
    val legend: List<TajweedRule> = rules.distinctBy { it.color }

    /**
     * The spans of a word in their order, never over each other. A vowel mark goes with the letter it stands on. A rule about
     * the mark alone is told when the word is touched, but not drawn: a mark cannot be drawn without its letter.
     */
    fun spans(word: MushafWord): List<TajweedSpan> {
        val rows = ayat["${word.surah}:${word.ayah}"] ?: return emptyList()
        val out = ArrayList<TajweedSpan>()
        for (i in rows.indices step 4) {
            if (rows[i] != word.word) continue
            val kind = rows[i + 3]
            val rule = rules[kind and 127]
            var end = (rows[i + 2] + 1).coerceAtMost(word.text.length)
            while (end < word.text.length && isMark(word.text[end])) end++
            val start = rows[i + 1]
            val whole = kind < 128 && start < end && !isMark(word.text[start])
            out += TajweedSpan(start, end, rule, whole && out.none { it.drawn && it.end > start })
        }
        return out.sortedBy { it.start }
    }

    companion object {
        const val ASSET = "quran/tajweed.json"
        private val lock = Mutex()
        @Volatile private var ready: Tajweed? = null

        internal fun isMark(c: Char): Boolean = Character.getType(c) == Character.NON_SPACING_MARK.toInt() || c == '\u0640'

        fun parse(json: String): Tajweed {
            val o = JSONObject(json)
            val rules = o.getJSONArray("classes").let { a -> List(a.length()) { i -> a.getJSONObject(i).let { TajweedRule(it.getString("id"), it.getString("ar"), it.getString("color")) } } }
            val ayat = o.getJSONObject("ayat")
            return Tajweed(rules, buildMap { for (k in ayat.keys()) put(k, ayat.getJSONArray(k).let { a -> IntArray(a.length()) { a.getInt(it) } }) })
        }

        suspend fun of(context: Context): Tajweed = ready ?: lock.withLock {
            ready ?: withContext(Dispatchers.Default) { parse(context.applicationContext.assets.open(ASSET).bufferedReader().use { it.readText() }) }.also { ready = it }
        }
    }
}
