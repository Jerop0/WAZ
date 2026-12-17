package com.wadhakkir

import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.data.HadithVerification
import com.wadhakkir.feature.hadith.domain.HadithProvenance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HadithProvenanceTest {
    @Test
    fun parallelsMatchTheBundledCollectionWithoutCertifyingIt() {
        val file = listOf("src/main/assets/hadith/hadith.json", "app/src/main/assets/hadith/hadith.json")
            .map { java.io.File(it) }.first { it.exists() }
        val assets = org.json.JSONArray(file.readText())
        val matches = (0 until assets.length()).map { index ->
            val row = assets.getJSONObject(index)
            base.copy(collectionAr = row.getString("collectionAr"), numberAr = row.getString("numberAr"),
                textAr = row.getString("textAr"))
        }.filter { HadithProvenance.referenceLabel(it) != null }
        assertEquals(23, matches.size)
        for (row in matches) {
            assertFalse(HadithProvenance.isGradeVerified(row))
            assertTrue(HadithProvenance.lines(row).any { it.label.startsWith("إسناد رواية") })
            assertNull(HadithProvenance.referenceLabel(row.copy(textAr = "متن آخر")))
        }
    }

    @Test
    fun intentionsChainIsAttributedOnlyToItsOwnVersion() {
        val record = base.copy(textAr = "عَنْ عُمَرَ بْنِ الْخَطَّابِ إنَّمَا الْأَعْمَالُ بِالنِّيَّاتِ")
        assertTrue(value(record, "إسناد رواية البخاري (١)")!!.contains("الحميدي"))
        assertNull(value(record.copy(numberAr = "2"), "أصل الحديث"))
        assertNull(value(base, "أصل الحديث"))
        assertFalse(HadithProvenance.isGradeVerified(record))
    }

    private val base = HadithEntity(id = 1, collectionAr = "الأربعون النووية", numberAr = "1", textAr = "متن")

    private fun value(h: HadithEntity, label: String) = HadithProvenance.lines(h).firstOrNull { it.label == label }?.value

    @Test
    fun stableKeysComeFromCollectionAndNumberOnly() {
        assertEquals("nawawi40-1", HadithProvenance.keyOf("الأربعون النووية", "1"))
        assertEquals("qudsi40-12", HadithProvenance.keyOf("الأربعون القدسية", "12"))
        assertNull(HadithProvenance.keyOf("صحيح البخاري", "1"))
        assertNull(HadithProvenance.keyOf("الأربعون النووية", null))
    }

    @Test
    fun unverifiedGradeIsStatedAndNeverInferredFromTheCollection() {
        assertEquals(HadithProvenance.GRADE_UNVERIFIED, value(base, "درجة الحديث"))
        val bukhari = base.copy(collectionAr = "صحيح البخاري")
        assertEquals(HadithProvenance.GRADE_UNVERIFIED, value(bukhari, "درجة الحديث"))
    }

    @Test
    fun aSourceGradeWithoutVerificationIsLabelledAsTheSourcesStatement() {
        val h = base.copy(gradeAr = "صحيح")
        assertEquals(HadithProvenance.GRADE_UNVERIFIED, value(h, "درجة الحديث"))
        assertEquals("صحيح", value(h, "الدرجة كما وردت في المصدر"))
        assertFalse(HadithProvenance.isGradeVerified(h))
    }

    @Test
    fun verifiedWithoutAGraderIsStillNotShownAsVerified() {
        val h = base.copy(gradeAr = "صحيح", verificationStatus = HadithVerification.VERIFIED)
        assertFalse(HadithProvenance.isGradeVerified(h))
    }

    @Test
    fun verifiedGradeShowsGraderAndReference() {
        val h = base.copy(
            gradeAr = "صحيح", graderAr = "grader", gradingReferenceAr = "ref",
            verificationStatus = HadithVerification.VERIFIED, reviewer = "rev", verifiedAt = "2026-12-07",
        )
        assertTrue(HadithProvenance.isGradeVerified(h))
        assertEquals("صحيح (grader — ref)", value(h, "درجة الحديث"))
        assertEquals("rev — 2026-12-07", value(h, "المراجعة"))
    }

    @Test
    fun missingIsnadIsStatedNotFabricated() {
        assertEquals(HadithProvenance.ISNAD_UNAVAILABLE, value(base, "الإسناد"))
        assertEquals("حدثنا…", value(base.copy(isnadAr = "حدثنا…"), "الإسناد"))
    }

    @Test
    fun narratorAndTakhrijAppearOnlyWhenPresent() {
        assertNull(value(base, "الراوي"))
        assertEquals("عمر", value(base.copy(narratorAr = "عمر"), "الراوي"))
        assertNull(value(base, "التخريج"))
    }
}
