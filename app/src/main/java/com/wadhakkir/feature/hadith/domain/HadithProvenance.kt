package com.wadhakkir.feature.hadith.domain

import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.data.HadithVerification

/** One labelled provenance line shown under a hadith. */
data class ProvenanceLine(val label: String, val value: String)

/**
 * Turns a hadith row into what the reader is told about its origin. It never infers anything:
 * - a grade is shown as established only when the row is VERIFIED and names its grader;
 *   otherwise the reader sees [GRADE_UNVERIFIED] (the source's own grade text, if any, is still
 *   shown, labelled as the source's statement);
 * - a missing isnad is stated as unavailable, never reconstructed;
 * - a collection name alone never implies a grade.
 */
object HadithProvenance {
    const val GRADE_UNVERIFIED = "لم يتم التحقق من درجة الحديث"
    const val ISNAD_UNAVAILABLE = "الإسناد الكامل غير متوفر في المصدر المعتمد"

    fun keyOf(collectionAr: String, numberAr: String?): String? {
        val n = numberAr?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (collectionAr.trim()) {
            "الأربعون النووية" -> "nawawi40-$n"
            "الأربعون القدسية" -> "qudsi40-$n"
            else -> null
        }
    }

    fun isGradeVerified(h: HadithEntity): Boolean =
        h.verificationStatus == HadithVerification.VERIFIED &&
            !h.gradeAr.isNullOrBlank() && !h.graderAr.isNullOrBlank()

    fun lines(h: HadithEntity): List<ProvenanceLine> = buildList {
        val source = buildString {
            append(h.collectionAr)
            h.bookAr?.takeIf { it.isNotBlank() }?.let { append(" — ").append(it) }
            h.chapterAr?.takeIf { it.isNotBlank() }?.let { append(" — ").append(it) }
            h.numberAr?.takeIf { it.isNotBlank() }?.let { append(" (").append(it).append(")") }
        }
        add(ProvenanceLine("المصدر", source))
        h.narratorAr?.takeIf { it.isNotBlank() }?.let { add(ProvenanceLine("الراوي", it)) }
        add(ProvenanceLine("الإسناد", h.isnadAr?.takeIf { it.isNotBlank() } ?: ISNAD_UNAVAILABLE))
        h.takhrijAr?.takeIf { it.isNotBlank() }?.let { add(ProvenanceLine("التخريج", it)) }
        if (isGradeVerified(h)) {
            val ref = h.gradingReferenceAr?.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
            add(ProvenanceLine("درجة الحديث", "${h.gradeAr} (${h.graderAr}$ref)"))
        } else {
            add(ProvenanceLine("درجة الحديث", GRADE_UNVERIFIED))
            h.gradeAr?.takeIf { it.isNotBlank() }?.let { add(ProvenanceLine("الدرجة كما وردت في المصدر", it)) }
        }
        h.sourceAr?.takeIf { it.isNotBlank() }?.let { add(ProvenanceLine("مصدر البيانات", it)) }
        if (h.verificationStatus == HadithVerification.VERIFIED && !h.reviewer.isNullOrBlank()) {
            add(ProvenanceLine("المراجعة", listOfNotNull(h.reviewer, h.verifiedAt).joinToString(" — ")))
        }
    }
}
