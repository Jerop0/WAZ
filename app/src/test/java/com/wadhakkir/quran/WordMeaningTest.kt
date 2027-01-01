package com.wadhakkir.quran

import com.wadhakkir.feature.quran.box.BoxLine
import com.wadhakkir.feature.quran.box.BoxLines
import com.wadhakkir.feature.quran.box.BoxTab
import com.wadhakkir.feature.quran.box.SourceText
import com.wadhakkir.feature.quran.box.WordKeys
import com.wadhakkir.feature.quran.box.WordMeaning
import com.wadhakkir.feature.quran.box.WordMeanings
import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import com.wadhakkir.feature.quran.mushaf.NoteAnswer
import com.wadhakkir.feature.quran.mushaf.PackAnswer
import com.wadhakkir.feature.quran.mushaf.QuranNote
import com.wadhakkir.feature.quran.mushaf.QuranNotes
import com.wadhakkir.feature.quran.mushaf.QuranTextsClient
import com.wadhakkir.feature.quran.mushaf.QuranWork
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** «المعنى» is about the touched word, or says that it is about the ayah. The files are answers of the sources of 29 December 2026. */
class WordMeaningTest {
    private val quran = QuranFile.parse(File(listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }, QuranFile.ASSET).readText())
    private fun words(surah: Int, ayah: Int) = MushafLayout.wordsOf(quran[surah - 1][ayah - 1])
    private fun file(name: String) = JSONObject(GZIPInputStream(javaClass.getResourceAsStream("/quran/$name")!!).bufferedReader().use { it.readText() })
    private val seraj by lazy { file("seraj.json.gz") }
    private val sample by lazy { file("words_sample.json.gz") }
    private fun found(text: String, book: String = "كتاب") = NoteAnswer.Found(QuranNote(text, "", book, "", ""))
    private fun letters(t: String) = WordKeys.close(t.replace(" ", ""))

    @Test
    fun everyEntryOfTheBookGoesToItsOwnWords() {
        var explained = 0
        val lost = ArrayList<String>()
        for (place in seraj.keys()) {
            val (s, a) = place.split(':').map { it.toInt() }
            val words = words(s, a)
            val entries = WordMeanings.entries(seraj.getString(place), words)
            entries.filter { it.places.isEmpty() }.forEach { lost += "$place ${it.phrase}" }
            // What a word gets holds its letters.
            entries.filter { e -> e.places.none { r -> words.subList(r.first - 1, r.last).any { '\u06DC' in it } } }.forEach { e -> e.places.forEach { r -> assertEquals("$place ${e.phrase}", e.phrase.split(' ').joinToString("", transform = WordKeys::close), words.subList(r.first - 1, r.last).joinToString("", transform = WordKeys::close)) } }
            explained += words.indices.count { WordMeanings.about(entries, it + 1).isNotEmpty() }
        }
        assertEquals("every entry has its word", emptyList<String>(), lost)
        assertTrue("$explained words", explained >= 8_540)
    }

    @Test
    fun wordsThatOnlyLookAlikeAreNotJoined() {
        assertTrue(WordKeys.places("وَمَاوَاكُمْ", words(45, 34)).single().let { words(45, 34)[it.first - 1] } == "وَمَأۡوَىٰكُمُ")
        assertFalse(WordKeys.same("أُمِّيُّونَ", "ٱصۡبِرُواْ"))
        assertTrue("a sad that is read as a sin", WordKeys.same("وَيَبْسُطُ", words(2, 245)[13]))
        assertTrue("and the same word in its own spelling", WordKeys.same(words(52, 37).last(), words(52, 37).last()))
        assertTrue(WordKeys.same("اللَّيْلِ", "ٱلَّيۡلِ"))
        assertTrue(WordKeys.same("رَحْمَةَ", "رَحۡمَتَ"))
        assertTrue(letters("يَا أَيُّهَا") == letters("يَٰٓأَيُّهَا"))
    }

    @Test
    fun everyWordOfTheSampleAnswersForOurWord() {
        for (book in sample.keys()) {
            val rows = sample.getJSONObject(book)
            for (place in rows.keys()) {
                val (s, a, w) = place.split(':').map { it.toInt() }
                val (word, text) = rows.getJSONArray(place).let { it.getString(0) to it.getString(1) }
                assertTrue("$book $place $word", WordKeys.same(word, words(s, a)[w - 1]))
                if (book == "meaning-word-oldv") assertTrue("$place has a meaning", text.isNotBlank())
            }
        }
        val oldv = sample.getJSONObject("meaning-word-oldv")
        listOf("2:142:2", "7:155:21", "36:1:1").forEach { assertTrue(it, oldv.has(it)) }
        assertTrue("السفهاء", oldv.getJSONArray("2:142:2").getString(1).startsWith("ضعاف العقول"))
    }

    @Test
    fun theBookOfAllWordsStandsFirstAndTheRareWordsBelow() {
        val words = words(2, 142)
        val answers = mapOf("seraj" to found("السُّفَهَاءُ: ضعاف العقول.", "السراج"), "maani" to found("جمع سفيه.", "معاني الكلمات"))
        assertEquals(listOf("معاني الكلمات", "السراج"), (WordMeanings.of(answers, null, words, 2) as WordMeaning.Own).texts.map { it.book })
        assertEquals("the neighbour has only the other book", listOf("معاني الكلمات"), (WordMeanings.of(answers, null, words, 3) as WordMeaning.Own).texts.map { it.book })
        assertEquals("switched off", listOf("السراج"), (WordMeanings.of(answers, setOf("seraj"), words, 2) as WordMeaning.Own).texts.map { it.book })
    }

    @Test
    fun withoutAMeaningTheAyahSpeaksUnderItsOwnName() {
        val words = words(2, 2)
        val seraj = found("لِّلْمُتَّقِينَ: من جعلوا بينهم وبين عذاب الله وقاية.")
        var answers = mapOf<String, NoteAnswer>("seraj" to seraj)
        assertEquals(WordMeaning.Loading, WordMeanings.of(answers, null, words, 2))
        assertFalse("the second book is asked first", WordMeanings.needsAyah(answers, null, words, 2))
        answers = answers + ("maani" to NoteAnswer.Nothing)
        assertTrue(WordMeanings.needsAyah(answers, null, words, 2))
        assertFalse("a word with its own meaning needs none", WordMeanings.needsAyah(answers, null, words, words.size))
        answers = answers + ("moyassar" to found("ذلك القرآن…"))
        val shown = WordMeanings.of(answers, null, words, 2) as WordMeaning.OfAyah
        assertEquals(listOf(words.size..words.size), shown.others.single().places)
        assertEquals(WordMeaning.Offline, WordMeanings.of(mapOf("seraj" to NoteAnswer.Silent, "maani" to NoteAnswer.Silent), null, words, 2))
        assertEquals("not an empty book, and not the ayah", WordMeaning.Offline, WordMeanings.of(mapOf("seraj" to NoteAnswer.Nothing, "maani" to NoteAnswer.Silent), null, words, 2))
    }

    @Test
    fun aWordThatStandsTwiceHasTheEntryOfItsTurn() {
        val words = listOf("قَالَ", "نَعَمۡ", "ثُمَّ", "قَالَ")
        val two = WordMeanings.entries("قَالَ: الأول.\nقَالَ: الثاني.", words)
        assertEquals(listOf("الأول."), WordMeanings.about(two, 1).map { it.text })
        assertEquals(listOf("الثاني."), WordMeanings.about(two, 4).map { it.text })
        val three = WordMeanings.entries("قَالَ: أ.\nقَالَ: ب.\nقَالَ: ج.", words)
        assertEquals("not sure: all of them", 3, WordMeanings.about(three, 1).size)
        assertEquals("a line without a word belongs to the one above", "أ.\nتتمة", WordMeanings.entries("قَالَ: أ.\nتتمة", words).single().text)
    }

    @Test
    fun readingsHaveNoSignsAndLoseNoWord() {
        fun bare(t: String) = t.filter { it.isLetterOrDigit() || it.isWhitespace() }.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString("")
        for (book in listOf("word-qeraat", "eerab-word", "word-tasreef", "meaning-word-oldv")) {
            val rows = sample.getJSONObject(book)
            assertTrue("$book: ${rows.length()}", rows.length() >= 190)
            for (place in rows.keys()) {
                val text = rows.getJSONArray(place).getString(1)
                val plain = SourceText.plain(text)
                assertEquals("$book $place", bare(text), bare(plain))
                assertFalse("$book $place $plain", Regex("[@{}]|---").containsMatchIn(plain))
            }
        }
        val blocks = SourceText.blocks("@ابن كثير/قرأ بصلة هاء الضمير.@باقي الرواة/قرؤوا بقصر الصلة.\n---{عند الوصل}---\nلا خلاف")
        assertEquals(listOf("NAMES", "TEXT", "NAMES", "TEXT", "SECTION", "TEXT"), blocks.map { it.kind.name })
        assertEquals("عند الوصل", blocks[4].text)
    }

    @Test
    fun theWordsOfAnAyahAreAskedOnceAndSilenceIsNotEmptiness() = runBlocking {
        val asked = ArrayList<String>()
        var answer: () -> Pair<Int, String> = { throw IOException("down") }
        val client = QuranTextsClient(Files.createTempDirectory("words").toFile(), "https://example.test/api/v1") { asked += it; answer() }
        suspend fun ask(word: Int) = client.note(QuranWork.MAANI, 2, 142, word, 22)
        assertEquals(NoteAnswer.Silent, ask(2))
        answer = { 200 to """{"book":"معاني الكلمات","words":[{"n":2,"word":"السُّفَهَاءُ","text":"ضعاف العقول"}]}""" }
        assertEquals("ضعاف العقول", (ask(2) as NoteAnswer.Found).note.text)
        assertEquals(NoteAnswer.Nothing, ask(3))
        assertEquals("https://example.test/api/v1/quran-words/maani/2/142", asked.last())
        assertEquals(2, asked.size)
        assertEquals("السُّفَهَاءُ", QuranNotes.words(answer().second).getValue(2).word)
    }

    private fun packOf(vararg lines: String) = java.io.ByteArrayOutputStream().also { o -> java.util.zip.GZIPOutputStream(o).use { it.write(lines.joinToString("\n").toByteArray()) } }.toByteArray()

    @Test
    fun aPackedSurahAnswersWithoutInternetAndSaysWhatItDoesNotKnow() = runBlocking {
        var answer: (String?) -> PackAnswer = { throw IOException("down") }
        var asked = 0
        val folder = Files.createTempDirectory("packs").toFile()
        val client = QuranTextsClient(folder, "https://example.test/api/v1", { _, tag -> asked++; answer(tag) }) { throw IOException("down") }
        suspend fun word(n: Int) = client.note(QuranWork.MAANI, 2, 142, n, 22)
        fun head(complete: Boolean, none: String = "") = """{"work":"maani","part":"2","book":"معاني الكلمات","publisher":"م","complete":$complete,"none":[$none]}"""
        val second = """{"p":"2:142:2","w":"السُّفَهَاءُ","t":"ضعاف \"العقول\"\nوالرأي"}"""
        assertFalse(client.bringPack(QuranWork.MAANI, 2))
        assertEquals(NoteAnswer.Silent, word(2))
        answer = { PackAnswer(200, packOf(head(true), second).copyOf(60), null) }
        assertFalse("a file that was cut off is not kept", client.bringPack(QuranWork.MAANI, 2))
        assertEquals(NoteAnswer.Silent, word(2))
        answer = { PackAnswer(200, packOf(head(false, "\"2:142:3\""), second), "\"one\"") }
        assertTrue(client.bringPack(QuranWork.MAANI, 2))
        assertEquals("ضعاف \"العقول\"\nوالرأي", (word(2) as NoteAnswer.Found).note.text)
        assertEquals("معاني الكلمات", (word(2) as NoteAnswer.Found).note.book)
        assertEquals("known to have nothing", NoteAnswer.Nothing, word(3))
        assertEquals("not brought yet is not «nothing here»", NoteAnswer.Silent, client.note(QuranWork.MAANI, 2, 143, 1, 22))
        val before = asked
        assertTrue(client.bringPack(QuranWork.MAANI, 2))
        assertEquals("not asked again at once", before, asked)
        File(folder, "packs/maani-2.gz").setLastModified(System.currentTimeMillis() - 7L * 3_600_000L)
        answer = { tag -> assertEquals("\"one\"", tag); PackAnswer(200, packOf(head(true), second), null) }
        assertTrue(client.bringPack(QuranWork.MAANI, 2))
        assertEquals("the surah is complete now", NoteAnswer.Nothing, client.note(QuranWork.MAANI, 2, 143, 1, 22))
        assertEquals(setOf(2), client.words(QuranWork.MAANI, 2, 142)!!.keys)
    }

    @Test
    fun aPageAndASurahLieInTheFileOfTheWholeBook() {
        assertEquals("p7" to "all", QuranWork.FAWAED.key(2, 38, 1, 7) to QuranWork.FAWAED.part(2))
        assertEquals("2" to "all", QuranWork.NAMES.key(2, 38, 1, 7) to QuranWork.NAMES.part(2))
        assertEquals("2:38" to "2", QuranWork.SAADI.key(2, 38, 1, 7) to QuranWork.SAADI.part(2))
    }

    @Test
    fun theFourPartsKeepTheirPlace() {
        assertEquals(listOf("المعنى", "الإعراب", "التصريف", "القراءات"), BoxLines.PARTS.map { it.labelAr })
        assertEquals(listOf("seraj", "maani", "eerab"), BoxLines.asked(listOf(BoxLines.MEANING, BoxLine.Text(QuranWork.EERAB))).map { it.id })
        assertTrue("one of its two books is enough", BoxLines.isOn(BoxLines.MEANING, setOf("maani")))
        assertFalse(BoxLines.isOn(BoxLines.MEANING, setOf("eerab")))
        assertTrue("never hidden for a word that is not in the book", BoxLines.MEANING in BoxLines.shown(BoxLines.of(BoxTab.WORD, 2), mapOf("seraj" to NoteAnswer.Nothing), null))
    }
}
