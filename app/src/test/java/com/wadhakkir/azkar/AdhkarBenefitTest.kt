package com.wadhakkir.azkar

import com.wadhakkir.feature.azkar.domain.AdhkarBenefit
import com.wadhakkir.feature.azkar.domain.BenefitVerification
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdhkarBenefitTest {
    private fun benefit(verified: Boolean, grader: String? = "grader") = AdhkarBenefit(
        id = "b1", adhkarId = "morning-3", sectionId = "morning", benefitAr = "BENEFIT",
        sourceAr = "src", hadithId = "h1", narratorAr = "narrator", collectionAr = "collection",
        hadithNumber = "123", gradingAr = "grade", graderAr = grader,
        verification = if (verified) BenefitVerification.VERIFIED else BenefitVerification.UNVERIFIED,
    )

    @Test
    fun onlyAVerifiedAndFullySourcedVirtueIsPresented() {
        assertTrue(benefit(verified = true).isPresentable)
        assertFalse(benefit(verified = false).isPresentable)
        assertFalse("no grader", benefit(verified = true, grader = null).isPresentable)
        assertFalse(benefit(true).copy(collectionAr = null).isPresentable)
        assertFalse(benefit(true).copy(hadithNumber = " ").isPresentable)
        assertFalse(benefit(true).copy(gradingAr = null).isPresentable)
        assertFalse(benefit(true).copy(sourceAr = "").isPresentable)
    }
}
