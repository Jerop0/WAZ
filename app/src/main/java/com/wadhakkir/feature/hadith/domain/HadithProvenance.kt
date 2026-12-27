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

    /** What a VERIFIED hadith must carry. A missing item means it is not shown as verified. */
    fun missingEvidence(h: HadithEntity): List<String> = listOf(
        "text" to h.textAr, "collection" to h.collectionAr, "number" to h.numberAr, "grade" to h.gradeAr,
        "grader" to h.graderAr, "grading reference" to h.gradingReferenceAr, "reviewer" to h.reviewer,
        "review date" to h.verifiedAt,
    ).filter { (_, value) -> value.isNullOrBlank() }.map { it.first }

    fun isGradeVerified(h: HadithEntity): Boolean =
        h.verificationStatus == HadithVerification.VERIFIED && missingEvidence(h).isEmpty()

    // A single named route of transmission for the parallel report, never a grade for the imported text.
    private data class Parallel(val phrase: String, val source: String, val chain: String)
    private val parallels = mapOf(
        1 to Parallel("إنما الأعمال بالنيات", "البخاري (١)", "الحميدي عبد الله بن الزبير، سفيان، يحيى بن سعيد الأنصاري، محمد بن إبراهيم التيمي، علقمة بن وقاص الليثي، عمر بن الخطاب"),
        2 to Parallel("شديد بياض الثياب", "مسلم (٨a)", "أبو خيثمة زهير بن حرب، وكيع، كهمس، عبد الله بن بريدة، يحيى بن يعمر، عبد الله بن عمر، عمر بن الخطاب"),
        3 to Parallel("بني الإسلام على خمس", "البخاري (٨)", "عبيد الله بن موسى، حنظلة بن أبي سفيان، عكرمة بن خالد، عبد الله بن عمر"),
        5 to Parallel("من أحدث في أمرنا", "البخاري (٢٦٩٧)", "يعقوب، إبراهيم بن سعد، أبوه سعد، القاسم بن محمد، عائشة"),
        6 to Parallel("الحلال بين", "البخاري (٥٢)", "أبو نعيم، زكرياء، عامر، النعمان بن بشير"),
        7 to Parallel("الدين النصيحة", "مسلم (٥٥a)", "محمد بن عباد المكي، سفيان، سهيل، عطاء بن يزيد، تميم الداري"),
        9 to Parallel("ما نهيتكم عنه", "البخاري (٧٢٨٨)", "إسماعيل، مالك، أبو الزناد، الأعرج، أبو هريرة"),
        10 to Parallel("إن الله طيب", "مسلم (١٠١٥)", "أبو كريب محمد بن العلاء، أبو أسامة، فضيل بن مرزوق، عدي بن ثابت، أبو حازم، أبو هريرة"),
        13 to Parallel("حتى يحب لأخيه", "البخاري (١٣)", "مسدد، يحيى، شعبة، قتادة، أنس بن مالك"),
        15 to Parallel("فليقل خيرا", "البخاري (٦٠١٨)", "قتيبة بن سعيد، أبو الأحوص، أبو حصين، أبو صالح، أبو هريرة"),
        16 to Parallel("لا تغضب", "البخاري (٦١١٦)", "يحيى بن يوسف، أبو بكر بن عياش، أبو حصين، أبو صالح، أبو هريرة"),
        20 to Parallel("أدرك الناس من كلام النبوة", "البخاري (٣٤٨٣)", "أحمد بن يونس، زهير، منصور، ربعي بن حراش، أبو مسعود عقبة"),
        21 to Parallel("قل لي في الإسلام", "مسلم (٣٨)", "أبو كريب، أبو أسامة، هشام بن عروة، عروة، سفيان بن عبد الله الثقفي"),
        22 to Parallel("إذا صليت المكتوبات", "مسلم (١٥a)", "أبو كريب، أبو معاوية، الأعمش، أبو سفيان، جابر بن عبد الله"),
        23 to Parallel("الطهور شطر الإيمان", "مسلم (٢٢٣)", "إسحاق بن منصور، حبان بن هلال، أبان، يحيى، زيد، أبو سلام، أبو مالك الأشعري"),
        24 to Parallel("حرمت الظلم", "مسلم (٢٥٧٧a)", "عبد الله بن عبد الرحمن الدارمي، مروان بن محمد، سعيد بن عبد العزيز، ربيعة بن يزيد، أبو إدريس الخولاني، أبو ذر"),
        25 to Parallel("ذهب أهل الدثور", "مسلم (١٠٠٦)", "عبد الله بن محمد بن أسماء الضبعي، مهدي بن ميمون، واصل، يحيى بن عقيل، يحيى بن يعمر، أبو الأسود الديلي، أبو ذر"),
        26 to Parallel("كل سلامى", "البخاري (٢٩٨٩)", "إسحاق، عبد الرزاق، معمر، همام، أبو هريرة"),
        35 to Parallel("لا تحاسدوا", "مسلم (٢٥٦٤a)", "عبد الله بن مسلمة بن قعنب، داود بن قيس، أبو سعيد مولى عامر بن كريز، أبو هريرة"),
        36 to Parallel("عن مؤمن كربة", "مسلم (٢٦٩٩a)", "يحيى بن يحيى التميمي، أبو معاوية، الأعمش، أبو صالح، أبو هريرة"),
        37 to Parallel("كتب الحسنات والسيئات", "البخاري (٦٤٩١)", "أبو معمر، عبد الوارث، جعد أبو عثمان، أبو رجاء العطاردي، عبد الله بن عباس"),
        38 to Parallel("من عادى لي وليا", "البخاري (٦٥٠٢)", "محمد بن عثمان، خالد بن مخلد، سليمان بن بلال، شريك بن عبد الله بن أبي نمر، عطاء، أبو هريرة"),
        40 to Parallel("كن في الدنيا", "البخاري (٦٤١٦)", "علي بن عبد الله، محمد بن عبد الرحمن الطفاوي، سليمان الأعمش، مجاهد، عبد الله بن عمر"),
    )
    private val marks = Regex("[ًٌٍَُِّْٰـ]")
    private fun parallel(h: HadithEntity): Parallel? {
        if (h.collectionAr != "الأربعون النووية") return null
        val number = h.numberAr?.toIntOrNull() ?: return null
        val report = parallels[number] ?: return null
        return report.takeIf { h.textAr.replace(marks, "").contains(it.phrase) }
    }

    fun referenceLabel(h: HadithEntity): String? = parallel(h)?.let { "أصله في صحيح ${it.source}" }

    /** The book, its chapter and the number of the hadith in it. */
    fun sourceOf(h: HadithEntity): String = buildString {
        append(h.collectionAr)
        h.bookAr?.takeIf { it.isNotBlank() }?.let { append(" — ").append(it) }
        h.chapterAr?.takeIf { it.isNotBlank() }?.let { append(" — ").append(it) }
        h.numberAr?.takeIf { it.isNotBlank() }?.let { append(" (").append(it).append(")") }
    }

    fun lines(h: HadithEntity): List<ProvenanceLine> = buildList {
        add(ProvenanceLine("المصدر", sourceOf(h)))
        h.narratorAr?.takeIf { it.isNotBlank() }?.let { add(ProvenanceLine("الراوي", it)) }
        val report = parallel(h)
        if (report != null) {
            if (h.narratorAr.isNullOrBlank()) add(ProvenanceLine("الراوي", report.chain.substringAfterLast("، ")))
            val sourceLabel = if (h.numberAr == "1") "البخاري (١) ومسلم (١٩٠٧)" else report.source
            add(ProvenanceLine("أصل الحديث", "رواية صحيحة في $sourceLabel، وقد تختلف الألفاظ."))
            add(ProvenanceLine("إسناد رواية ${report.source}", report.chain + "، عن النبي ﷺ."))
        }
        if (report == null || !h.isnadAr.isNullOrBlank()) {
            add(ProvenanceLine("الإسناد", h.isnadAr?.takeIf { it.isNotBlank() } ?: ISNAD_UNAVAILABLE))
        }
        h.takhrijAr?.takeIf { it.isNotBlank() }?.let { add(ProvenanceLine("التخريج", it)) }
        if (isGradeVerified(h)) {
            val ref = h.gradingReferenceAr?.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
            add(ProvenanceLine("درجة الحديث", "${h.gradeAr} (${h.graderAr}$ref)"))
        } else {
            if (report == null) add(ProvenanceLine("درجة الحديث", GRADE_UNVERIFIED))
            else add(ProvenanceLine("مراجعة نص المجموعة", "لم تكتمل مقابلة هذا اللفظ بالمصدر."))
            h.gradeAr?.takeIf { it.isNotBlank() }?.let { add(ProvenanceLine("الدرجة كما وردت في المصدر", it)) }
        }
        h.sourceAr?.takeIf { it.isNotBlank() }?.let { add(ProvenanceLine("مصدر البيانات", it)) }
        if (h.verificationStatus == HadithVerification.VERIFIED && !h.reviewer.isNullOrBlank()) {
            add(ProvenanceLine("المراجعة", listOfNotNull(h.reviewer, h.verifiedAt).joinToString(" — ")))
        }
    }
}
