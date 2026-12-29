package com.wadhakkir.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.theme.WaNaskhFontFamily
import com.wadhakkir.core.designsystem.theme.WaQuranFontFamily
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.designsystem.theme.WaUiFontFamily
import com.wadhakkir.core.text.AyahText
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.domain.QuranQuotes

/** An ayah in the mushaf font, with its number in the ring the font draws. [text] comes from the Quran file. */
@Composable
fun WaAyah(text: String, number: Int?, modifier: Modifier = Modifier, style: TextStyle = WaQuranReadingStyle, color: Color = WaTheme.colors.textPrimary, textAlign: TextAlign? = null) {
    val ring = WaTheme.colors.ring
    val shown = remember(text, number, ring) { buildAnnotatedString { if (number == null) append(text) else ayah(text, number, ring) } }
    Text(shown, modifier = modifier, style = style, color = color, textAlign = textAlign)
}

/** The words of an ayah, then its number. The font draws the ring around the digits. */
fun AnnotatedString.Builder.ayah(text: String, number: Int, ring: Color) {
    append(text)
    withStyle(SpanStyle(color = ring)) { append(AyahText.numbered("", number)) }
}

/**
 * Ordinary words, with every ayah between ﴿ and ﴾ drawn from the Quran file in the mushaf font. An ayah that [quotes] cannot
 * find keeps its own letters, in the naskh font. Null: the file has not been read yet, and the place of the ayah stays empty,
 * because an ayah is never shown in another font.
 */
fun withAyat(text: String, quotes: QuranQuotes?, ring: Color): AnnotatedString = buildAnnotatedString {
    // The round bullet is the only sign of the stored texts that the text font does not have.
    AyahText.pieces(text.replace('\u2022', '\u00B7')).forEach { piece ->
        val place = if (piece.quran) quotes?.find(piece.text, piece.ayah) else null
        val ayat = place?.let(quotes!!::read).orEmpty()
        // The ring never says another number than the reference beside it.
        val agrees = piece.ayah == null || piece.ayah == place?.ayah || piece.ayah == place?.lastAyah
        if (ayat.isEmpty()) {
            val words = WaDates.textDigits(if (piece.quran) AyahText.forTextFont(piece.asWritten) else piece.text)
            if (!piece.quran) append(words)
            else withStyle(SpanStyle(color = if (quotes == null) Color.Transparent else Color.Unspecified, fontFamily = WaNaskhFontFamily)) { append(words) }
        } else {
            withStyle(SpanStyle(fontFamily = WaQuranFontFamily)) {
                ayat.forEachIndexed { i, a ->
                    if (i > 0) append(" ")
                    // Between two ayat the number parts them; at the end it stands only where the quotation had one.
                    if (i < ayat.lastIndex || piece.numbered && a.whole && agrees) ayah(a.text, a.number, ring) else append(a.text)
                }
            }
        }
    }
}

/** Long text with vowel marks, for example a post, a hadith or a dhikr. */
@Composable
fun WaReadingText(text: String, modifier: Modifier = Modifier, style: TextStyle = WaReadingStyle, color: Color = WaTheme.colors.textPrimary, textAlign: TextAlign? = null, maxLines: Int = Int.MAX_VALUE) {
    val context = LocalContext.current
    val ring = WaTheme.colors.ring
    val shown by produceState(remember(text, ring) { withAyat(text, QuranFile.quotes, ring) }, text, ring) {
        value = withAyat(text, QuranFile.quotes, ring)
        if ('\uFD3F' in text && QuranFile.quotes == null) value = withAyat(text, QuranFile.quotes(context), ring)
    }
    // The words of an ayah take the Hafs font by themselves; what stands around them, the brackets too, has the font of the text.
    val around = if (style.fontFamily == WaQuranFontFamily) style.copy(fontFamily = WaUiFontFamily) else style
    Text(shown, modifier = modifier, style = around, color = color, textAlign = textAlign, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** A ring that fills clockwise, with [content] inside it. */
@Composable
fun WaRing(fraction: Float, size: Dp, line: Dp, modifier: Modifier = Modifier, filled: Boolean = false, content: @Composable BoxScope.() -> Unit = {}) {
    val track = WaTheme.colors.border
    val done = WaTheme.colors.accent
    val inside = WaTheme.colors.card
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val width = line.toPx()
            val start = Offset(width / 2, width / 2)
            val arc = Size(this.size.width - width, this.size.height - width)
            if (filled) drawCircle(inside, radius = arc.width / 2)
            drawArc(track, 0f, 360f, false, start, arc, style = Stroke(width))
            if (fraction > 0f) drawArc(done, -90f, 360f * fraction.coerceAtMost(1f), false, start, arc, style = Stroke(width, cap = StrokeCap.Round))
        }
        content()
    }
}

/** The smallest height of anything that is tapped. */
val TouchTarget = 48.dp
