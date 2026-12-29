package com.wadhakkir.feature.quran.mushaf

/** Where one word stands on the page: from [left] to [right], in the row from [top] to [bottom]. */
data class PlacedWord(val word: MushafWord, val left: Float, val right: Float, val row: Int, val size: Float) {
    /** The part without the ring of the ayah number, which stands at the left end of the last word. */
    fun isNumber(x: Float, numberWidth: Float): Boolean = word.number != null && x < left + numberWidth
}

data class PlacedRow(val row: MushafRow, val top: Float, val bottom: Float, val baseline: Float)

/** Everything a page needs to be drawn and touched. Made once off the main thread, then only read. */
data class MushafPlan(val page: MushafPage, val width: Float, val height: Float, val rows: List<PlacedRow>, val words: List<PlacedWord>, val pageSize: Float) {
    /** The word under a touch: in the row of [y], the one that is nearest to [x]. Null between the title and the text. */
    fun at(x: Float, y: Float): PlacedWord? {
        val row = rows.indexOfFirst { y >= it.top && y < it.bottom }
        val here = words.filter { it.row == row }
        if (here.isEmpty() || x < here.minOf { it.left } - pageSize || x > here.maxOf { it.right } + pageSize) return null
        return here.minByOrNull { if (x < it.left) it.left - x else if (x > it.right) x - it.right else 0f }
    }

    /** One rectangle for each row that [chosen] words touch: from the edge of the row when the ayah goes on there. */
    fun marks(chosen: (MushafWord) -> Boolean): List<Mark> = words.filter { chosen(it.word) }.groupBy { it.row }.map { (row, list) ->
        val all = words.filter { it.row == row }
        val first = list.maxByOrNull { it.right }!!
        val last = list.minByOrNull { it.left }!!
        val space = pageSize * MushafFit.SPACE / 2
        Mark(
            left = if (last == all.minByOrNull { it.left }) last.left else last.left - space,
            right = if (first == all.maxByOrNull { it.right }) first.right else first.right + space,
            top = rows[row].top, bottom = rows[row].bottom,
        )
    }

    data class Mark(val left: Float, val right: Float, val top: Float, val bottom: Float)
}

/** Places the words of a page. [measure] gives the width of a text at a size of 1 em. */
class MushafPlanner(private val measure: (String) -> Float) {
    /**
     * Rows share [height] equally and are never lower than [lowestRow]; the plan is then higher than the screen, and scrolls.
     * Inside the frame of the first two pages the title stays at the top and the other rows stand together in the middle.
     * [centre] is how far the middle of the letters lies above the baseline, in em.
     */
    fun plan(page: MushafPage, width: Float, height: Float, lowestRow: Float, highestRow: Float = Float.MAX_VALUE, centre: Float = 0.28f): MushafPlan {
        val rowHeight = (height / page.rows.size).coerceIn(lowestRow, maxOf(lowestRow, highestRow))
        val pageSize = if (page.framed) MushafFit.framedSize(page.lines, width, rowHeight) else MushafFit.pageSize(page.lines, width)
        val whole = if (page.framed) maxOf(height, rowHeight * page.rows.size) else rowHeight * page.rows.size
        val under = (whole - rowHeight * page.rows.size) / 2
        val words = ArrayList<PlacedWord>()
        val rows = page.rows.mapIndexed { i, row ->
            val top = i * rowHeight + if (i > 0) under else 0f
            if (row is MushafRow.Line) place(row, i, pageSize, width, page.framed, words)
            PlacedRow(row, top, top + rowHeight, top + rowHeight / 2 + centre * pageSize)
        }
        return MushafPlan(page, width, whole, rows, words, pageSize)
    }

    private fun place(line: MushafRow.Line, row: Int, pageSize: Float, width: Float, framed: Boolean, into: MutableList<PlacedWord>) {
        val fit = MushafFit.row(line, pageSize, width)
        var size = if (framed) pageSize else fit.size
        val natural = line.words.map { measure(it.drawn) }
        val n = line.words.size
        // The phone's own measure decides at the end, so a difference to the table can never cut a row.
        val least = natural.sum() + MushafFit.SPACE * (n - 1)
        if (least * size > width) size = width / least
        val centred = framed || fit.centred || n < 2
        val gap = if (centred) (if (framed) FRAMED_GAP else fit.gap).coerceAtMost(if (n < 2) 0f else (width / size - natural.sum()) / (n - 1)) else (width / size - natural.sum()) / (n - 1)
        val whole = (natural.sum() + gap * (n - 1)) * size
        var right = if (centred) (width + whole) / 2 else width
        line.words.forEachIndexed { i, word ->
            val left = right - natural[i] * size
            into += PlacedWord(word, left, right, row, size)
            right = left - gap * size
        }
    }

    private companion object { const val FRAMED_GAP = 0.3f }
}
