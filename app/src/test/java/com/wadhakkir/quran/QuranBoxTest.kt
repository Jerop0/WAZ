package com.wadhakkir.quran

import com.wadhakkir.feature.quran.box.BoxLine
import com.wadhakkir.feature.quran.box.BoxLines
import com.wadhakkir.feature.quran.box.BoxTab
import com.wadhakkir.feature.quran.box.PauseSign
import com.wadhakkir.feature.quran.box.PauseSigns
import com.wadhakkir.feature.quran.box.PlaceOnMap
import com.wadhakkir.feature.quran.box.QuranBookInfo
import com.wadhakkir.feature.quran.box.SourceText
import com.wadhakkir.feature.quran.box.WordPlaces
import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.mushaf.MushafChoice
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import com.wadhakkir.feature.quran.mushaf.MushafWord
import com.wadhakkir.feature.quran.mushaf.NoteAnswer
import com.wadhakkir.feature.quran.mushaf.QuranNote
import com.wadhakkir.feature.quran.mushaf.QuranNotes
import com.wadhakkir.feature.quran.mushaf.QuranTextsClient
import com.wadhakkir.feature.quran.mushaf.QuranWork
import com.wadhakkir.feature.quran.mushaf.QuranWorks
import com.wadhakkir.feature.quran.mushaf.Tajweed
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The texts of the boxes: whole, under their own book, and never about another word. */
class QuranBoxTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val quran = QuranFile.parse(File(assets, QuranFile.ASSET).readText())
    private fun note(text: String, word: String = "") = QuranNote(text, word, "كتاب", "", "")

    @Test
    fun theSignsOfASourceBecomeALookAndNoWordIsLost() {
        val text = "*عنوان*\nقال _تعاظم_ في {ٱلۡمُلۡكُ} ¬حاشية¥ ثم _ وحدها"
        assertEquals(
            listOf(SourceText.Kind.HEADING, SourceText.Kind.PLAIN, SourceText.Kind.WORD, SourceText.Kind.PLAIN, SourceText.Kind.AYAH, SourceText.Kind.PLAIN, SourceText.Kind.FOOTNOTE, SourceText.Kind.PLAIN),
            SourceText.parts(text).map { it.kind },
        )
        assertEquals("عنوان\nقال تعاظم في ﴿ٱلۡمُلۡكُ﴾ حاشية ثم _ وحدها", SourceText.plain(text))
        assertEquals("نص بلا علامات", SourceText.plain("نص بلا علامات"))
    }

    @Test
    fun anAnswerAboutAnotherWordIsNotShown() {
        assertTrue(QuranNotes.isAbout(note("", "طَائِفَةٌ"), "طَآئِفَةٞ"))
        assertFalse(QuranNotes.isAbout(note("", "المؤمنين"), "طَآئِفَةٞ"))
        assertFalse("without a word", QuranNotes.isAbout(note("x"), "طَآئِفَةٞ"))
    }

    @Test
    fun aSilentSourceIsSaidAndWhatCameIsKept() = runBlocking {
        val folder = Files.createTempDirectory("texts").toFile()
        var asked = 0
        var answer: () -> Pair<Int, String> = { throw IOException("down") }
        val client = QuranTextsClient(folder, "https://example.test/api/v1") { asked++; answer() }
        suspend fun ask() = client.note(QuranWork.SAADI, 2, 3, 1, 2)
        assertEquals(NoteAnswer.Silent, ask())
        answer = { 503 to "" }
        assertEquals(NoteAnswer.Silent, ask())
        answer = { 404 to "<html>not found</html>" }
        assertEquals("a server that does not know the address says nothing about the book", NoteAnswer.Silent, ask())
        answer = { 404 to """{"error":"nothing_here"}""" }
        assertEquals(NoteAnswer.Nothing, ask())
        answer = { throw IOException("down") }
        assertEquals("an empty place is known without internet too", NoteAnswer.Nothing, ask())
        // After a month the book is asked again.
        folder.walk().single { it.extension == "none" }.setLastModified(System.currentTimeMillis() - 31L * 86_400_000L)
        answer = { 200 to """{"something":"else"}""" }
        assertEquals("an answer without the text is not an empty book", NoteAnswer.Silent, ask())
        answer = { 200 to """{"content":"نص كامل","aya_number":3}""" }
        assertEquals("نص كامل", (ask() as NoteAnswer.Found).note.text)
        val before = asked
        answer = { throw IOException("down") }
        assertEquals("from the phone", "نص كامل", (ask() as NoteAnswer.Found).note.text)
        assertEquals(before, asked)
    }

    @Test
    fun aLongBookComesFromItsSourceAndFromOurServerWhenThatIsSilent() = runBlocking {
        val asked = ArrayList<String>()
        var answers: Map<String, Pair<Int, String>> = emptyMap()
        val client = QuranTextsClient(Files.createTempDirectory("direct").toFile(), "https://ours.test/api/v1") { at -> asked += at; answers.entries.firstOrNull { it.key in at }?.value ?: throw IOException("down") }
        answers = mapOf("surahapp.com/api/v1/aya/tafsir-saadi/2/3" to (200 to """{"content":"من المصدر"}"""))
        val note = (client.note(QuranWork.SAADI, 2, 3, 1, 2) as NoteAnswer.Found).note
        assertEquals("من المصدر", note.text)
        assertTrue(note.book, "تفسير السعدي" in note.book && "مركز تفسير" in note.book)
        assertEquals("our server was not needed", 1, asked.size)
        answers = mapOf("surahapp.com" to (500 to ""), "ours.test/api/v1/quran-text/katheer/2/3" to (200 to """{"text":"من خادمنا","book":"تفسير ابن كثير"}"""))
        assertEquals("من خادمنا", (client.note(QuranWork.KATHEER, 2, 3, 1, 2) as NoteAnswer.Found).note.text)
        answers = mapOf("page/fawaed-page/7" to (200 to """{"page_number":7,"content":["• الأولى","• الثانية"]}"""), "sura/makiyu_madaniu_Falih/20" to (200 to """{"content":"مكية"}"""))
        assertEquals("• الأولى\n• الثانية", (client.note(QuranWork.FAWAED, 2, 38, 1, 7) as NoteAnswer.Found).note.text)
        assertEquals("مكية", (client.note(QuranWork.MAKKI_LATER, 20, 1, 1, 312) as NoteAnswer.Found).note.text)
        asked.clear()
        answers = emptyMap()
        assertEquals("kept on the phone", "من المصدر", (client.note(QuranWork.SAADI, 2, 3, 1, 2) as NoteAnswer.Found).note.text)
        assertEquals(0, asked.size)
        // The books of QuranEnc are asked from our server only.
        assertEquals(NoteAnswer.Silent, client.note(QuranWork.MOYASSAR, 2, 3, 1, 2))
        assertEquals(listOf("https://ours.test/api/v1/quran-text/moyassar/2/3"), asked)
    }

    @Test
    fun aLineWithoutContentOrSwitchedOffIsNotShown() {
        val lines = BoxLines.of(BoxTab.AYAH, 24)
        assertEquals(listOf("المختصر", "الميسر", "السعدي", "ابن كثير", "البغوي", "الطبري", "النزول", "غريب القرآن", "التجويد", "الإعراب", "إعراب مفصل", "الترجمة"), lines.map { it.labelAr })
        val long = listOf("saadi", "katheer", "baghawy", "tabary", "tajweed", "eerab-aya", "eerab-full")
        assertFalse(BoxLines.shown(lines, mapOf("nozool" to NoteAnswer.Nothing), null).any { it.id == "nozool" })
        assertFalse("a rare book waits until it has a text", BoxLines.shown(lines, emptyMap(), null).any { it.id == "nozool" })
        assertEquals("what our server gives waits for its list", listOf("mokhtasar") + long, BoxLines.shown(lines, emptyMap(), null).map { it.id })
        assertEquals(listOf("mokhtasar", "moyassar") + long + BoxLine.Translation.id, BoxLines.shown(lines, emptyMap(), setOf("moyassar")).map { it.id })
        assertEquals("one long book is asked for at a time", listOf("katheer", "mokhtasar", "moyassar", "nozool", "seraj", BoxLine.Translation.id), BoxLines.first(lines, "katheer").map { it.id })
        assertTrue(BoxLines.of(BoxTab.SURAH, 17).any { it.id == QuranWork.MAKKI.id })
        assertTrue(BoxLines.of(BoxTab.SURAH, 18).any { it.id == QuranWork.MAKKI_LATER.id })
    }

    @Test
    fun theListOfTheServerIsRead() {
        val works = QuranWorks.parse("""{"works":[{"work":"saadi"}],"translations":[{"key":"english_rwwad","title":"الإنجليزية","language":"en","version":"1.0.22"}]}""")
        assertEquals(setOf("saadi"), works.on)
        assertEquals("english_rwwad", works.translations.single().key)
    }

    @Test
    fun everyTajweedRuleStandsInsideItsWord() {
        val tajweed = Tajweed.parse(File(assets, Tajweed.ASSET).readText())
        assertEquals(8, tajweed.legend.size)
        var spans = 0
        quran.forEachIndexed { s, ayat ->
            ayat.forEachIndexed { a, text ->
                MushafLayout.wordsOf(text).forEachIndexed { w, word ->
                    val found = tajweed.spans(MushafWord(s + 1, a + 1, w + 1, word, null))
                    found.forEach { assertTrue("${s + 1}:${a + 1}:${w + 1}", it.start in 0 until it.end && it.end <= word.length) }
                    found.filter { it.drawn }.zipWithNext().forEach { (x, y) -> assertTrue("${s + 1}:${a + 1}:${w + 1} overlaps", x.end <= y.start) }
                    // The drawn parts begin at a letter, so no vowel mark is drawn alone.
                    found.filter { it.drawn }.forEach { assertFalse(Tajweed.isMark(word[it.start])) }
                    spans += found.size
                }
            }
        }
        assertEquals(62_488, spans)
    }

    @Test
    fun theTextHasTheSixSignsOfPausing() {
        val all = quran.flatten().joinToString("")
        PauseSign.entries.forEach { assertTrue(it.nameAr, it.sign in all) }
        assertFalse("no «لا»", '\u06D9' in all)
        assertEquals(PauseSign.BETTER_STOP, PauseSigns.inside("كَلِمَةٌۗ"))
        assertNull(PauseSigns.inside("كَلِمَةٌ"))
    }

    @Test
    fun theSameWordIsCountedWithoutItsPauseSign() {
        val places = WordPlaces.places(quran, "ٱللَّهِ")
        assertEquals(places, WordPlaces.places(quran, "ٱللَّهِۚ"))
        assertTrue(places.size > 500 && MushafChoice(1, 1, 2) in places)
    }

    @Test
    fun aPlaceIsReadFromTheAddressOfTheSource() {
        assertEquals(23.77202541 to 38.7897766, PlaceOnMap.of("https://earth.google.com/web/@23.77202541,38.7897766,106.95a,150.8d,35y"))
        assertEquals(28.48765776 to 35.00328582, PlaceOnMap.of("https://earth.google.com/web/28.48765776,35.00328582,246.15931105"))
        assertNull(PlaceOnMap.of("نص"))
    }

    @Test
    fun everyBookThatIsShownIsInTheReferences() {
        val books = QuranBookInfo.parse(File(assets, QuranBookInfo.ASSET).readText())
        assertEquals(QuranBookInfo.USED, books.map { it.slug }.toSet())
    }
}
