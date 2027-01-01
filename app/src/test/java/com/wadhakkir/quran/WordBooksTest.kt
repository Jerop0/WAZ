package com.wadhakkir.quran

import com.wadhakkir.feature.quran.box.BoxLine
import com.wadhakkir.feature.quran.box.BoxLines
import com.wadhakkir.feature.quran.box.BoxTab
import com.wadhakkir.feature.quran.box.PlaceOnMap
import com.wadhakkir.feature.quran.box.SourceText
import com.wadhakkir.feature.quran.box.WordKeys
import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.mushaf.BundledBook
import com.wadhakkir.feature.quran.mushaf.BundledTexts
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import com.wadhakkir.feature.quran.mushaf.NoteAnswer
import com.wadhakkir.feature.quran.mushaf.PackAnswer
import com.wadhakkir.feature.quran.mushaf.QuranNote
import com.wadhakkir.feature.quran.mushaf.QuranTextsClient
import com.wadhakkir.feature.quran.mushaf.QuranWork
import com.wadhakkir.feature.quran.mushaf.SourcePlaces
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The books that lie in the app: every word of the Quran has its own text in the four books, and it is the text of that word. */
class WordBooksTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val quran = QuranFile.parse(File(assets, QuranFile.ASSET).readText())
    private val layout = MushafLayout(quran, File(assets, "quran/mushaf_lines.json").readText())
    private val books = HashMap<QuranWork, BundledBook>()
    private fun book(work: QuranWork) = books.getOrPut(work) { BundledBook(File(assets, BundledBook.assetOf(work)).readBytes(), keep = 1_000) }
    private val texts = BundledTexts(layout, ::book)
    private fun text(work: QuranWork, surah: Int, ayah: Int, word: Int = 1): String? = (texts.note(work, surah, ayah, word) as? NoteAnswer.Found)?.note?.text
    /** The source's answers of 29 December 2026, asked word by word: an independent witness for the files of whole books. */
    private val sample by lazy { JSONObject(GZIPInputStream(javaClass.getResourceAsStream("/quran/words_sample.json.gz")!!).bufferedReader().use { it.readText() }) }

    private fun everyWord(use: (surah: Int, ayah: Int, word: Int, text: String) -> Unit) = quran.forEachIndexed { s, ayat ->
        ayat.indices.forEach { a -> layout.words(s + 1, a + 1).forEachIndexed { w, word -> use(s + 1, a + 1, w + 1, word) } }
    }

    @Test
    fun everyWordHasItsOwnTextInTheFourBooks() {
        for (work in BoxLines.PARTS) {
            assertEquals(77_430, book(work).places)
            var words = 0
            everyWord { s, a, w, word ->
                val found = texts.note(work, s, a, w) as? NoteAnswer.Found
                assertTrue("${work.id} $s:$a:$w $word", found != null && found.note.text.isNotBlank() && found.note.word == word && "مركز تفسير" in found.note.book)
                val plain = SourceText.plain(found!!.note.text)
                assertFalse("${work.id} $s:$a:$w $plain", SIGNS.containsMatchIn(plain))
                words++
            }
            assertEquals(77_430, words)
        }
    }

    /** «التصريف» writes the word it is about between brackets, or only names a particle: with a shift of one place this would fail at once. */
    @Test
    fun theTextsStandAtTheirOwnWords() {
        var named = 0
        everyWord { s, a, w, word ->
            if (Regex("\\{([^}]+)\\}").findAll(text(QuranWork.TASREEF, s, a, w)!!).any { WordKeys.exact(it.groupValues[1]) in WordKeys.exact(word) || WordKeys.close(it.groupValues[1]) in WordKeys.close(word) }) named++
        }
        assertTrue("$named", named > 75_000)
    }

    @Test
    fun theFilesSayWhatTheSourceAnsweredWordByWord() {
        fun same(t: String) = t.filter { it.isLetterOrDigit() }
        val works = mapOf("meaning-word-oldv" to QuranWork.MEANING, "eerab-word" to QuranWork.EERAB, "word-tasreef" to QuranWork.TASREEF, "word-qeraat" to QuranWork.QERAAT)
        for ((slug, work) in works) {
            val rows = sample.getJSONObject(slug)
            assertTrue(rows.length() > 400)
            for (place in rows.keys()) {
                val (s, a, w) = place.split(':').map { it.toInt() }
                val (word, answer) = rows.getJSONArray(place).let { it.getString(0) to it.getString(1) }
                assertTrue("$slug $place", WordKeys.same(word, layout.word(s, a, w)!!))
                assertEquals("$slug $place", same(answer), same(text(work, s, a, w)!!))
            }
        }
    }

    @Test
    fun theWordsThatTheOwnerNamed() {
        fun wordOf(surah: Int, ayah: Int, letters: String) = layout.words(surah, ayah).indexOfFirst { WordKeys.same(it, letters) } + 1
        for ((surah, ayah) in listOf(2 to 13, 2 to 142)) assertTrue(text(QuranWork.MEANING, surah, ayah, wordOf(surah, ayah, "السُّفَهَاءُ"))!!.startsWith("ضعاف العقول والرأي"))
        assertEquals("من يتصرفون عن جهل أو نقصان دين.", text(QuranWork.MEANING, 4, 5, wordOf(4, 5, "السُّفَهَاءَ")))
        // «مَا لِيَ» is two words in the source: both keep their text, and the words after them keep their own.
        for (work in BoxLines.PARTS) for ((surah, ayah, word) in listOf(Triple(27, 20, 4), Triple(36, 22, 1))) {
            val sections = SourceText.blocks(text(work, surah, ayah, word)!!).filter { it.kind == SourceText.BlockKind.SECTION }.map { it.text }
            assertEquals("${work.id} $surah", listOf(if (surah == 27) "مَا" else "وَمَا", "لِيَ"), sections.filter { it != "عند الوصل" })
        }
        assertEquals("طائر رقيق المنقار له قنزعة على رأسه.", text(QuranWork.MEANING, 27, 20, 7))
        assertEquals("خلقني.", text(QuranWork.MEANING, 36, 22, 5))
        assertEquals(listOf(4, 6, 2, 3), listOf(SourcePlaces.word(27, 20, 4), SourcePlaces.word(27, 20, 5), SourcePlaces.word(36, 22, 1) + 1, SourcePlaces.word(36, 22, 2)))
    }

    @Test
    fun aRareBookIsSilentWhereItHasNothing() {
        fun count(work: QuranWork): Int { var n = 0; everyWord { s, a, w, _ -> if (text(work, s, a, w) != null) n++ }; return n }
        assertEquals(483, count(QuranWork.PICTURE))
        assertEquals(129, count(QuranWork.PLACE))
        assertEquals(16_582, count(QuranWork.RASM))
        everyWord { s, a, w, _ ->
            text(QuranWork.RASM, s, a, w)?.let { assertFalse("$s:$a:$w $it", it == "-" || Regex("\\[\\d+\\]").containsMatchIn(it)) }
            text(QuranWork.PLACE, s, a, w)?.let { assertNotNull("$s:$a:$w", PlaceOnMap.of(it)) }
        }
    }

    @Test
    fun everyAyahAndEverySurahHasItsText() {
        assertEquals(6_236 to 114, book(QuranWork.MOKHTASAR).places to book(QuranWork.MAQASED).places)
        quran.forEachIndexed { s, ayat ->
            assertTrue(text(QuranWork.MAQASED, s + 1, 1)!!.isNotBlank())
            ayat.indices.forEach { a -> text(QuranWork.MOKHTASAR, s + 1, a + 1).let { assertTrue("${s + 1}:${a + 1}", it != null && !SIGNS.containsMatchIn(SourceText.plain(it))) } }
        }
        assertEquals("تنظيم المجتمع المسلم وبناء علاقاته، وحفظ الحقوق، والحث على الجهاد، وإبطال دعوى قتل المسيح.", text(QuranWork.MAQASED, 4, 1))
    }

    @Test
    fun aBookThatWasCutOffIsNotRead() {
        val bytes = File(assets, BundledBook.assetOf(QuranWork.MAQASED)).readBytes()
        assertThrows(IOException::class.java) { BundledBook(bytes.copyOf(bytes.size - 1)) }
        assertThrows(IOException::class.java) { BundledBook(byteArrayOf(1, 2, 3)) }
    }

    @Test
    fun wordsThatOnlyLookAlikeAreNotJoined() {
        assertFalse(WordKeys.same("أُمِّيُّونَ", "ٱصۡبِرُواْ"))
        assertTrue("a sad that is read as a sin", WordKeys.same("وَيَبْسُطُ", layout.word(2, 245, 14)!!))
        assertTrue(WordKeys.same("اللَّيْلِ", "ٱلَّيۡلِ"))
        assertTrue(WordKeys.same("رَحْمَةَ", "رَحۡمَتَ"))
    }

    @Test
    fun theSignsOfTheSourceBecomeALookAndNoWordIsLost() {
        fun bare(t: String) = t.filter { it.isLetterOrDigit() }
        for (work in BoxLines.PARTS) everyWord { s, a, w, _ -> if (a == 1) text(work, s, a, w)!!.let { assertEquals("${work.id} $s:$a:$w", bare(it), bare(SourceText.plain(it))) } }
        val blocks = SourceText.blocks("@ابن كثير/قرأ بصلة هاء الضمير.@باقي الرواة/قرؤوا بقصر الصلة.\n---{عند الوصل}---\nلا خلاف\n---[عند وصل السورة]---\n\"@ورش عن نافع: قرأ بالنقل")
        assertEquals(listOf("NAMES", "TEXT", "NAMES", "TEXT", "SECTION", "TEXT", "SECTION", "NAMES", "TEXT"), blocks.map { it.kind.name })
        assertEquals("عند الوصل", blocks[4].text)
        assertEquals("نزول السورة\nسورة طه مكية ينظر: الإتقان، وهي", SourceText.plain("<div dir=\"rtl\">نزول&nbsp;السورة<br>سورة طه مكية ¬ينظر: الإتقان¥، وهي</div>\n__________"))
        assertTrue("«الطير: اسم جنس» already names it", WordKeys.standsAlone("ضعاف العقول") && !WordKeys.standsAlone("الطير: اسم جنس") && !WordKeys.standsAlone("---{مَا}---\nاسم"))
    }

    @Test
    fun aVeryLongTextIsReadInPagesOfWholeParagraphs() {
        val text = (1..400).joinToString("\n") { "الفقرة $it " + "ن".repeat(it) }
        val pages = SourceText.pages(text, 6_000)
        assertEquals(text, pages.joinToString("\n"))
        assertTrue("${pages.map { it.length }}", pages.size > 10 && pages.all { it.length <= 6_000 })
        assertEquals(listOf("قصير\n\nنص"), SourceText.pages("قصير\n\nنص"))
        assertEquals("a paragraph is never broken", 2, SourceText.pages("أ".repeat(9_000) + "\n" + "ب".repeat(10), 6_000).size)
    }

    private fun packOf(vararg lines: String) = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(lines.joinToString("\n").toByteArray()) } }.toByteArray()

    @Test
    fun aPackedSurahAnswersWithoutInternetAndSaysWhatItDoesNotKnow() = runBlocking {
        var answer: (String?) -> PackAnswer = { throw IOException("down") }
        var asked = 0
        val folder = Files.createTempDirectory("packs").toFile()
        val client = QuranTextsClient(folder, "https://example.test/api/v1", { _, tag -> asked++; answer(tag) }) { throw IOException("down") }
        suspend fun ayah(n: Int) = client.note(QuranWork.SAADI, 2, n, 1, 22)
        fun head(complete: Boolean, none: String = "") = """{"work":"saadi","part":"2","book":"تفسير السعدي","publisher":"م","complete":$complete,"none":[$none]}"""
        val second = """{"p":"2:142","t":"قد \"اشتملت\"\nالآية"}"""
        assertFalse(client.bringPack(QuranWork.SAADI, 2))
        assertEquals(NoteAnswer.Silent, ayah(142))
        answer = { PackAnswer(200, packOf(head(true), second).copyOf(60), null) }
        assertFalse("a file that was cut off is not kept", client.bringPack(QuranWork.SAADI, 2))
        assertEquals(NoteAnswer.Silent, ayah(142))
        answer = { PackAnswer(200, packOf(head(false, "\"2:143\""), second), "\"one\"") }
        assertTrue(client.bringPack(QuranWork.SAADI, 2))
        assertEquals("قد \"اشتملت\"\nالآية", (ayah(142) as NoteAnswer.Found).note.text)
        assertEquals("تفسير السعدي", (ayah(142) as NoteAnswer.Found).note.book)
        assertEquals("known to have nothing", NoteAnswer.Nothing, ayah(143))
        assertEquals("not brought yet is not «nothing here»", NoteAnswer.Silent, ayah(144))
        val before = asked
        assertTrue(client.bringPack(QuranWork.SAADI, 2))
        assertEquals("not asked again at once", before, asked)
        File(folder, "packs/saadi-2.gz").setLastModified(System.currentTimeMillis() - 7L * 3_600_000L)
        answer = { tag -> assertEquals("\"one\"", tag); PackAnswer(200, packOf(head(true), second), null) }
        assertTrue(client.bringPack(QuranWork.SAADI, 2))
        assertEquals("the surah is complete now", NoteAnswer.Nothing, ayah(144))
    }

    @Test
    fun aPageAndASurahLieInTheFileOfTheWholeBook() {
        assertEquals("p7" to "all", QuranWork.FAWAED.key(2, 38, 1, 7) to QuranWork.FAWAED.part(2))
        assertEquals("2" to "all", QuranWork.NAMES.key(2, 38, 1, 7) to QuranWork.NAMES.part(2))
        assertEquals("2:38" to "2", QuranWork.SAADI.key(2, 38, 1, 7) to QuranWork.SAADI.part(2))
    }

    @Test
    fun noEmptyTabIsShownAndTheBooksOfTheAppNeedNoServer() {
        assertEquals(listOf("المعنى", "الإعراب", "التصريف", "القراءات"), BoxLines.PARTS.map { it.labelAr })
        assertTrue(BoxLines.PARTS.all { it.isBundled })
        val word = BoxLines.of(BoxTab.WORD, 2)
        assertEquals("in airplane mode from the first day", listOf("maani", "eerab", "tasreef", "qeraat", BoxLine.Count.id), BoxLines.shown(word, emptyMap(), null).map { it.id })
        val found = NoteAnswer.Found(QuranNote("نص", "", "كتاب", "", ""))
        assertTrue(BoxLines.shown(word, mapOf("rasm" to found), null).any { it.id == "rasm" })
        assertFalse(BoxLines.shown(word, mapOf("rasm" to NoteAnswer.Nothing), null).any { it.id == "rasm" })
        val ayah = BoxLines.of(BoxTab.AYAH, 2)
        assertEquals(listOf("mokhtasar"), BoxLines.shown(ayah, emptyMap(), null).map { it.id })
        assertTrue(BoxLines.waitsForInternet(ayah, emptyMap(), null))
        assertEquals(listOf("mokhtasar", "saadi", BoxLine.Translation.id), BoxLines.shown(ayah, emptyMap(), setOf("saadi", "nozool")).map { it.id })
        assertEquals("a book that does not answer is not an empty tab", listOf("mokhtasar", BoxLine.Translation.id), BoxLines.shown(ayah, mapOf("saadi" to NoteAnswer.Silent), setOf("saadi")).map { it.id })
        assertTrue(BoxLines.waitsForInternet(ayah, mapOf("saadi" to NoteAnswer.Silent), setOf("saadi")))
        assertFalse(BoxLines.waitsForInternet(ayah, mapOf("saadi" to found), setOf("saadi")))
        assertNull("the box of a word never asks for a book to be chosen", BoxLines.PARTS.firstOrNull { it.place != QuranWork.Place.WORD })
    }

    private companion object {
        val SIGNS = Regex("[@¬¥{}_<>]|---")
    }
}
