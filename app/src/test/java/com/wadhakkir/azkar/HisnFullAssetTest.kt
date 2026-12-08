package com.wadhakkir.azkar

import com.wadhakkir.feature.azkar.data.AzkarJson
import com.wadhakkir.feature.azkar.data.AzkarProvenance
import com.wadhakkir.feature.azkar.data.AzkarSection
import com.wadhakkir.feature.azkar.domain.AdhkarBenefit
import com.wadhakkir.feature.azkar.domain.BenefitVerification
import com.wadhakkir.feature.azkar.ui.AzkarSearch
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The complete حصن المسلم asset, the five daily sections' references, and the verified virtues. */
class HisnFullAssetTest {
    private fun file(name: String) = listOf("src/main/assets/adhkar/$name", "app/src/main/assets/adhkar/$name")
        .map(::File).first { it.isFile }

    private val full: List<AzkarSection> by lazy { AzkarJson.parseSections(file("hisn_full.json").readText()) }
    private val daily: List<AzkarSection> by lazy { AzkarJson.parseSections(file("adhkar.json").readText()) }
    private val byRef by lazy { full.flatMap { it.items }.associateBy { it.ref!! } }
    private fun strip(t: String) = t.replace(Regex("[\\u064B-\\u0652\\u0670\\u0640]"), "")

    @Test
    fun everyChapterAndEveryDhikrOfTheBookIsPresentOnce() {
        assertEquals(132, full.size)
        assertEquals((1..132).toSet(), full.map { it.hisnId }.toSet())
        val refs = full.flatMap { s -> s.items.map { it.ref } }
        assertEquals(267, refs.size)
        assertEquals((1..267).toSet(), refs.toSet())
        assertTrue(full.all { s -> s.title.isNotBlank() && s.items.isNotEmpty() && s.items.all { it.text.isNotBlank() && it.count >= 1 } })
        assertEquals(full.size, full.map { it.id }.toSet().size)
        // Chapter ids never collide with the five daily sections (their counters are keyed by id).
        assertTrue(full.none { it.id in setOf("morning", "evening", "sleep", "mosque_enter", "mosque_exit") })
    }

    @Test
    fun knownChaptersAndCountsMatchTheSource() {
        assertEquals("أذكار الصباح والمساء", full.single { it.hisnId == 27 }.title)
        assertEquals(24, full.single { it.hisnId == 27 }.items.size)
        assertEquals("أذكار النوم", full.single { it.hisnId == 28 }.title)
        assertEquals(100, byRef.getValue(91).count) // سبحان الله وبحمده
        assertEquals(10, byRef.getValue(92).count)
        assertEquals(33, byRef.getValue(69).count)
        // Corrected only where the dhikr's own text states the count.
        assertEquals(7, byRef.getValue(83).count)
        assertEquals(7, byRef.getValue(148).count)
        assertEquals(3, byRef.getValue(130).count)
        assertNotNull(byRef.getValue(106).countNote) // 33 / 33 / 34 stated inside the text
    }

    @Test
    fun aSingleStatedCountAlwaysMatchesTheCountField() {
        val stated = mapOf("ثلاث مرات" to 3, "أربع مرات" to 4, "سبع مرات" to 7, "عشر مرات" to 10, "مائة مرة" to 100)
        for (item in byRef.values) {
            val t = strip(item.text).replace("مرّات", "مرات")
            val hits = stated.filterKeys { t.contains("(" + it) }
            if (hits.size == 1 && item.countNote == null) {
                assertEquals("dhikr ${item.ref}", hits.values.single(), item.count)
            }
        }
    }

    @Test
    fun dailySectionsKeepTheirItemsAndPointToTheBook() {
        assertEquals(listOf(23, 21, 13, 2, 1), daily.map { it.items.size }) // unchanged order and size
        for (s in daily) for (item in s.items) {
            val ref = assertNotNull(item.ref).let { item.ref!! }
            assertTrue("${s.id} ref $ref", ref in byRef)
        }
        assertEquals((99..111).toList(), daily.single { it.id == "sleep" }.items.map { it.ref })
        assertFalse(daily.single { it.id == "evening" }.items.any { it.ref in setOf(93, 94, 95) }) // morning-only
        assertFalse(daily.single { it.id == "morning" }.items.any { it.ref == 97 }) // evening-only
    }

    @Test
    fun everyBenefitIsVerifiedCompleteAndAttachedToARealDhikr() {
        val arr = JSONArray(file("benefits.json").readText())
        assertTrue(arr.length() > 0)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val b = AdhkarBenefit(
                id = o.getString("id"), adhkarId = o.getString("adhkarId"), sectionId = o.getString("sectionId"),
                benefitAr = o.getString("benefitAr"), sourceAr = o.getString("sourceAr"), hadithId = o.optString("hadithId"),
                narratorAr = o.optString("narratorAr"), collectionAr = o.optString("collectionAr"),
                hadithNumber = o.optString("hadithNumber"), gradingAr = o.optString("gradingAr"), graderAr = o.optString("graderAr"),
                verification = if (o.getString("verification") == "VERIFIED") BenefitVerification.VERIFIED else BenefitVerification.UNVERIFIED,
            )
            assertTrue(b.id, b.isPresentable)
            val ref = b.adhkarId.removePrefix("hisn-").toInt()
            assertTrue(b.id, ref in byRef)
            val sectionIds = daily.map { it.id } + full.map { it.id }
            assertTrue(b.id, b.sectionId in sectionIds)
            // A section-scoped virtue only sits on a dhikr that section really contains.
            val section = (daily + full).single { it.id == b.sectionId }
            assertTrue(b.id, section.items.any { it.ref == ref })
        }
    }

    @Test
    fun searchIgnoresDiacriticsAndHamzaForms() {
        assertTrue(AzkarSearch.filter(full, "الكرب").any { it.title.contains("الكرب") })
        assertTrue(AzkarSearch.filter(full, "اذكار النوم").any { it.hisnId == 28 })
        assertEquals(full.size, AzkarSearch.filter(full, "  ").size)
        assertTrue(AzkarSearch.filter(full, "zzzz").isEmpty())
    }

    @Test
    fun chaptersAreStoredInTheBooksOrder() {
        assertEquals((1..132).toList(), full.map { it.hisnId })
    }

    @Test
    fun everyChapterHasItsOccasionAndMeaningLabelledAsTheGuidesExplanation() {
        full.forEach { c ->
            assertFalse("${c.hisnId}", c.occasion.isNullOrBlank())
            assertFalse("${c.hisnId}", c.meaning.isNullOrBlank())
            assertTrue("${c.hisnId}", c.meaningSource!!.contains("دليل"))
        }
        // The daily sections share their book chapter's explanation.
        AzkarProvenance.DAILY_CHAPTER.forEach { (id, n) ->
            assertTrue(id, daily.any { it.id == id })
            assertNotNull(full.single { it.hisnId == n }.meaning)
        }
    }

    @Test
    fun noPromisedRewardIsPresentedAsAChapterMeaning() {
        // The guide's eight reward statements are held for hadith review, never shown as meaning.
        val reward = Regex("أبواب الجنة|من أهل الجنة|خرفة الجنة|حتى يصبح|كفتاه|كفاية آخر|لا يرد|حفظ الولد|الترمذي|2691")
        full.forEach { c -> assertFalse("${c.hisnId}: ${c.meaning}", reward.containsMatchIn(c.meaning!!)) }
    }

    @Test
    fun unverifiedAdhkarAreFlaggedAndQuranOnlyOnesAreNotGivenAHadithGrade() {
        assertEquals(AzkarProvenance.QURAN_ONLY, AzkarProvenance.pendingLabel(byRef.getValue(75).text)) // آية الكرسي
        assertEquals(AzkarProvenance.GRADE_UNVERIFIED, AzkarProvenance.pendingLabel(byRef.getValue(66).text))
        assertEquals("لم يتم التحقق من الدرجة", AzkarProvenance.GRADE_UNVERIFIED)
    }

    @Test
    fun searchMatchesTitlesWrittenWithArabicPresentationForms() {
        // Source titles 84/85 are stored as «اﻟﻤﺠلس»; the user types «المجلس».
        val hits = AzkarSearch.filter(full, "المجلس").mapNotNull { it.hisnId }
        assertTrue(hits.containsAll(listOf(84, 85)))
    }
}
