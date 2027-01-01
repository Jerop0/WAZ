package com.wadhakkir.feature.quran.mushaf

import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.wadhakkir.R
import com.wadhakkir.core.text.AyahText
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the user or the reciter chose on a page. */
data class MushafChoice(val surah: Int, val ayah: Int, val word: Int? = null)

/** The two fonts of the page, and the widths of the words, measured once for each word of the Quran. */
class MushafType(hafs: Typeface, naskh: Typeface) {
    private fun paint(face: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = face }
    val quran = paint(hafs)
    val title = paint(naskh)

    private val measuring = paint(hafs).apply { textSize = MEASURE }
    private val widths = ConcurrentHashMap<String, Float>()

    @Synchronized
    private fun measured(text: String): Float = measuring.getRunAdvance(text, 0, text.length, 0, text.length, true, text.length) / MEASURE

    fun width(text: String): Float = widths[text] ?: measured(text).also { widths[text] = it }

    private data class Piece(val text: String, val start: Int, val end: Int)
    private val pieces = ConcurrentHashMap<Piece, Float>()

    /** The width of a part of a word, written as it is inside the word: its letters stay joined. */
    @Synchronized
    fun part(text: String, start: Int, end: Int): Float = pieces.getOrPut(Piece(text, start, end)) { measuring.getRunAdvance(text, start, end, 0, text.length, true, end) / MEASURE }

    /**
     * Where a word can be cut into colours without changing it. A cut inside two letters that the font writes as one would give
     * another width: the colours beside such a cut are left out, and the letters stay black.
     */
    fun cuts(text: String, spans: List<TajweedSpan>): List<TajweedSpan> {
        var left = spans.filter { it.drawn }
        while (left.isNotEmpty()) {
            val whole = width(text)
            val bad = left.firstOrNull { s -> kotlin.math.abs((if (s.start > 0) part(text, 0, s.start) else 0f) + part(text, s.start, s.end) + (if (s.end < text.length) part(text, s.end, text.length) else 0f) - whole) > CUT } ?: return left
            left = left - bad
        }
        return left
    }

    private companion object {
        const val MEASURE = 200f
        const val CUT = 0.004f
    }
}

@Composable
fun rememberMushafType(): MushafType {
    val context = LocalContext.current
    return remember(context) { MushafType(ResourcesCompat.getFont(context, R.font.hafs_20)!!, ResourcesCompat.getFont(context, R.font.wazaker_naskh)!!) }
}

/**
 * One page of the Mushaf, drawn from the font, the text and two ornaments. Each word is drawn by itself, so a touch knows its
 * word. [hidden] words keep their place and are not drawn (for memorising).
 */
@Composable
fun MushafPageView(
    book: MushafBook,
    number: Int,
    type: MushafType,
    colors: QuranColors,
    modifier: Modifier = Modifier,
    choice: MushafChoice? = null,
    /** What is recited now: it is lit like a chosen ayah and word. */
    recited: MushafChoice? = null,
    tajweed: Tajweed? = null,
    marks: List<Pair<MushafChoice, androidx.compose.ui.graphics.Color>> = emptyList(),
    hidden: (MushafWord) -> Boolean = { false },
    onWord: (MushafWord) -> Unit = {},
    onAyahNumber: (MushafWord) -> Unit = {},
    onEmpty: () -> Unit = {},
    /** Shared by the two pages of an open book, so that they scroll together. */
    scroll: ScrollState = rememberScrollState(),
) {
    val header = ImageBitmap.imageResource(R.drawable.surah_header)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val page = remember(number) { book.layout.page(number) }
        val width = constraints.maxWidth.toFloat()
        val high = constraints.maxHeight.toFloat()
        val edge = with(density) { (if (page.framed) FrameEdge else 0.dp).toPx() }
        val inner = width - 2 * edge
        val plan by produceState<MushafPlan?>(null, number, width, high) {
            value = withContext(Dispatchers.Default) {
                with(density) {
                    // The first two pages are not stretched over a tall screen, and the last short rows of others stay near each other.
                    val room = if (page.framed) minOf(high - 2 * edge, inner * FrameTallest) else high
                    MushafPlanner(type::width).plan(page, inner, room, (if (page.framed) LowestFramedRow else LowestRow).toPx(), (if (page.framed) HighestFramedRow else HighestRow).toPx())
                }
            }
        }
        val p = plan ?: return@BoxWithConstraints
        // The colours of a page are cut once, off the main thread; until then the page is black.
        val coloured by produceState<Map<MushafWord, List<Pair<TajweedSpan, Int>>>>(emptyMap(), p, tajweed, colors.dark) {
            value = if (tajweed == null) emptyMap() else withContext(Dispatchers.Default) {
                p.words.associate { w -> w.word to type.cuts(w.word.text, tajweed.spans(w.word)).map { it to tajweedColor(it.rule, colors.dark) } }.filterValues { it.isNotEmpty() }
            }
        }
        val whole = p.height + 2 * edge
        val touch by rememberUpdatedState<(Offset) -> Unit> { at ->
            val found = p.at(at.x, at.y)
            when {
                found == null -> onEmpty()
                found.isNumber(at.x, type.width(AyahText.numbered("", found.word.number ?: 0)) * found.size) -> onAyahNumber(found.word)
                else -> onWord(found.word)
            }
        }
        Box(Modifier.fillMaxSize().verticalScroll(scroll, enabled = whole > high + 1f).testTag("mushaf_page_$number"), contentAlignment = if (page.framed && whole < high) Alignment.Center else Alignment.TopCenter) {
            Box(Modifier.fillMaxWidth().height(with(density) { whole.toDp() })) {
                if (page.framed) PageFrame(colors)
                val spot = with(density) { edge.roundToInt() }
                Canvas(
                    Modifier.offset { IntOffset(spot, spot) }.size(with(density) { inner.toDp() }, with(density) { p.height.toDp() })
                        .pointerInput(p) { detectTapGestures { touch(it) } },
                ) {
                    marks.forEach { (m, color) -> behind(p, color) { it.isIn(m) } }
                    listOfNotNull(choice, recited).distinctBy { it.surah to it.ayah }.forEach { c -> behind(p, colors.chosen) { it.surah == c.surah && it.ayah == c.ayah } }
                    drawRows(p, book, type, colors, header)
                    drawWords(p, type, colors, listOfNotNull(choice, recited), coloured, hidden)
                }
                Spoken(p, spot, onAyahNumber)
            }
        }
    }
}

private val FrameEdge = 34.dp
private const val FrameTallest = 1.95f
private val LowestRow = 40.dp
private val HighestRow = 62.dp
private val LowestFramedRow = 32.dp
private val HighestFramedRow = 52.dp

private fun MushafWord.isIn(c: MushafChoice) = surah == c.surah && ayah == c.ayah && (c.word == null || c.word == word)

private fun DrawScope.behind(plan: MushafPlan, color: androidx.compose.ui.graphics.Color, chosen: (MushafWord) -> Boolean) {
    plan.marks(chosen).forEach { drawRect(color, Offset(it.left, it.top), Size(it.right - it.left, it.bottom - it.top)) }
}

/** At night the ornaments are a little darker, so they do not shine beside the text. */
internal fun ornamentFilter(colors: QuranColors): ColorFilter? =
    if (colors.ornament >= 1f) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(colors.ornament, colors.ornament, colors.ornament, 1f) })

private fun DrawScope.drawRows(plan: MushafPlan, book: MushafBook, type: MushafType, colors: QuranColors, header: ImageBitmap) {
    plan.rows.forEach { row ->
        val middle = (row.top + row.bottom) / 2
        when (val r = row.row) {
            is MushafRow.Title -> {
                val high = minOf((row.bottom - row.top) * 0.95f, size.width * header.height / header.width)
                val at = IntOffset(0, (middle - high / 2).roundToInt())
                drawImage(header, dstOffset = at, dstSize = IntSize(size.width.roundToInt(), high.roundToInt()), colorFilter = ornamentFilter(colors))
                centred(type.title, book.title(r.surah), middle, high * 0.51f, colors.text)
            }
            MushafRow.Basmala -> centred(type.quran, book.quran[0][0], middle, plan.pageSize * 1.12f, if (plan.page.number == 2) colors.gold else colors.text)
            is MushafRow.Line -> Unit
        }
    }
}

/** The colour of the scheme; at night half way to white, so that it can be read on the dark paper. */
internal fun tajweedColor(rule: TajweedRule, dark: Boolean): Int {
    val c = android.graphics.Color.parseColor(rule.color)
    if (!dark) return c
    fun light(v: Int) = v + (255 - v) * 9 / 20
    return android.graphics.Color.rgb(light(android.graphics.Color.red(c)), light(android.graphics.Color.green(c)), light(android.graphics.Color.blue(c)))
}

private fun DrawScope.centred(paint: TextPaint, text: String, middle: Float, size: Float, color: androidx.compose.ui.graphics.Color) = drawIntoCanvas { canvas ->
    paint.textSize = size
    paint.color = color.toArgb()
    val width = paint.getRunAdvance(text, 0, text.length, 0, text.length, true, text.length)
    canvas.nativeCanvas.drawTextRun(text, 0, text.length, 0, text.length, (this.size.width - width) / 2, middle + size * 0.28f, true, paint)
}

private fun DrawScope.drawWords(plan: MushafPlan, type: MushafType, colors: QuranColors, chosen: List<MushafChoice>, coloured: Map<MushafWord, List<Pair<TajweedSpan, Int>>>, hidden: (MushafWord) -> Boolean) = drawIntoCanvas { canvas ->
    val paint = type.quran
    val native = canvas.nativeCanvas
    plan.words.forEach { w ->
        paint.textSize = w.size
        val baseline = plan.rows[w.row].baseline
        val text = w.word.text
        w.word.number?.let { n ->
            // The number stands at the left end, behind the word.
            val ring = AyahText.numbered("", n)
            paint.color = colors.ring.toArgb()
            native.drawTextRun(ring, 0, ring.length, 0, ring.length, w.left, baseline, true, paint)
        }
        if (hidden(w.word)) return@forEach
        val lit = chosen.any { it.word != null && w.word.isIn(it) }
        val black = (if (lit) colors.word else colors.text).toArgb()
        val spans = if (lit) null else coloured[w.word]
        if (spans == null) {
            paint.color = black
            native.drawTextRun(text, 0, text.length, 0, text.length, w.right - type.width(text) * w.size, baseline, true, paint)
            return@forEach
        }
        // Each part is drawn with the whole word as its surroundings, so the letters keep their joined forms.
        var right = w.right
        fun draw(start: Int, end: Int, color: Int) {
            if (start >= end) return
            right -= type.part(text, start, end) * w.size
            paint.color = color
            native.drawTextRun(text, start, end, 0, text.length, right, baseline, true, paint)
        }
        var at = 0
        spans.forEach { (span, color) -> draw(at, span.start, black); draw(span.start, span.end, color); at = span.end }
        draw(at, text.length, black)
    }
}

/** For a screen reader the page is its ayat, one after the other, each where it stands. */
@Composable
private fun Spoken(plan: MushafPlan, spot: Int, onAyah: (MushafWord) -> Unit) {
    val density = LocalDensity.current
    // Places on the page count from the left. In a page from right to left each box would begin at the right edge and be moved from there,
    // so that one ayah lay over another of its row, and the covered one was never read out.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize()) {
            plan.words.groupBy { it.word.surah to it.word.ayah }.forEach { (place, words) ->
                val first = words.first()
                val row = plan.rows[first.row]
                // The part of the ayah in its first row.
                val left = words.filter { it.row == first.row }.minOf { it.left }
                val text = words.joinToString(" ") { it.word.text } + "، الآية " + place.second
                Box(
                    Modifier.offset { IntOffset(spot + left.roundToInt().coerceAtLeast(0), spot + row.top.roundToInt()) }
                        .size(with(density) { (first.right - left).toDp() }, with(density) { (row.bottom - row.top).toDp() })
                        .semantics { contentDescription = text; onClick { onAyah(first.word); true } },
                )
            }
        }
    }
}
