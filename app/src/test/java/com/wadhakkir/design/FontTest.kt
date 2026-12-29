package com.wadhakkir.design

import com.wadhakkir.core.text.AyahText
import com.wadhakkir.feature.quran.data.QuranFile
import java.io.DataInputStream
import java.io.File
import java.nio.ByteBuffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Three fonts, nothing above weight 500 or under 14 sp, no colour outside the theme, and every sign the app shows is in its font. */
class FontTest {
    private val main = listOf("src/main", "app/src/main").map(::File).first { it.isDirectory }
    private val sources get() = listOf("main", "direct", "play").flatMap { File(main.parentFile, it).walkTopDown().filter { f -> f.extension == "kt" }.toList() }

    @Test
    fun nothingIsBolderThanMedium() {
        val weights = Regex("FontWeight\\.(?!Normal|Medium)\\w+|SemiBold|Typeface\\.BOLD|StyleSpan|textStyle=\"bold\"")
        for (f in sources) assertEquals(f.name, null, weights.find(f.readText())?.value)
        File(main, "res").walkTopDown().filter { it.extension == "xml" }.forEach { assertEquals(it.name, null, weights.find(it.readText())?.value) }
        assertEquals(setOf("hafs_20.ttf", "wazaker_naskh.ttf", "ibm_plex_sans_arabic_regular.ttf", "ibm_plex_sans_arabic_medium.ttf"), File(main, "res/font").list()!!.toSet())
    }

    @Test
    fun noScreenWritesAColourOrASizeUnderFourteen() {
        val theme = "designsystem"
        for (f in sources.filterNot { theme in it.path }) {
            val text = f.readText()
            assertEquals(f.name, null, Regex("Color\\(0x[0-9A-Fa-f]+|Color\\.(?!(?:Transparent|Unspecified)\\b)[A-Z]\\w+|\\bBrush\\.|\\.shadow\\(").find(text)?.value)
            assertEquals(f.name, null, Regex("(?<![\\d.])(\\d|1[0-3])(\\.\\d+)?\\.sp\\b").find(text)?.value)
        }
        val sizes = Regex("(?:text|title)\\((\\d+\\.\\d+),").findAll(File(main, "java/com/wadhakkir/core/$theme/theme/Type.kt").readText()).map { it.groupValues[1].toDouble() }.toList()
        assertTrue(sizes.size > 20 && sizes.all { it >= 14.0 })
    }

    @Test
    fun theMushafFontHasEverySignOfTheQuranFile() {
        val quran = QuranFile.parse(File(main, "assets/${QuranFile.ASSET}").readText())
        val shown = quran.flatten().flatMap { it.toSet() }.toSet() + AyahText.numbered("", 1234567890).toSet() - setOf('\u202E', '\u202C')
        assertEquals(emptySet<Char>(), shown - signsOf("hafs_20.ttf"))
    }

    @Test
    fun theTextFontsHaveEverySignOfTheStoredTexts() {
        val signs = signsOf("wazaker_naskh.ttf") intersect (signsOf("ibm_plex_sans_arabic_regular.ttf") intersect signsOf("ibm_plex_sans_arabic_medium.ttf"))
        // Never drawn: English names for the search of a city, and what the display rules replace.
        val replaced = setOf('\u2022', '\u200F', '\u200E')
        val oldForms = Regex("[\uFB50-\uFD3D\uFD50-\uFDCF\uFE70-\uFEFC]")
        for (path in listOf("adhkar/adhkar.json", "adhkar/hisn_full.json", "adhkar/benefits.json", "adhkar/meanings.json", "fasting/guide.json", "fasting/sources.json",
            "hadith/hadith_80.json", "hadith/types.json", "worship/library.json", "prayer_learning/lessons.json", "quran/surahs.json")) {
            val text = oldForms.replace(strings(File(main, "assets/$path").readText()), "")
            val missing: Set<Char> = text.toSet().filter { it.code > 0x7F && it !in signs && it !in replaced }.toSet()
            assertEquals(path, emptySet<Char>(), missing)
        }
    }

    private fun strings(json: String): String = buildString {
        fun walk(v: Any?) {
            when (v) {
                is JSONObject -> v.keys().forEach { walk(v.get(it)) }
                is JSONArray -> (0 until v.length()).forEach { walk(v.get(it)) }
                is String -> append(v)
            }
        }
        walk(if (json.trimStart().startsWith("[")) JSONArray(json) else JSONObject(json))
    }

    /** The characters of the font's own table (cmap, formats 4 and 12). */
    private fun signsOf(name: String): Set<Char> {
        val file = File(main, "res/font/$name")
        val b = ByteBuffer.wrap(DataInputStream(file.inputStream()).use { it.readBytes() })
        fun u16(at: Int) = b.getShort(at).toInt() and 0xFFFF
        val table = (0 until u16(4)).map { 12 + 16 * it }.first { at -> String(ByteArray(4) { b.get(at + it) }) == "cmap" }.let { b.getInt(it + 8) }
        val out = HashSet<Char>()
        for (i in 0 until u16(table + 2)) {
            val t = table + b.getInt(table + 4 + 8 * i + 4)
            when (u16(t)) {
                4 -> {
                    val n = u16(t + 6)
                    for (s in 0 until n / 2) {
                        val end = u16(t + 14 + 2 * s)
                        val start = u16(t + 16 + n + 2 * s)
                        val delta = u16(t + 16 + 2 * n + 2 * s)
                        val at = t + 16 + 3 * n + 2 * s
                        val offset = u16(at)
                        for (c in start..end) {
                            if (c == 0xFFFF) continue
                            val glyph = if (offset == 0) (c + delta) and 0xFFFF else u16(at + offset + 2 * (c - start))
                            if (glyph != 0) out += c.toChar()
                        }
                    }
                }
                12 -> for (g in 0 until b.getInt(t + 12)) {
                    val at = t + 16 + 12 * g
                    for (c in b.getInt(at)..b.getInt(at + 4)) if (c <= 0xFFFF) out += c.toChar()
                }
            }
        }
        return out
    }
}
