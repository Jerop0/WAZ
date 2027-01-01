package com.wadhakkir.feature.quran.mushaf

import com.wadhakkir.core.text.AyahText
import org.json.JSONArray
import org.json.JSONObject

/** One word of the Mushaf. [word] counts from 1 in its ayah; [number] is the ayah number, only behind the last word. */
data class MushafWord(val surah: Int, val ayah: Int, val word: Int, val text: String, val number: Int?) {
    /** What is drawn: the number follows a no-break space, and the font draws the ring around it. */
    val drawn: String get() = if (number == null) text else AyahText.numbered(text, number)
}

/** One row of a page, as the 1441 print of the Madinah Mushaf has it. */
sealed interface MushafRow {
    data class Title(val surah: Int) : MushafRow
    data object Basmala : MushafRow

    /** [width] is the natural width of the row in the Hafs font, in em, the ayah numbers included. */
    data class Line(val words: List<MushafWord>, val width: Float) : MushafRow
}

data class MushafPage(val number: Int, val rows: List<MushafRow>) {
    val lines: List<MushafRow.Line> get() = rows.filterIsInstance<MushafRow.Line>()
    val words: List<MushafWord> get() = lines.flatMap { it.words }

    /** The first two pages stand inside the frame, with every row in the middle. */
    val framed: Boolean get() = number <= 2
}

/** How one row is written: the size of its letters, the distance between two words, both in the unit of the page's width. */
data class RowFit(val size: Float, val gap: Float, val centred: Boolean)

/** One page on the screen, or two like an open book with the odd page on the right. A place outside the Mushaf is never asked for. */
object MushafSpread {
    fun count(each: Int): Int = (MushafLayout.PAGES + each - 1) / each
    fun at(page: Int, each: Int): Int = (page.coerceIn(1, MushafLayout.PAGES) - 1) / each

    /** The first page of the spread [index]. While the phone turns, the index can still be that of the other way of showing. */
    fun first(index: Int, each: Int): Int = (index * each + 1).coerceIn(1, MushafLayout.PAGES)
}

/** The size rule of `quran/check_lines.py`: tried on all 8,820 rows, none is cut and no two words touch. */
object MushafFit {
    /** The font's own space, in em. */
    const val SPACE = 0.2197f

    /** Wanted between two words over the font's own space, in em. */
    private const val AIR = 0.06f
    private const val WIDEST = 1.35f

    private fun need(line: MushafRow.Line): Float = line.width + AIR * (line.words.size - 1)

    /** One letter size for the whole page. */
    fun pageSize(lines: List<MushafRow.Line>, width: Float): Float {
        val needs = lines.map(::need).sorted()
        if (needs.isEmpty()) return width / 17.5f
        val middle = if (needs.size % 2 == 1) needs[needs.size / 2] else (needs[needs.size / 2 - 1] + needs[needs.size / 2]) / 2
        val size = minOf(width / 17.5f, maxOf(width / 21f, width / (1.04f * middle)))
        return minOf(size, width / (0.86f * needs.last()))
    }

    /** A row a little larger or smaller than the page, with the rest of the width shared by its spaces; a very short one is centred. */
    fun row(line: MushafRow.Line, pageSize: Float, width: Float): RowFit {
        val n = line.words.size
        val size = minOf(1.05f * pageSize, width / need(line))
        val gap = SPACE + (width / size - line.width) / maxOf(1, n - 1)
        return if (gap > WIDEST) RowFit(size, WIDEST, true) else RowFit(size, gap, false)
    }

    /** Inside the frame every row is centred with one size: the longest row nearly fills it, and the letters never fill their row. */
    fun framedSize(lines: List<MushafRow.Line>, width: Float, rowHeight: Float = Float.MAX_VALUE): Float = minOf(rowHeight * 0.47f, lines.minOf { 0.93f * width / need(it) })
}

/** The 604 pages, made from the one Quran text and the table of the rows. The words are never written differently. */
class MushafLayout(quran: List<List<String>>, table: String) {
    private val rows: JSONArray = JSONObject(table).getJSONArray("pages")
    private val ayat: List<List<List<String>>> = quran.map { sura -> sura.map(::wordsOf) }
    private val cache = arrayOfNulls<MushafPage>(PAGES + 1)

    fun word(surah: Int, ayah: Int, word: Int): String? = ayat.getOrNull(surah - 1)?.getOrNull(ayah - 1)?.getOrNull(word - 1)
    fun words(surah: Int, ayah: Int): List<String> = ayat.getOrNull(surah - 1)?.getOrNull(ayah - 1).orEmpty()
    fun wordCount(surah: Int, ayah: Int): Int = ayat.getOrNull(surah - 1)?.getOrNull(ayah - 1)?.size ?: 0

    /** How many words stand before each ayah, and how many ayat before each surah: the places in the books of the app. */
    private val ayatBefore: IntArray = IntArray(quran.size + 1).also { a -> quran.forEachIndexed { s, sura -> a[s + 1] = a[s] + sura.size } }
    private val wordsBefore: IntArray = IntArray(ayatBefore.last() + 1).also { w -> ayat.flatten().forEachIndexed { i, words -> w[i + 1] = w[i] + words.size } }
    fun ayatBefore(surah: Int): Int = ayatBefore[surah - 1]
    fun wordsBefore(surah: Int, ayah: Int): Int = wordsBefore[ayatBefore(surah) + ayah - 1]

    @Synchronized
    fun page(number: Int): MushafPage {
        require(number in 1..PAGES)
        return cache[number] ?: build(number).also { cache[number] = it }
    }

    private data class Place(val surah: Int, val ayah: Int, val word: Int)

    private fun placeOf(row: JSONArray) = Place(row.getInt(1), row.getInt(2), row.getInt(3))

    /** Where the text goes on after [page]; null after the last one. */
    private fun startAfter(page: Int): Place? {
        for (p in page until rows.length()) {
            val list = rows.getJSONArray(p)
            for (i in 0 until list.length()) list.getJSONArray(i).let { if (it.getString(0) == "t") return placeOf(it) }
        }
        return null
    }

    private fun build(number: Int): MushafPage {
        val list = rows.getJSONArray(number - 1).let { a -> List(a.length()) { a.getJSONArray(it) } }
        val starts = list.filter { it.getString(0) == "t" }.map(::placeOf) + startAfter(number)
        var line = 0
        return MushafPage(
            number,
            list.map { row ->
                when (row.getString(0)) {
                    "s" -> MushafRow.Title(row.getInt(1))
                    "b" -> MushafRow.Basmala
                    else -> MushafRow.Line(between(starts[line]!!, starts[line + 1]), row.getDouble(4).toFloat()).also { line++ }
                }
            },
        )
    }

    private fun between(from: Place, to: Place?): List<MushafWord> = buildList {
        var (s, a, w) = from
        while (s <= ayat.size && Place(s, a, w) != to) {
            val words = ayat[s - 1][a - 1]
            add(MushafWord(s, a, w, words[w - 1], a.takeIf { w == words.size }))
            when {
                w < words.size -> w++
                a < ayat[s - 1].size -> { a++; w = 1 }
                else -> { s++; a = 1; w = 1 }
            }
        }
    }

    companion object {
        const val PAGES = 604
        const val ASSET = "quran/mushaf_lines.json"
        private const val HIZB_SIGN = "\u06DE" // joined to its word by a no-break space, or alone

        /** The words split at spaces. The lone sign ۞ is not a word: it stays in front of the next one. */
        fun wordsOf(ayah: String): List<String> = buildList {
            var before = ""
            for (part in ayah.split(' ')) {
                if (part == HIZB_SIGN) { before = "$part " } else { add(before + part); before = "" }
            }
        }
    }
}
