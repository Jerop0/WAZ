package com.wadhakkir.feature.azkar.domain

/** Verification state of a religious claim attached to an adhkar reminder. */
enum class BenefitVerification { VERIFIED, UNVERIFIED }

/**
 * A virtue/benefit of a specific dhikr, with its full provenance. Only [BenefitVerification.VERIFIED]
 * records whose source fields are complete may ever be shown as "فضل ثابت بدليل". Records live in the
 * bundled asset `adhkar/benefits.json`; the app never writes or infers them.
 */
data class AdhkarBenefit(
    val id: String,
    val adhkarId: String,
    val sectionId: String,
    val benefitAr: String,
    val sourceAr: String,
    val hadithId: String?,
    val narratorAr: String?,
    val collectionAr: String?,
    val hadithNumber: String?,
    val gradingAr: String?,
    val graderAr: String?,
    val verification: BenefitVerification,
) {
    /** True only when the claim can be shown as an established virtue with its evidence. */
    val isPresentable: Boolean
        get() = verification == BenefitVerification.VERIFIED &&
            benefitAr.isNotBlank() && sourceAr.isNotBlank() &&
            !collectionAr.isNullOrBlank() && !hadithNumber.isNullOrBlank() &&
            !gradingAr.isNullOrBlank() && !graderAr.isNullOrBlank()

    /** The collection and number, the narrator, the grade and who gave it. */
    val citationAr: String
        get() = "$collectionAr ($hadithNumber)" + (narratorAr?.let { "، عن $it" } ?: "") + " — $gradingAr، $graderAr"
}

/** The label above a virtue that has its evidence. */
const val LABEL_VERIFIED_BENEFIT = "فضل ثابت بدليل"
