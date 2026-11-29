package com.wadhakkir.content

import com.wadhakkir.feature.content.data.AkhirahReflection
import com.wadhakkir.feature.content.data.Ayah
import com.wadhakkir.feature.content.data.ContentCatalog
import com.wadhakkir.feature.content.domain.DailyContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyContentTest {

    @Test
    fun sameDay_sameItems_consecutiveDays_advance() {
        val a1 = DailyContent.ayahFor(20_000)
        assertEquals(a1, DailyContent.ayahFor(20_000)) // stable within a day
        assertNotEquals(a1.ref, DailyContent.ayahFor(20_001).ref) // next day moves on
    }

    @Test
    fun negativeEpochDay_isHandled() {
        // floorMod keeps the index valid for days before the epoch.
        val a = DailyContent.ayahFor(-3)
        assertTrue(a in ContentCatalog.ayat)
    }

    @Test
    fun cyclesThroughWholeList() {
        val seen = (0 until ContentCatalog.ayat.size).map { DailyContent.ayahFor(it.toLong()).ref }.toSet()
        assertEquals(ContentCatalog.ayat.map { it.ref }.toSet(), seen)
    }

    @Test
    fun references_areWellFormed() {
        ContentCatalog.ayat.forEach { a ->
            assertTrue("surah in range", a.surahNumber in 1..114)
            assertTrue("ayah positive", a.ayahStart >= 1 && a.ayahEnd >= a.ayahStart)
            assertTrue("text present", a.textAr.isNotBlank())
            assertTrue("context url", a.contextUrl.startsWith("https://quran.com/"))
        }
    }

    @Test
    fun ayahAndReflection_pairingVaries() {
        // Different list sizes mean the pair is not always the same offset.
        val pairs = (0L until 40L).map { DailyContent.ayahFor(it).ref to DailyContent.reflectionFor(it).textAr }
        assertTrue(pairs.toSet().size > ContentCatalog.ayat.size)
    }

    @Test
    fun customCatalogs_areUsable() {
        val one = listOf(Ayah(1, "الفاتحة", 1, textAr = "x"))
        assertEquals("1:1", DailyContent.ayahFor(5, one).ref)
        val refl = listOf(AkhirahReflection("a"), AkhirahReflection("b"))
        assertEquals("b", DailyContent.reflectionFor(3, refl).textAr)
    }
}
