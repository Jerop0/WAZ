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
 * The signs that «سورة» writes inside its texts: {an ayah}, _the explained word_, *a heading*, ¬a footnote¥, and some HTML. They become
 * a look; no word is left out. Of the signs without a partner «{» and «*» stay, and the others, which no reader knows, go away.
 */
object SourceText {
    enum class Kind { PLAIN, AYAH, WORD, HEADING, FOOTNOTE }
    data class Part(val kind: Kind, val text: String)

    private val SIGNS = Regex("\\{([^{}]+)\\}|_([^_\\n]+)_|\\*([^*\\n]+)\\*|¬([^¬¥]+)¥")

    private val LINE = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val TAG = Regex("</?(?:div|p|span|b|i|u|font|strong|em)(?:\\s[^<>]*)?>|(?<![^\\s_])_{3,}", RegexOption.IGNORE_CASE)
    private val ALONE = Regex("[@¬¥_]")

    /** Without HTML and the drawn lines above footnotes. */
    fun tidy(text: String): String = TAG.replace(LINE.replace(text, "\n"), "").replace("&nbsp;", " ").replace("\r", "").trim()

    fun parts(source: String): List<Part> = buildList {
        val text = tidy(source)
        fun plain(piece: String) { ALONE.replace(piece, "").let { if (it.isNotEmpty()) add(Part(Kind.PLAIN, it)) } }
        var from = 0
        for (m in SIGNS.findAll(text)) {
            plain(text.substring(from, m.range.first))
            val i = (1..4).first { m.groups[it] != null }
            add(Part(Kind.entries[i], m.groupValues[i]))
            from = m.range.last + 1
        }
        plain(text.substring(from))
    }

    /** A piece of «القراءات»: a small title such as «عند الوصل», the names of readers, or what they read. */
    data class Block(val kind: BlockKind, val text: String)
    enum class BlockKind { SECTION, NAMES, TEXT }

    // «---{عند الوصل}---» (also «﴿», «[» or nothing), and «@names/text» (four times «@names: text»).
    private val BLOCKS = Regex("-{2,}\\s*[{\\[\uFD3F]([^{}\\[\\]\uFD3E\uFD3F]+)[}\\]\uFD3E]\\s*-{2,}|-{3}([^-{}\\n]+)-{3}|\"?@([^@/:\\n]+)[/:]")

    /** The blocks of a text that has them; a text without these signs is one block. */
    fun blocks(text: String): List<Block> = buildList {
        fun words(piece: String) { if (piece.any { it.isLetterOrDigit() }) add(Block(BlockKind.TEXT, piece.trim())) }
        var from = 0
        for (m in BLOCKS.findAll(text)) {
            words(text.substring(from, m.range.first))
            val title = m.groupValues[1] + m.groupValues[2]
            add(if (title.isNotEmpty()) Block(BlockKind.SECTION, title.trim()) else Block(BlockKind.NAMES, m.groupValues[3].trim()))
            from = m.range.last + 1
        }
        words(text.substring(from))
    }

    /**
     * The pages of a very long text, each of whole paragraphs: a phone that lays out 160,000 letters at once does not answer meanwhile.
     */
    fun pages(text: String, most: Int = LONG_PAGE): List<String> {
        if (text.length <= most) return listOf(text)
        val pages = ArrayList<StringBuilder>()
        for (line in text.split('\n')) {
            if (pages.isEmpty() || pages.last().isNotEmpty() && pages.last().length + line.length > most) pages += StringBuilder(line) else pages.last().append('\n').append(line)
        }
        return pages.map { it.toString() }
    }

    private const val LONG_PAGE = 6_000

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
