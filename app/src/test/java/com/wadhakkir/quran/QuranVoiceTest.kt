package com.wadhakkir.quran

import com.wadhakkir.feature.quran.data.QuranFile
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.quran.mushaf.MushafLayout
import com.wadhakkir.feature.quran.voice.Heard
import com.wadhakkir.feature.quran.voice.Reciters
import com.wadhakkir.feature.quran.voice.Repeat
import com.wadhakkir.feature.quran.voice.StopAfter
import com.wadhakkir.feature.quran.voice.VoiceQueue
import com.wadhakkir.feature.quran.voice.WordTimes
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is heard, in which order, and which word is lit. */
class QuranVoiceTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val index = MadinahPageIndex.parse(File(assets, MadinahPageIndex.ASSET_PATH).readText())
    private val reciters = Reciters.parse(File(assets, "quran/voices/voices.json").readText())

    @Test
    fun theFirstReciterHasTheTimeOfEveryWordOfItsAyat() {
        val layout = MushafLayout(QuranFile.parse(File(assets, QuranFile.ASSET).readText()), File(assets, MushafLayout.ASSET).readText())
        val times = WordTimes.parse(File(assets, "quran/voices/${Reciters.FIRST}.json").readText())
        assertEquals(6205, times.count)
        var short = 0
        for (s in 1..114) for (a in 1..index.suraAyahCounts[s - 1]) times.of(s, a)?.let { t ->
            assertEquals("$s:$a", layout.wordCount(s, a), t.words)
            for (w in 1..t.words) assertTrue("$s:$a:$w", t.start(w) <= t.end(w) && (w == 1 || t.start(w) >= t.end(w - 1)))
            short += (1..t.words).count { !t.canPlay(it) }
        }
        assertEquals("words too short to be offered alone", 22, short)
    }

    @Test
    fun aFileThatWasReplacedLightsNoWord() {
        val t = WordTimes.parse("""{"1:1":[100,500,510,900]}""").of(1, 1)!!
        assertNull(t.wordAt(50))
        assertEquals(listOf(1, 1, 2, 2), listOf(100L, 505, 510, 2000).map { t.wordAt(it) })
        assertTrue(t.fits(1000, 2))
        assertFalse("shorter than its times", t.fits(700, 2))
        assertFalse("another count of words", t.fits(1000, 3))
    }

    @Test
    fun everyReciterHasAnAddressForAnAyah() {
        assertEquals(11, reciters.size)
        assertEquals("https://everyayah.com/data/Husary_64kbps/024005.mp3", reciters.first { it.id == Reciters.FIRST }.address(24, 5))
        assertTrue(reciters.any { it.id == Reciters.TEACHER })
    }

    @Test
    fun onlyHafsWithTheWholeQuranIsOffered() {
        val row = { id: Int, rewaya: String, count: Int -> """{"id":$id,"name":"قارئ $id","rewaya":"$rewaya","folder_url":"https://cdn.example/$id/","soar_count":$count}""" }
        val all = Reciters.parseAll("[${row(1, "حفص عن عاصم", 114)},${row(2, "حفص عن عاصم", 107)},${row(3, "ورش عن نافع", 114)}]")
        assertEquals(listOf("mp3quran-1"), all.map { it.id })
        assertEquals("https://cdn.example/1/002.mp3", all[0].address(2, 7))
        assertEquals(1, Reciters.readId(all[0]))
    }

    @Test
    fun aSurahBeginsWithTheBasmalaExceptTwo() {
        val counts = index.suraAyahCounts
        assertEquals(listOf(0, 1, 2, 3, 4), VoiceQueue.of(Heard(112, 1), Heard(112, 4), counts).map { it.ayah })
        assertEquals(1, VoiceQueue.of(Heard(9, 1), Heard(9, 3), counts).first().ayah)
        assertEquals(1, VoiceQueue.of(Heard(1, 1), Heard(1, 7), counts).first().ayah)
        assertEquals(listOf(5, 5, 6, 6), VoiceQueue.of(Heard(2, 5), Heard(2, 6), counts, Repeat(each = 2)).map { it.ayah })
        val across = VoiceQueue.of(Heard(113, 5), Heard(114, 1), counts)
        assertEquals(listOf(Heard(113, 5), Heard(114, 0), Heard(114, 1)), across)
    }

    @Test
    fun thePagesTogetherAreTheWholeQuran() {
        val heard = (1..604).flatMap { p -> VoiceQueue.page(p, index).let { (a, z) -> VoiceQueue.of(a, z, index.suraAyahCounts) } }.filterNot { it.isBasmala }
        assertEquals(6236, heard.size)
        assertEquals(6236, heard.distinct().size)
    }

    @Test
    fun itStopsAtTheEndOfTheAyahThePageOrTheSurah() {
        val queue = VoiceQueue.of(Heard(112, 1), Heard(114, 6), index.suraAyahCounts, Repeat(each = 2))
        val page = { h: Heard -> index.pageForAyah(h.surah, h.ayah.coerceAtLeast(1))!! }
        fun last(now: Int, stop: StopAfter) = VoiceQueue.lastBeforeStop(queue, now, stop, page)?.let { queue[it] }
        assertEquals("with its repetition", 2, VoiceQueue.lastBeforeStop(queue, 1, StopAfter.AYAH, page))
        assertEquals(Heard(112, 4), last(3, StopAfter.SURAH))
        assertEquals(Heard(114, 6), last(0, StopAfter.PAGE))
        assertNull(last(0, StopAfter.END))
        assertNull(last(0, StopAfter.HALF))
    }
}
