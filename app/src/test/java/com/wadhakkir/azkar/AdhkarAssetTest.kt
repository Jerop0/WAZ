package com.wadhakkir.azkar

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the bundled adhkar against the morning/evening mix-ups found in review. Every rule here
 * comes from the source's own wording (its stated counts and its "إذا أصبح / إذا أمسى" qualifiers).
 */
class AdhkarAssetTest {
    private fun asset(): JSONArray {
        val f = listOf("src/main/assets/adhkar/adhkar.json", "app/src/main/assets/adhkar/adhkar.json")
            .map(::File).first { it.isFile }
        return JSONArray(f.readText())
    }

    private fun strip(t: String) = t.replace(Regex("[\\u064B-\\u0652\\u0670\\u0640]"), "")

    private fun section(id: String): List<Pair<String, Int>> {
        val arr = asset()
        val o = (0 until arr.length()).map { arr.getJSONObject(it) }.first { it.getString("id") == id }
        val items = o.getJSONArray("items")
        return (0 until items.length()).map { items.getJSONObject(it).let { j -> strip(j.getString("text")) to j.getInt("count") } }
    }

    @Test
    fun allFiveSectionsArePresentAndNonEmpty() {
        for (id in listOf("morning", "evening", "sleep", "mosque_enter", "mosque_exit")) {
            assertTrue(id, section(id).isNotEmpty())
        }
    }

    @Test
    fun eveningNeverContainsMorningOnlyItemsOrMorningVerbForms() {
        for ((text, _) in section("evening")) {
            assertFalse("morning-only item in evening: $text", text.contains("إذا أصبح"))
            assertFalse("morning form in evening: $text", text.startsWith("((أصبحنا") || text.contains("اللهم إني أصبحت"))
        }
        // The three items the source restricts to the morning.
        val evening = section("evening").joinToString("\n") { it.first }
        assertFalse(evening.contains("عدد خلقه"))
        assertFalse(evening.contains("علما نافعا"))
    }

    @Test
    fun morningNeverContainsEveningOnlyItems() {
        assertEquals(23, section("morning").size)
        assertEquals(21, section("evening").size)
        assertTrue(section("evening").none { it.first.contains("...") })
        for ((text, _) in section("morning")) assertFalse("evening-only item in morning: $text", text.contains("إذا أمسى"))
    }

    @Test
    fun statedRepeatCountsMatchTheCountField() {
        val stated = mapOf("ثلاث مرات" to 3, "أربع مرات" to 4, "سبع مرات" to 7, "عشر مرات" to 10, "مائة مرة" to 100)
        for (id in listOf("morning", "evening")) {
            for ((text, count) in section(id)) {
                val normalized = text.replace("ثلاثَ", "ثلاث").replace("مرّات", "مرات").replace("مرات", "مرات")
                stated.entries.firstOrNull { normalized.contains("(" + it.key) }?.let { (phrase, n) ->
                    assertEquals("$id: \"$phrase\" in $text", n, count)
                }
            }
        }
    }
}
