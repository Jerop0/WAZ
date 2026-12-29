package com.wadhakkir.feature.notice.domain

import com.wadhakkir.feature.worship.domain.LineType
import com.wadhakkir.feature.worship.domain.WorshipItem
import com.wadhakkir.feature.worship.domain.WorshipLibrary
import org.json.JSONObject

/** The texts of a line that have words in colour. [key] is the name in marks.json, [field] the one beside the text on the server. */
enum class LineMark(val key: String, val field: String) { TEXT("mark", "mark"), AYAH("ayah", "ayahMark"), PRAYER("prayer", "prayerMark"), LIFE("life", "lifeMark") }

/**
 * The important words of a sentence, in the one colour of the app. A mark is always an exact piece of its text, so colour never
 * changes a letter. A text without a mark has the name when it stands in it, otherwise its first two words; in an ayah only the
 * name is ever coloured.
 */
object LineMarks {
    const val ASSET = "worship/marks.json"
    private val EDGES = charArrayOf(' ', '،', '؛', ':', '.', ',', '!', '؟', '?', '«', '»', '(', ')', '-', '–', '—', '…', '﴿', '﴾', '\n')
    private val SIGNS = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val WORD = Regex("\\S+")

    /** id of an item → name of the text → the piece. */
    fun parse(json: String): Map<String, Map<String, String>> = JSONObject(json).let { all ->
        all.keys().asSequence().associateWith { id -> all.getJSONObject(id).let { o -> o.keys().asSequence().associateWith { o.getString(it) } } }
    }

    private fun bare(word: String): String = SIGNS.replace(word, "").replace('ٱ', 'ا').replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').removePrefix("ال")

    private fun name(text: String, name: String): String? = WORD.findAll(text).map { it.value.trim(*EDGES).trimEnd { c -> c in '\u06D6'..'\u06DB' } }.firstOrNull { bare(it) == bare(name) && it.isNotEmpty() }

    fun rule(text: String, name: String = "", ayah: Boolean = false): String {
        if (name.isNotEmpty()) name(text, name)?.let { return it }
        if (ayah) return ""
        val words = WORD.findAll(text).filter { it.value.trim(*EDGES).isNotEmpty() }.take(2).toList()
        if (words.isEmpty()) return ""
        return text.substring(words.first().range.first, words.last().range.last + 1).trim(*EDGES)
    }

    /** Where [mark] stands in [text], made longer to whole words: a colour that ends inside a word would part its joined letters. */
    fun place(text: String, mark: String): IntRange? {
        val at = if (mark.isEmpty()) -1 else text.indexOf(mark)
        if (at < 0) return null
        var start = at
        var end = at + mark.length
        while (start > 0 && isInside(text[start - 1])) start--
        while (end < text.length && isInside(text[end])) end++
        return start until end
    }

    private fun isInside(c: Char) = c.isLetter() || Character.getType(c) == Character.NON_SPACING_MARK.toInt()
}

/** The coloured piece of one text of [item]: from the dashboard, else the bundled one, else by the rule. Empty when nothing is coloured. */
fun WorshipLibrary.mark(item: WorshipItem, which: LineMark): String {
    val line = item.line ?: return ""
    val text = when (which) {
        LineMark.TEXT -> line.text
        LineMark.AYAH -> line.ayah
        LineMark.PRAYER -> line.prayerAdvice?.text.orEmpty()
        LineMark.LIFE -> line.lifeAdvice?.text.orEmpty()
    }
    return listOfNotNull(line.marks[which.field], marks[item.id]?.get(which.key)).firstNotNullOfOrNull { LineMarks.place(text, it)?.let(text::substring) }
        ?: LineMarks.rule(text, if (line.type == LineType.NAME) item.title else "", ayah = which == LineMark.AYAH)
}
