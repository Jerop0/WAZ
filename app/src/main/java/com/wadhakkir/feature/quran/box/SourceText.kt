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

    /** A piece of «القراءات»: a small title such as «عند الوصل», the names of readers, or what they read. */
    data class Block(val kind: BlockKind, val text: String)
    enum class BlockKind { SECTION, NAMES, TEXT }

    // «---{عند الوصل}---» (once also «﴿»), and «@names/text».
    private val BLOCKS = Regex("-{2,}\\s*[{\uFD3F]([^{}\uFD3E\uFD3F]+)[}\uFD3E]\\s*-{2,}|@([^@/\\n]+)/")

    /** The blocks of a text that has them; a text without these signs is one block. */
    fun blocks(text: String): List<Block> = buildList {
        fun words(piece: String) { if (piece.any { it.isLetterOrDigit() }) add(Block(BlockKind.TEXT, piece.trim())) }
        var from = 0
        for (m in BLOCKS.findAll(text)) {
            words(text.substring(from, m.range.first))
            add(if (m.groups[1] != null) Block(BlockKind.SECTION, m.groupValues[1].trim()) else Block(BlockKind.NAMES, m.groupValues[2].trim()))
            from = m.range.last + 1
        }
        words(text.substring(from))
    }

    /** The same words for copying and sharing: the ayah in its brackets, and no other sign. */
    fun plain(text: String): String = blocks(text).takeIf { b -> b.any { it.kind != BlockKind.TEXT } }?.joinToString("\n") { plainPart(it.text) } ?: plainPart(text)

    private fun plainPart(text: String): String = parts(text).joinToString("") { if (it.kind == Kind.AYAH) "﴿${it.text}﴾" else it.text }

    fun styled(text: String, quotes: QuranQuotes?, accent: Color, quiet: Color, ring: Color): AnnotatedString = buildAnnotatedString {
        for (p in parts(text)) when (p.kind) {
            Kind.PLAIN -> append(withAyat(p.text, quotes, ring))
            Kind.AYAH -> withStyle(SpanStyle(color = accent)) { append(withAyat("﴿${p.text}﴾", quotes, ring)) }
            Kind.WORD, Kind.HEADING -> withStyle(SpanStyle(color = accent)) { append(withAyat(p.text, quotes, ring)) }
            Kind.FOOTNOTE -> withStyle(SpanStyle(color = quiet, fontSize = 14.sp)) { append(withAyat(p.text, quotes, ring)) }
        }
    }
}
