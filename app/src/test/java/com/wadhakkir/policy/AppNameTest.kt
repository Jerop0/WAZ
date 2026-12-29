package com.wadhakkir.policy

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The name is WaZaker wherever a person can read it; «وَذَكِّر» stands only inside the picture of the logo. */
class AppNameTest {
    private val main = listOf("src", "app/src").map(::File).first { File(it, "main").isDirectory }
    private val marks = Regex("[\u064B-\u0652\u0670]")
    private val latin = Regex("(?<!com\\.)wa-?dhakkir", RegexOption.IGNORE_CASE)

    @Test
    fun noTextOfTheAppHasTheOlderName() {
        val old = ArrayList<String>()
        listOf("main/java", "direct/java", "play/java").map { File(main, it) }.flatMap { it.walk().filter { f -> f.extension == "kt" } }.forEach { f ->
            f.readLines().forEachIndexed { i, line ->
                if ("وَذَكِّر" in line) old += "${f.name}:${i + 1}"
                // Words between quotation marks: a name in Latin letters followed by a space or alone would be read by a person.
                Regex("\"([^\"]*[\u0600-\u06FF][^\"]*)\"").findAll(line).filter { latin.containsMatchIn(it.groupValues[1]) }.forEach { old += "${f.name}:${i + 1}" }
            }
        }
        File(main, "main/res").walk().filter { it.extension == "xml" }.forEach { f -> if ("وذكر" in marks.replace(f.readText(), "")) old += f.name }
        assertEquals(emptyList<String>(), old)
    }

    @Test
    fun whatHoldsTheDataOfThePhoneKeepsItsName() {
        val gradle = File(main.parentFile ?: File("."), "build.gradle.kts").takeIf { it.isFile } ?: File("app/build.gradle.kts")
        assertTrue("applicationId = \"com.wadhakkir\"" in gradle.readText())
        assertTrue("<string name=\"app_name\" translatable=\"false\">WaZaker</string>" in File(main, "main/res/values/strings.xml").readText())
    }
}
