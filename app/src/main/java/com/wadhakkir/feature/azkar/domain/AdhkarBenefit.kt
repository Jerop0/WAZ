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
}

/** What a contextual morning/evening/sleep adhkar reminder says. */
data class AdhkarReminderMessage(
    val title: String,
    /** Short line for the collapsed notification. */
    val text: String,
    /** Full text for the expanded notification, with labelled claim types. */
    val bigText: String,
    /** In-app route of the exact offline adhkar section. */
    val route: String,
)

/**
 * Builds the contextual adhkar reminder. It never sends a raw supplication: it invites the user to
 * open the right section of the offline reader, with either a verified virtue (labelled
 * "فضل ثابت بدليل" and fully sourced) or, when none is verified, a clearly labelled suggested
 * intention that makes no claim of reward or protection.
 */
object AdhkarReminderContent {
    const val LABEL_VERIFIED = "فضل ثابت بدليل"
    const val LABEL_INTENTION = "نية مقترحة"

    /** The owner-supplied intention wording; deliberately not a claim about reward. */
    const val SUGGESTED_INTENTION = "استحضر نية ذكر الله والتوكل عليه قبل أن تبدأ."

    fun message(sectionId: String, sectionTitle: String, benefits: List<AdhkarBenefit>, epochDay: Long): AdhkarReminderMessage {
        val usable = benefits.filter { it.sectionId == sectionId && it.isPresentable }.sortedBy { it.id }
        val route = "adhkar/$sectionId"
        if (usable.isEmpty()) {
            return AdhkarReminderMessage(
                title = sectionTitle,
                text = "$LABEL_INTENTION: $SUGGESTED_INTENTION",
                bigText = "حان وقت $sectionTitle.\n$LABEL_INTENTION: $SUGGESTED_INTENTION\nاضغط لفتح $sectionTitle.",
                route = route,
            )
        }
        val b = usable[Math.floorMod(epochDay, usable.size.toLong()).toInt()]
        val citation = buildString {
            append(b.collectionAr).append(" (").append(b.hadithNumber).append(")")
            b.narratorAr?.takeIf { it.isNotBlank() }?.let { append("، عن ").append(it) }
            append("، ").append(b.gradingAr).append(" — ").append(b.graderAr)
        }
        return AdhkarReminderMessage(
            title = sectionTitle,
            text = "$LABEL_VERIFIED: ${b.benefitAr}",
            bigText = "$LABEL_VERIFIED: ${b.benefitAr}\nالمصدر: $citation\n$LABEL_INTENTION: $SUGGESTED_INTENTION",
            route = route,
        )
    }
}
