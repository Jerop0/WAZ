package com.wadhakkir.quran

import com.wadhakkir.core.text.AyahText
import com.wadhakkir.feature.content.data.ContentCatalog
import com.wadhakkir.feature.content.data.DayAyah
import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.quran.domain.QuranQuotes
import com.wadhakkir.feature.quran.domain.QuranReading
import com.wadhakkir.feature.quran.domain.ReadingAyah
import java.io.File
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.notice.NoticeComposerTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The one Quran text of the app (114 suras, 6236 ayat, for the Hafs font) and the display rules of the reader. */
class QuranReadingTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val quran = QuranFile.parse(File(assets, QuranFile.ASSET).readText())
    private val index = MadinahPageIndex.parse(File(assets, MadinahPageIndex.ASSET_PATH).readText())
    private val older by lazy {
        val file = listOf("../backend/data/quran_uthmani.json", "backend/data/quran_uthmani.json").map(::File).first { it.isFile }
        JSONObject(file.readText()).let { o -> (1..114).map { s -> o.getJSONArray(s.toString()).let { a -> List(a.length()) { a.getString(it) } } } }
    }

    private fun ayat(sura: Int) = quran[sura - 1].mapIndexed { i, t -> ReadingAyah(sura, i + 1, t) }

    @Test
    fun theTextIsCompleteAndMatchesTheMadinahAyahCounts() {
        assertEquals(6236, quran.sumOf { it.size })
        (1..114).forEach { assertEquals("sura $it", index.suraAyahCounts[it - 1], quran[it - 1].size) }
    }

    /** The two sources were made apart from each other: the same consonants in every ayah, and only the basmala stands elsewhere. */
    @Test
    fun everyAyahHasTheLettersOfTheOlderText() {
        val basmala = QuranQuotes.strong(quran[0][0])
        for (s in 1..114) quran[s - 1].forEachIndexed { i, text ->
            val old = QuranQuotes.strong(older[s - 1][i])
            assertEquals("$s:${i + 1}", if (i == 0 && QuranReading.hasBasmalaLine(s)) old.removePrefix(basmala) else old, QuranQuotes.strong(text))
        }
    }

    /** An ayah that stands in an older text and is not found is drawn in the text font: its signs change their form, no letter does. */
    @Test
    fun theDisplayRulesChangeNoLetterInAnyAyah() {
        var count = 0
        for (sura in older) for (text in sura) {
            assertEquals(AyahText.letters(text), AyahText.letters(AyahText.forTextFont(text)))
            count++
        }
        assertEquals(6236, count)
    }

    @Test
    fun everyAyahAppearsExactlyOnceInOrderAndOnItsMadinahPage() {
        for (s in 1..114) {
            val pages = QuranReading.pages(s, ayat(s), index)
            assertEquals("sura $s", (1..index.suraAyahCounts[s - 1]).toList(), pages.flatMap { it.ayat.map { a -> a.ayah } })
            pages.forEach { p -> p.ayat.forEach { a -> assertEquals(p.page, index.pageForAyah(s, a.ayah)) } }
        }
    }

    @Test
    fun theBasmalaIsAnAyahOnlyInAlFatihaAndALineElsewhere() {
        assertEquals(setOf(1, 9), (1..114).filterNot(QuranReading::hasBasmalaLine).toSet())
        val basmala = QuranQuotes.strong(quran[0][0])
        for (s in 2..114) assertTrue("sura $s", !QuranQuotes.strong(quran[s - 1][0]).startsWith(basmala))
        assertTrue("27:30 keeps its own", basmala in QuranQuotes.strong(quran[26][29]))
    }

    @Test
    fun aNumberFollowsItsAyahAfterANoBreakSpace() {
        assertEquals("نص\u00A0\u202E٢٨٦\u202C", AyahText.numbered("نص", 286))
    }

    /** «الرحمن الرحيم» stands in six places: the ring has the number that the reference beside it has. */
    @Test
    fun everyQuotedAyahOfTheLibraryHasTheNumberOfItsReference() {
        val names = JSONArray(File(assets, "quran/surahs.json").readText()).let { a -> List(a.length()) { plain(a.getJSONObject(it).getString("name")) } }
        val reference = Regex("^\\s*\\[\\s*(?:سورة )?([^\\]:،]+)[:،] ?(?:الآي(?:ة|ات) )?([0-9٠-٩]+)(?:-([0-9٠-٩]+))?")
        val quotes = QuranQuotes(quran)
        var checked = 0
        for (item in NoticeComposerTest.bundledLibrary().items.values) {
            for (text in listOfNotNull(item.fullPost, item.arabicText, item.line?.ayah)) {
                val pieces = AyahText.pieces(text)
                pieces.forEachIndexed { i, piece ->
                    if (!piece.quran || piece.asWritten != piece.text) return@forEachIndexed
                    val ref = reference.find(pieces.getOrNull(i + 1)?.text.orEmpty().removePrefix("\uFD3E")) ?: return@forEachIndexed
                    val place = quotes.find(piece.text, piece.ayah)
                    val first = ref.groupValues[2].toInt()
                    assertEquals(item.id, first, piece.ayah)
                    assertEquals(item.id, Triple(names.indexOf(plain(ref.groupValues[1])) + 1, first, ref.groupValues[3].toIntOrNull() ?: first), place?.let { Triple(it.surah, it.ayah, it.lastAyah) })
                    checked++
                }
            }
        }
        assertTrue("only $checked", checked >= 230)
    }

    private fun plain(name: String) = name.trim().replace(Regex("[أإآ]"), "ا")

    @Test
    fun ayatClosedByTheirNumbersAreFoundOneByOne() {
        val quotes = QuranQuotes(quran)
        val pieces = AyahText.pieces("قُلْ هُوَ ٱللَّهُ أَحَدٌ ﴿1﴾ ٱللَّهُ ٱلصَّمَدُ ﴿2﴾\nثلاث مرات")
        assertEquals(listOf(112 to 1, 112 to 2), pieces.filter { it.quran }.map { p -> quotes.find(p.text, p.ayah)!!.let { it.surah to it.ayah } })
        assertEquals("\nثلاث مرات", pieces.last().text)
    }

    @Test
    fun theSearchFindsWordsInEverydaySpelling() {
        val quotes = QuranQuotes(quran)
        fun places(words: String) = quotes.search(words).map { it.surah to it.ayah }
        assertEquals(2 to 255, places("الله لا إله إلا هو الحي القيوم").first())
        assertTrue(1 to 2 in places("الحمد لله رب العالمين"))
        assertTrue("joined in the Mushaf", 2 to 21 in places("يا أيها الناس اعبدوا"))
        assertTrue("another spelling", 2 to 3 in places("الصلاة"))
        assertTrue("inside a word", 2 to 3 in places("صلاة"))
        assertEquals(emptyList<Pair<Int, Int>>(), places("كمبيوتر"))
        assertEquals(emptyList<Pair<Int, Int>>(), places(" "))
    }

    @Test
    fun digitsAreArabicExceptInALatinWord() {
        assertEquals("[سورة الفاتحة، الآية ٣]", WaDates.textDigits("[سورة الفاتحة، الآية 3]"))
        assertEquals("صفحة ١٢ من example.com/a1", WaDates.textDigits("صفحة 12 من example.com/a1"))
    }

    @Test
    fun aQuotedAyahIsFoundInAnySpellingAndAnUnclearOneIsNot() {
        val quotes = QuranQuotes(quran)
        val place = quotes.find("قُلْ هُوَ اللَّهُ أَحَدٌ")!!
        assertEquals(112 to 1, place.surah to place.ayah)
        assertEquals(quran[111][0], quotes.read(place).single().text)
        val part = quotes.find("وَتَزَوَّدُوا فَإِنَّ خَيْرَ الزَّادِ التَّقْوَىٰ")!!
        assertEquals(2 to 197, part.surah to part.ayah)
        assertTrue(!quotes.read(part).single().whole)
        assertNull("the name of a sura", quotes.find("الم"))
        assertNull(quotes.find("هذه جملة ليست من القرآن الكريم"))
        for (s in listOf(1, 36, 67, 103)) older[s - 1].drop(1).forEachIndexed { i, text -> assertNotNull("$s:${i + 2}", quotes.find(text)) }
    }

    @Test
    fun everyAyahOfTheDayComesFromThisFile() {
        for (place in ContentCatalog.ayat) {
            val day = DayAyah.of(place, ayat(place.surahNumber).associate { it.ayah to it.text })
            assertNotNull(place.ref, day)
            day!!.parts.forEach { (n, text) -> assertEquals(quran[place.surahNumber - 1][n - 1], text) }
        }
    }
}
