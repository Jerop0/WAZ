package com.wadhakkir.prayer

import com.wadhakkir.feature.prayer.data.PrayerProof
import com.wadhakkir.feature.quran.data.QuranFile
import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** «الدليل» under each point of «تعلّم أحكام الصلاة». */
class PrayerProofTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val proofs = PrayerProof.parse(File(assets, "prayer_learning/evidence.json").readText())

    @Test
    fun everyPointOfTheLessonsHasItsProofOrWaits() {
        val lessons = JSONArray(File(assets, "prayer_learning/lessons.json").readText())
        val points = (0 until lessons.length()).map { lessons.getJSONObject(it) }.flatMap { l -> l.getJSONArray("items").let { a -> List(a.length()) { l.getString("id") to a.getString(it) } } }
        assertEquals(points.toSet(), proofs.keys)
        assertEquals(listOf("التمييز", "قول: رب اغفر لي، بين السجدتين", "النظر إلى موضع السجود"), points.filter { proofs.getValue(it).isEmpty() }.map { it.second })
    }

    @Test
    fun anAyahIsOursAndAHadithHasItsBookAndNumber() {
        val quran = QuranFile.parse(File(assets, QuranFile.ASSET).readText())
        for (p in proofs.values.flatten()) when (p) {
            is PrayerProof.OfQuran -> assertTrue("${p.surah}:${p.ayah}", quran[p.surah - 1][p.ayah - 1].isNotBlank() && p.name.isNotBlank())
            is PrayerProof.OfHadith -> assertTrue("$p", p.book in listOf("صحيح البخاري", "صحيح مسلم") && p.number > 0 && p.text.isNotBlank())
        }
    }
}
