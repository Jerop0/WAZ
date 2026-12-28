package com.wadhakkir.policy

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app names the scholar, the book and the number, never a website. Only the credits the licences require stay, and the
 * hadith site on its own page, which asks to be named (the owner's one exception). */
class BundledTextsTest {
    private val main = listOf("src/main", "app/src/main").map(::File).first { it.isDirectory }
    private val website = Regex("(?i)binbaz|islamqa|hadeethenc|shamela|dorar\\.|islamweb|sunnah\\.com|quran\\.com|alifta|youtube|https?://|www\\.")

    @Test
    fun noWebsiteNameInTheBundledTexts() {
        val texts = File(main, "assets").walkTopDown().filter { it.extension in setOf("json", "txt") }
            .filterNot { it.parentFile.name == "licenses" || it.path.replace('\\', '/').endsWith("adhan/catalog.json") || it.name == "NOTICE.txt" || it.path.replace('\\', '/').endsWith("quran/voices/voices.json") || it.name == "surah_titles.json" }.toList()
        assertTrue(texts.size > 8)
        for (f in texts) assertEquals(f.name, null, website.find(f.readText().replace(FOR_CHECKING, ""))?.value)
    }

    @Test
    fun noWebsiteNameInTheTextsOfTheScreens() {
        val arabic = Regex("\"[^\"\\n]*[\\u0600-\\u06FF][^\"\\n]*\"")
        for (f in File(main, "java").walkTopDown().filter { it.extension == "kt" && it.name !in NAMED_BY_THE_OWNER }) {
            for (text in arabic.findAll(f.readText()).map { it.value }) assertEquals(f.name, null, website.find(text)?.value)
        }
    }

    private companion object {
        /** The page of each hadith or chapter on the site, kept in the file for checking and never read by the app. */
        val FOR_CHECKING = Regex("\"(url|chapterApi)\"\\s*:\\s*\"[^\"]*\"")
        val NAMED_BY_THE_OWNER = setOf("HadithSearchScreen.kt", "SettingsScreen.kt", "PauseSigns.kt")
    }
}
