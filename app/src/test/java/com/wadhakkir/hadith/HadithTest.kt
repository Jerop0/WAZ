package com.wadhakkir.hadith

import com.wadhakkir.feature.hadith.data.Answer
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.data.HadithSeeder
import com.wadhakkir.feature.hadith.data.HdithApi
import com.wadhakkir.feature.hadith.domain.HadithDetail
import com.wadhakkir.feature.hadith.domain.HadithLibrary
import com.wadhakkir.feature.hadith.domain.HadithSet
import com.wadhakkir.feature.hadith.domain.HdithBooks
import com.wadhakkir.feature.hadith.domain.HdithJson
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The 80 hadiths of the app, and the search in the hadith encyclopedia. No test here goes to the internet. */
class HadithTest {
    private val main = listOf("src/main", "app/src/main").map(::File).first { it.isDirectory }
    private val file = File(main, "assets/${HadithSeeder.ASSET}").readText()
    private val all = HadithSeeder.parse(file)

    @Test
    fun the80AreLetterByLetterTheOwnersFile() {
        assertEquals(80, all.size)
        val rows = JSONArray(file)
        all.forEachIndexed { i, h -> assertEquals(rows.getJSONObject(i).getString("textAr"), h.textAr) }
        val hash = MessageDigest.getInstance("SHA-256").digest(all.joinToString("\n") { it.textAr }.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals("56294284c449b9d491b932234973b28c3ae7333ac4f95f368d32c3cb2d1be63f", hash)
        assertEquals(listOf(40, 15, 13, 12), HadithSet.entries.map { set -> all.count { HadithSet.of(it) == set } })
        assertTrue(all.all { HadithLibrary.isSahih(it.collectionAr) && HadithLibrary.gradeOf(it) == HadithLibrary.SAHIH && !it.narratorAr.isNullOrBlank() })
        assertEquals(80, all.map { it.hadithKey }.toSet().size)
    }

    @Test
    fun noneOfTheOldCollectionsIsLeft() {
        val old = HadithEntity(collectionAr = "الأربعون النووية", numberAr = "1", textAr = "x")
        assertEquals(all, HadithLibrary.visible(all + old, listOf(old)))
        assertEquals(all, HadithLibrary.visible(all, null))
        val texts = File(main, "assets").walkTopDown().filter { it.extension == "json" }.map { it.readText() }
        assertFalse(texts.any { "الأربعون القدسية" in it })
        assertFalse(File(main, "assets/hadith/hadith.json").exists())
    }

    @Test
    fun theHadithOfTheDayGoesThroughAllOfThem() {
        assertEquals(80, (0L until 80L).map { HadithLibrary.ofTheDay(all, 20_000 + it)!!.hadithKey }.toSet().size)
        assertNull(HadithLibrary.ofTheDay(emptyList(), 1))
    }

    // ---- the encyclopedia ------------------------------------------------------------------------------------------

    @Test
    fun theKnownNumberIsShownAndNeverTheSitesOwn() {
        assertEquals("6021", HdithBooks.knownNumber(HdithBooks.BUKHARI, "5798", "5798 6021 - حَدَّثَنَا"))
        assertEquals("2588", HdithBooks.knownNumber(HdithBooks.MUSLIM, "6689", "2588 6689 - حَدَّثَنَا"))
        assertNull("not certain: no number", HdithBooks.knownNumber(HdithBooks.BUKHARI, "5798", "حَدَّثَنَا"))
        assertEquals("صحيح البخاري، رقم ٦٠٢١", HdithBooks.reference(HdithBooks.BUKHARI, "صحيح البخاري", "6021", "5798"))
        assertEquals("صحيح البخاري", HdithBooks.reference(HdithBooks.BUKHARI, "صحيح البخاري", null, "5798"))
        assertEquals("حَدَّثَنَا عَلِيٌّ، قَالَ", HdithBooks.clean("5798 6021 - حَدَّثَنَا عَلِيٌّ ، قَالَ", "5798"))
    }

    private fun hit(book: Int, number: String?) = JSONObject().put("id", 7).put("book", JSONObject().put("id", book).put("title", "كتاب"))
        .put("number", number ?: JSONObject.NULL).put("excerpt", "نص")

    @Test
    fun sahihIsNeverWrittenOutsideTheTwoSahihs() {
        fun hits(vararg rows: JSONObject) = HdithJson.search(JSONObject().put("data", JSONArray(rows.toList())).toString())
        assertEquals(listOf(true, true, false, false, false), hits(hit(1, "5"), hit(2, "5"), hit(3, "5"), hit(4, "5"), hit(1, null)).map { it.isSahih })
        val other = HadithDetail(1, 4, "جامع الترمذي", "5", null, "نص", emptyList(), emptyList())
        assertEquals(HadithDetail.NO_GRADING, other.gradeAr)
        assertFalse("صحيح" in other.gradeAr)
    }

    @Test
    fun aVerdictIsShownInTheWordsOfItsScholar() {
        val raw = """{"data":[{"text":"نص","narrator":"أبو هريرة","scholar":"الألباني","book":"ضعيف الجامع","page_or_number":"123","verdict":"موضوع"},{"text":"بلا عالم","verdict":"صحيح"}]}"""
        val verdict = HdithJson.verdicts(raw).single()
        assertEquals(listOf("الألباني", "ضعيف الجامع", "123", "موضوع"), listOf(verdict.scholar, verdict.book, verdict.page, verdict.verdict))
    }

    @Test
    fun bothSahihsAreAskedAndABusySiteIsLeftAlone() = runBlocking {
        val asked = mutableListOf<String>()
        var now = 0L
        var status = 200
        val api = HdithApi("https://x", { now }) { url ->
            synchronized(asked) { asked += url }
            HdithApi.Response(status, "20", """{"data":[]}""")
        }
        assertTrue(api.search("البر", everywhere = false, page = 1) is Answer.Ok)
        assertEquals(setOf("book_id=1", "book_id=2"), asked.map { Regex("book_id=\\d+").find(it)!!.value }.toSet())
        asked.clear()
        api.search("البر", everywhere = true, page = 1)
        assertFalse(asked.single().contains("book_id"))
        status = 429
        assertEquals(20, (api.check("كلمات من الحديث") as Answer.Busy).seconds)
        asked.clear()
        now = 5_000
        assertEquals(15, (api.check("كلمات من الحديث") as Answer.Busy).seconds)
        assertTrue("no request before the site allows it", asked.isEmpty())
    }

    @Test
    fun withoutInternetTheAnswerSaysSo() = runBlocking {
        assertEquals(Answer.Offline, HdithApi("https://x", { 0L }) { throw IOException() }.check("كلمات"))
    }

    /** An answer of الدرر السنية is never kept: the page and its reader know no file, no database and no settings. */
    @Test
    fun nothingOfAnAnswerIsWritten() {
        val stores = Regex("SharedPreferences|DataStore|dataStore|FileOutputStream|writeText|openFileOutput|Dao\\b|rememberSaveable\\s*\\{\\s*mutableStateOf<(Asked|HadithDetail|Verdict)")
        for (name in listOf("data/HdithApi.kt", "domain/Hdith.kt", "ui/HadithSearchScreen.kt")) {
            assertNull(name, stores.find(File(main, "java/com/wadhakkir/feature/hadith/$name").readText())?.value)
        }
    }
}
