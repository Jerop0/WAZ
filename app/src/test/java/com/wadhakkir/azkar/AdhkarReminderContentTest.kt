package com.wadhakkir.azkar

import com.wadhakkir.feature.azkar.domain.AdhkarBenefit
import com.wadhakkir.feature.azkar.domain.AdhkarReminderContent
import com.wadhakkir.feature.azkar.domain.BenefitVerification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdhkarReminderContentTest {
    private fun benefit(verified: Boolean, grader: String? = "grader") = AdhkarBenefit(
        id = "b1", adhkarId = "morning-3", sectionId = "morning", benefitAr = "BENEFIT",
        sourceAr = "src", hadithId = "h1", narratorAr = "narrator", collectionAr = "collection",
        hadithNumber = "123", gradingAr = "grade", graderAr = grader,
        verification = if (verified) BenefitVerification.VERIFIED else BenefitVerification.UNVERIFIED,
    )

    @Test
    fun withoutAVerifiedBenefitOnlyALabelledSuggestedIntentionIsShown() {
        val m = AdhkarReminderContent.message("morning", "أذكار الصباح", listOf(benefit(verified = false)), 0)
        assertTrue(m.text.startsWith(AdhkarReminderContent.LABEL_INTENTION))
        assertFalse(m.bigText.contains("BENEFIT"))
        assertFalse(m.bigText.contains(AdhkarReminderContent.LABEL_VERIFIED))
        assertEquals("adhkar/morning", m.route)
    }

    @Test
    fun aVerifiedButIncompletelySourcedBenefitIsNotPresented() {
        val m = AdhkarReminderContent.message("morning", "أذكار الصباح", listOf(benefit(true, grader = null)), 0)
        assertFalse(m.bigText.contains("BENEFIT"))
    }

    @Test
    fun aFullySourcedVerifiedBenefitIsLabelledAndCited() {
        val m = AdhkarReminderContent.message("morning", "أذكار الصباح", listOf(benefit(true)), 0)
        assertTrue(m.text.startsWith(AdhkarReminderContent.LABEL_VERIFIED))
        assertTrue(m.bigText.contains("collection (123)") && m.bigText.contains("grader"))
        // The suggested intention stays separately labelled.
        assertTrue(m.bigText.contains(AdhkarReminderContent.LABEL_INTENTION))
    }

    @Test
    fun benefitsOfAnotherSectionAreIgnored() {
        val m = AdhkarReminderContent.message("evening", "أذكار المساء", listOf(benefit(true)), 0)
        assertFalse(m.bigText.contains("BENEFIT"))
        assertEquals("adhkar/evening", m.route)
    }
}
