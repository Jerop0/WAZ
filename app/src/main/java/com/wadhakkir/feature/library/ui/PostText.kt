package com.wadhakkir.feature.library.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.ayah
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.text.AyahText
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.data.QuranFile

/** A line that is one quoted ayah and nothing else but its reference: «﴿…﴾ [سورة الحشر، الآية ١٨]». */
internal data class QuotedLine(val piece: AyahText.Piece, val reference: String)

private val AFTER_QUOTE = Regex("^\\uFD3E?\\s*(?:\\[([^\\]]+)\\]|\\(([^)]+)\\))?[\\s.،]*$")
private val SHORT_REFERENCE = Regex("^([^:0-9\\u0660-\\u0669]+?)\\s*:\\s*([0-9\\u0660-\\u0669]+(?:\\s*[-–]\\s*[0-9\\u0660-\\u0669]+)?)$")

internal fun quotedLine(line: String): QuotedLine? {
    if ('\uFD3F' !in line) return null
    val pieces = AyahText.pieces(line.trim())
    val piece = pieces.singleOrNull { it.quran } ?: return null
    val at = pieces.indexOf(piece)
    if (pieces.take(at).joinToString("") { it.text }.trim() != "\uFD3F") return null
    val after = AFTER_QUOTE.find(pieces.drop(at + 1).joinToString("") { it.text }) ?: return null
    val said = after.groupValues[1].ifEmpty { after.groupValues[2] }.trim()
    // «[الحشر: ١٨]» is written out as the other references are.
    val short = SHORT_REFERENCE.find(said)
    val reference = if (short == null) said else {
        val (surah, ayah) = short.destructured
        "سورة ${surah.removePrefix("سورة ")}، " + (if (ayah.any { it == '-' || it == '–' }) "الآيات " else "الآية ") + ayah
    }
    return QuotedLine(piece, WaDates.textDigits(reference))
}

private val REFERENCE_WORDS = Regex("سورة|الآيات|الآية|آية|[\\[\\]():،.\\-–﴿﴾]")

private fun bare(text: String): String = " " + REFERENCE_WORDS.replace(WaDates.digits(text), " ").trim().replace(Regex("\\s+"), " ") + " "

/** True when [text] itself already gives [reference], in whatever way it is written: «[آل عمران: 185]» and «سورة آل عمران، الآية ١٨٥». */
internal fun saysReference(text: String?, reference: String?): Boolean =
    !text.isNullOrBlank() && !reference.isNullOrBlank() && bare(reference).let { it.isNotBlank() && it in bare(text) }

/** An ayah that stands by itself in a text: its words from the Quran file, its number in the ring, and its reference under it. */
@Composable
internal fun QuotedAyahBlock(quote: QuotedLine, asWritten: String, modifier: Modifier = Modifier, size: TextUnit = 21.sp) {
    val context = LocalContext.current
    val ring = WaTheme.colors.ring
    val quotes by produceState(QuranFile.quotes) { value = QuranFile.quotes(context) }
    val shown = remember(quote, quotes, ring) {
        val piece = quote.piece
        val ayat = quotes?.let { q -> q.find(piece.text, piece.ayah)?.let(q::read) }.orEmpty()
        if (ayat.isEmpty()) null
        else buildAnnotatedString {
            ayat.forEachIndexed { i, a ->
                if (i > 0) append(" ")
                val known = piece.ayah == null || ayat.any { it.number == piece.ayah }
                if (i < ayat.lastIndex || a.whole && known && (piece.numbered || piece.ayah != null)) ayah(a.text, a.number, ring) else append(a.text)
            }
        }
    }
    Column(modifier.fillMaxWidth()) {
        if (shown == null && quotes != null) WaReadingText(asWritten.trim())
        else {
            // Until the Quran file is read the place of the ayah is there, and empty.
            if (shown == null) Text(quote.piece.text, style = WaQuranReadingStyle.copy(fontSize = size, lineHeight = 1.85.em), color = Color.Transparent, modifier = Modifier.clearAndSetSemantics {})
            else Text(shown, style = WaQuranReadingStyle.copy(fontSize = size, lineHeight = 1.85.em), color = WaTheme.colors.textPrimary)
            if (quote.reference.isNotEmpty()) Text(quote.reference, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        }
    }
}

/** The whole text of a post. An ayah that has a line of its own gets a thin line at its side. */
@Composable
fun PostText(text: String, modifier: Modifier = Modifier) {
    val parts = remember(text) {
        buildList<Pair<QuotedLine?, String>> {
            val words = StringBuilder()
            fun close() { words.toString().trim('\n').takeIf { it.isNotBlank() }?.let { add(null to it) }; words.clear() }
            text.split('\n').forEach { line ->
                val quote = quotedLine(line)
                if (quote == null) words.append(line).append('\n') else { close(); add(quote to line) }
            }
            close()
        }
    }
    val line = WaTheme.colors.border
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        parts.forEach { (quote, words) ->
            if (quote == null) WaReadingText(words)
            else QuotedAyahBlock(
                quote, words,
                Modifier.drawBehind {
                    val width = 3.dp.toPx()
                    drawRect(line, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f, 0f), Size(width, size.height))
                }.padding(start = 15.dp),
            )
        }
    }
}
