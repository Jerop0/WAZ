package com.wadhakkir.policy

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the owner took out in 1.1.0 is out: the focus mode, the bundled videos, the old tone, the old fonts and colours. */
class RemovedPartsTest {
    private val main = listOf("src/main", "app/src/main").map(::File).first { it.isDirectory }

    @Test
    fun noFocusModeAndNoBundledVideo() {
        assertFalse(File(main, "java/com/wadhakkir/feature/focus").exists())
        assertFalse(File(main, "assets/videos").exists())
        // Only the film of the guide, recorded on this version, and small.
        val films = main.walkTopDown().filter { it.extension in setOf("mp4", "webm") }.toList()
        assertTrue("$films", films.all { it.path.endsWith("assets/guide/guide.mp4") && it.length() < 3_000_000 })
        val code = File(main, "java").walkTopDown().filter { it.extension == "kt" && it.name != "Migrations.kt" }
        val gone = Regex("FocusSession|FocusForegroundService|feature\\.focus|howto\\.mp4|HOWTO_VIDEO|wa_chime|ibm_plex_sans_arabic_(?:bold|semibold)|amiri_quran")
        for (f in code) assertEquals(f.name, null, gone.find(f.readText())?.value)
        assertFalse("FOCUS" in File(main, "AndroidManifest.xml").readText().uppercase())
    }

    /** The table stays in the database file: nothing the user recorded is dropped. */
    @Test
    fun noMigrationDropsTheFocusSessions() {
        val migrations = File(main, "java/com/wadhakkir/core/data/db/Migrations.kt").readText()
        assertFalse(Regex("DROP TABLE[^\"]*focus_session").containsMatchIn(migrations))
        assertTrue("focus_session" in migrations)
    }
}
