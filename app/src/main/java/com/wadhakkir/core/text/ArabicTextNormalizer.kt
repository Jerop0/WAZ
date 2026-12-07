package com.wadhakkir.core.text

/**
 * Turns text that arrived with HTML markup (e.g. `<br>` in imported hadith) into plain readable text
 * for Compose `Text`. Display-format cleanup only: the WORDING is never changed.
 *
 * - `<br>`, `<br/>`, `<br />` become line breaks; `<p>` paragraph boundaries become a blank line.
 * - Remaining HTML tags are removed. Only real tag syntax (`<` followed by a letter, `/` or `!`) is
 *   touched, so a literal "<" in text survives.
 * - HTML entities are decoded (`&nbsp;` becomes a normal space).
 * - CRLF/CR become LF; NUL/C0 control characters and the BOM are removed. Arabic letters, harakat and
 *   Quranic marks, Arabic punctuation, ZWJ/ZWNJ and the RLM/LRM direction marks are kept.
 * - Runs of spaces/tabs collapse to one, line edges are trimmed, and more than one blank line
 *   collapses to one.
 *
 * Idempotent: normalize(normalize(x)) == normalize(x).
 */
object ArabicTextNormalizer {
    private val BR = Regex("(?i)<\\s*br\\s*/?\\s*>")
    private val P_BOUNDARY = Regex("(?i)<\\s*/\\s*p\\s*>|<\\s*p(?:\\s[^>]*)?>")
    private val TAG = Regex("<[/!]?[A-Za-z][^<>]*>")
    private val NAMED = mapOf(
        "nbsp" to " ", "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
        "laquo" to "«", "raquo" to "»", "hellip" to "…", "ndash" to "–", "mdash" to "—",
        "zwnj" to "‌", "zwj" to "‍", "lrm" to "‎", "rlm" to "‏",
    )
    private val ENTITY = Regex("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z]{2,8});")
    // C0 controls except TAB (\t) and LF (\n), plus DEL and the BOM / zero-width no-break space.
    private val CONTROL = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F\\uFEFF]")
    private val SPACES = Regex("[ \\t\\u00A0]+")
    private val BLANK_LINES = Regex("\\n{3,}")

    /** True when [text] would change: lets callers skip rows that are already clean. */
    fun needsNormalization(text: String?): Boolean = text != null && normalize(text) != text

    fun normalize(text: String): String {
        // Repeat the markup pass until stable: decoding "&lt;br&gt;" yields a tag that the next pass
        // removes, which keeps the function idempotent.
        var current = text
        repeat(3) {
            val next = onePass(current)
            if (next == current) return next
            current = next
        }
        return current
    }

    fun normalizeOrNull(text: String?): String? = text?.let { normalize(it) }

    private fun onePass(input: String): String {
        var s = input.replace("\r\n", "\n").replace('\r', '\n')
        s = decodeEntities(s)
        s = BR.replace(s, "\n")
        s = P_BOUNDARY.replace(s, "\n\n")
        s = TAG.replace(s, "")
        s = CONTROL.replace(s, "")
        s = s.split('\n').joinToString("\n") { line -> SPACES.replace(line, " ").trim() }
        s = BLANK_LINES.replace(s, "\n\n")
        return s.trim()
    }

    private fun decodeEntities(s: String): String = ENTITY.replace(s) { m ->
        val body = m.groupValues[1]
        when {
            body.startsWith("#x") || body.startsWith("#X") -> codePoint(body.substring(2).toIntOrNull(16)) ?: m.value
            body.startsWith("#") -> codePoint(body.substring(1).toIntOrNull()) ?: m.value
            else -> NAMED[body.lowercase()] ?: m.value
        }
    }

    private fun codePoint(cp: Int?): String? {
        if (cp == null || cp == 0 || cp > 0x10FFFF || cp in 0xD800..0xDFFF) return null
        return if (cp == 0xA0) " " else String(Character.toChars(cp))
    }
}
