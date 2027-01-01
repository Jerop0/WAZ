package com.wadhakkir.feature.widget

/** The texts of «الصلاة القادمة» at one moment. Without a city [left] is null and [name] is the date. */
data class NextTexts(val name: String, val left: String?, val date: String, val ramadan: String?, val line: String)

/**
 * What stands in one size of the widget, each part whole, and how large its letters are: [head] for the prayer with what is left,
 * [scale] for the parts under it. [line] is false only in the smallest sizes. [word]: «باقٍ» stands before the counter. [left]: there is
 * room for the counter at all. [stacked]: the counter stands under the name, because beside it there is no room. [sentence]: the size of
 * the letters of the sentence, which takes the room that is left.
 */
data class NextPlan(
    val date: Boolean, val ramadan: Boolean, val line: Boolean, val scale: Float, val head: Float = scale, val word: Boolean = true, val left: Boolean = true, val stacked: Boolean = false,
    val sentence: Float = WidgetFit.LINE * scale,
)

/** How a text lies in a width: its rows, its height and its widest row. [whole] is false when a word had to be broken. */
data class Laid(val rows: Int, val height: Float, val width: Float, val whole: Boolean = true)

/** Measures with the letters of the phone. All in dp, the size of the letters in sp. */
fun interface Ruler { fun lay(text: String, sp: Float, width: Float): Laid }

/**
 * Chooses the parts of «الصلاة القادمة» for a size. Nothing is ever cut: with less room a whole part stays away, first رمضان, then the
 * date; the sentence stays as long as it has two rows of readable letters. With more room the letters grow. Pure.
 */
object WidgetFit {
    const val NAME = 24f
    const val LEFT = 15f
    const val DATE = 14f
    const val LINE = 17f
    /** The padding on both sides, above and below, and the space between two parts; [SMALL_ENDS] in the smallest forms. */
    const val SIDES = 32f
    const val ENDS = 20f
    const val GAP = 5f
    /** Android rounds every padding, margin and row to whole pixels, mostly up: this much of the height is never given away. */
    const val ROUNDED = 2f
    private const val CHIP = 26f
    private const val CHIP_BESIDE = 10f
    private const val CHIP_ENDS = 8f
    /** The letters of the home screen may be a little wider than those of the app. */
    private const val SAFE = 1.06f
    private const val LINE_ROWS = 2
    /** The largest letters of a sentence or a dhikr. */
    const val MOST = 30f
    private val SCALES = listOf(1.7f, 1.5f, 1.35f, 1.2f, 1.1f, 1f, 0.93f, 0.86f)
    private val HEADS = SCALES + listOf(0.78f, 0.7f, 0.62f, 0.55f, 0.48f)

    fun plan(width: Float, height: Float, texts: NextTexts, ruler: Ruler): NextPlan {
        val inside = width - SIDES
        val room = height - ENDS - ROUNDED
        val heads = SCALES.associateWith { s -> heads(inside, texts, s, ruler) }
        val larger = SCALES.associateWith { s -> larger(inside, texts, s, ruler) }
        val sets = listOf(true to true, true to false, false to false).filter { (_, ramadan) -> !ramadan || texts.ramadan != null }
        // The prayer in larger letters than the rest where that is possible, before a part goes away for it.
        for ((date, ramadan) in sets) for (ways in listOf(larger, heads)) for (scale in SCALES) {
            val under = underOf(inside, texts, date, ramadan, scale, ruler) ?: continue
            val head = ways.getValue(scale).firstOrNull { it.height + under <= room } ?: continue
            val free = room - head.height - under + ruler.lay(texts.line, LINE * scale, inside / SAFE).height
            val sentence = letters(texts.line, minOf(MOST, NAME * head.scale), LINE * scale) { ruler.lay(texts.line, it, inside / SAFE).let { l -> l.rows <= LINE_ROWS && l.whole && l.height <= free } }
            return NextPlan(date, ramadan, line = true, scale, head.scale, head.word, stacked = head.stacked, sentence = sentence)
        }
        val small = height - SMALL_ENDS - ROUNDED
        // The smallest: the prayer and what is left, beside each other or one over the other, whichever has the larger letters; or the prayer alone.
        val beside = listOf(true, false).firstNotNullOfOrNull { word -> HEADS.firstNotNullOfOrNull { s -> besideOf(inside, texts, s, word, ruler)?.takeIf { it.height <= room } } }
        val over = HEADS.firstNotNullOfOrNull { s -> listOf(true, false).firstNotNullOfOrNull { word -> overOf(width - SMALL_ENDS, texts, s, word, ruler)?.takeIf { it.height <= small } } }
        val best = if (beside != null && beside.scale >= (over?.scale ?: 0f)) beside else over
        if (best != null) return NextPlan(date = false, ramadan = false, line = false, scale = 1f, best.scale, best.word, stacked = best.stacked)
        val alone = HEADS.firstOrNull { s -> ruler.lay(texts.name, NAME * s, Float.MAX_VALUE).let { it.width * SAFE <= width - SMALL_ENDS && it.height <= small } } ?: HEADS.last()
        return NextPlan(date = false, ramadan = false, line = false, scale = 1f, alone, left = false, stacked = true)
    }

    /** Whether a sentence has its two rows in this size. A size that is too small for any sentence has no say. */
    fun hasRoom(line: String, width: Float, height: Float, texts: NextTexts, ruler: Ruler): Boolean =
        plan(width, height, texts.copy(line = line), ruler).line || !plan(width, height, texts.copy(line = SHORTEST), ruler).line

    private data class Head(val scale: Float, val word: Boolean, val height: Float, val stacked: Boolean)

    /**
     * The ways to write the prayer with what is left, the best first: beside each other in letters like those under them, then without «باقٍ»,
     * then one over the other, and at last beside each other in smaller letters, before the sentence has to go.
     */
    private fun heads(inside: Float, t: NextTexts, scale: Float, ruler: Ruler): List<Head> {
        val (large, small) = HEADS.filter { it <= scale && it >= scale / 2 }.partition { it >= scale * 0.75f }
        fun first(scales: List<Float>, word: Boolean, lay: (Float, NextTexts, Float, Boolean, Ruler) -> Head?): Head? = scales.firstNotNullOfOrNull { lay(inside, t, it, word, ruler) }
        return listOfNotNull(first(large, true, ::besideOf), first(large, false, ::besideOf), first(large, true, ::overOf), first(large, false, ::overOf), first(small, true, ::besideOf), first(small, false, ::besideOf))
    }

    private fun larger(inside: Float, t: NextTexts, scale: Float, ruler: Ruler): List<Head> = HEADS.filter { it <= scale * 1.5f && it >= scale * 1.15f }
        .flatMap { s -> listOfNotNull(besideOf(inside, t, s, true, ruler)) }

    /** The largest letters between [least] and [most] that fit; [least] when none does. */
    fun letters(text: String, most: Float, least: Float, fits: (Float) -> Boolean): Float {
        var sp = most
        while (text.isNotEmpty() && sp > least) {
            if (fits(sp)) return sp
            sp -= 1f
        }
        return least
    }

    private fun leftOf(t: NextTexts, scale: Float, word: Boolean, ruler: Ruler): Laid? =
        t.left?.let { ruler.lay(if (word) it else it.substringAfter(' '), LEFT * scale, Float.MAX_VALUE) }

    private fun besideOf(inside: Float, t: NextTexts, scale: Float, word: Boolean, ruler: Ruler): Head? {
        val name = ruler.lay(t.name, NAME * scale, Float.MAX_VALUE)
        val left = leftOf(t, scale, word, ruler) ?: return if (name.width * SAFE <= inside) Head(scale, word, name.height, stacked = false) else null
        return if ((name.width + left.width) * SAFE + CHIP + CHIP_BESIDE <= inside) Head(scale, word, maxOf(name.height, left.height + CHIP_ENDS), stacked = false) else null
    }

    private fun overOf(inside: Float, t: NextTexts, scale: Float, word: Boolean, ruler: Ruler): Head? {
        val name = ruler.lay(t.name, NAME * scale, Float.MAX_VALUE)
        val left = leftOf(t, scale, word, ruler)
        val fits = name.width * SAFE <= inside && (left == null || left.width * SAFE + CHIP <= inside)
        return if (fits) Head(scale, word, name.height + if (left == null) 0f else left.height + CHIP_ENDS, stacked = true) else null
    }

    /** The height of the parts under the head with letters of [scale], or null when one of them is too wide. */
    private fun underOf(inside: Float, t: NextTexts, date: Boolean, ramadan: Boolean, scale: Float, ruler: Ruler): Float? {
        var high = 0f
        for ((on, text) in listOf(date to t.date, ramadan to t.ramadan.orEmpty())) if (on) {
            val one = ruler.lay(text, DATE * scale, Float.MAX_VALUE)
            if (one.width * SAFE > inside) return null
            high += one.height + GAP
        }
        val laid = ruler.lay(t.line, LINE * scale, inside / SAFE)
        return if (laid.rows > LINE_ROWS || !laid.whole || laid.width > inside) null else high + laid.height + GAP
    }

    const val SMALL_ENDS = 12f
    private const val SHORTEST = "سبحان الله وبحمده"
}
