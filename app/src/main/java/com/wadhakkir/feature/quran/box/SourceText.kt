package com.wadhakkir.feature.quran.box

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.wadhakkir.core.designsystem.component.withAyat
import com.wadhakkir.feature.quran.domain.QuranQuotes

/**
 * The signs that «سورة» writes inside its texts: {an ayah}, _the explained word_, *a heading*, ¬a footnote¥. They become a look;
 * no word is left out, and a sign without its partner stays as it is written.
 */
object SourceText {
    enum class Kind { PLAIN, AYAH, WORD, HEADING, FOOTNOTE }
    data class Part(val kind: Kind, val text: String)

    private val SIGNS = Regex("\\{([^{}]+)\\}|_([^_\\n]+)_|\\*([^*\\n]+)\\*|¬([^¬¥]+)¥")

    fun parts(text: String): List<Part> = buildList {
        var from = 0
        for (m in SIGNS.findAll(text)) {
            if (m.range.first > from) add(Part(Kind.PLAIN, text.substring(from, m.range.first)))
            val i = (1..4).first { m.groups[it] != null }
            add(Part(Kind.entries[i], m.groupValues[i]))
            from = m.range.last + 1
        }
        if (from < text.length) add(Part(Kind.PLAIN, text.substring(from)))
    }

    /** The same words for copying and sharing: the ayah in its brackets, and no other sign. */
    fun plain(text: String): String = parts(text).joinToString("") { if (it.kind == Kind.AYAH) "﴿${it.text}﴾" else it.text }

    fun styled(text: String, quotes: QuranQuotes?, accent: Color, quiet: Color, ring: Color): AnnotatedString = buildAnnotatedString {
        for (p in parts(text)) when (p.kind) {
            Kind.PLAIN -> append(withAyat(p.text, quotes, ring))
            Kind.AYAH -> withStyle(SpanStyle(color = accent)) { append(withAyat("﴿${p.text}﴾", quotes, ring)) }
            Kind.WORD, Kind.HEADING -> withStyle(SpanStyle(color = accent)) { append(withAyat(p.text, quotes, ring)) }
            Kind.FOOTNOTE -> withStyle(SpanStyle(color = quiet, fontSize = 14.sp)) { append(withAyat(p.text, quotes, ring)) }
        }
    }
}
