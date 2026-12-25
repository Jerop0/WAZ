package com.wadhakkir.policy

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app names the scholar, the book and the number, never a website. Only the credits the licences require stay. */
class BundledTextsTest {
    private val main = listOf("src/main", "app/src/main").map(::File).first { it.isDirectory }
    private val website = Regex("(?i)binbaz|islamqa|hadeethenc|shamela|dorar\\.|islamweb|sunnah\\.com|quran\\.com|alifta|youtube|https?://|www\\.")

    @Test
    fun noWebsiteNameInTheBundledTexts() {
        val texts = File(main, "assets").walkTopDown().filter { it.extension in setOf("json", "txt") }
            .filterNot { it.parentFile.name == "licenses" || it.path.replace('\\', '/').endsWith("adhan/catalog.json") || it.name == "NOTICE.txt" }.toList()
        assertTrue(texts.size > 8)
        for (f in texts) assertEquals(f.name, null, website.find(f.readText())?.value)
    }

    @Test
    fun noWebsiteNameInTheTextsOfTheScreens() {
        val arabic = Regex("\"[^\"\\n]*[\\u0600-\\u06FF][^\"\\n]*\"")
        for (f in File(main, "java").walkTopDown().filter { it.extension == "kt" }) {
            for (text in arabic.findAll(f.readText()).map { it.value }) assertEquals(f.name, null, website.find(text)?.value)
        }
    }
}
