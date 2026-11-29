package com.wadhakkir.feature.purpose.domain

/**
 * An optional, editable starting template for the Targets hierarchy: the main areas of a
 * Muslim's life, centred on living for Allah and the Hereafter. These are GENERIC area
 * headings (not any user's personal goals), offered once so a new user is not faced with
 * a blank screen. The user edits, removes or adds freely afterwards; nothing is forced.
 */
object PurposeTemplate {
    /** Added as LONG_TERM targets under the life purpose. */
    val lifeAreas: List<String> = listOf(
        "علاقتي بالله والاستعداد للآخرة",
        "بر الوالدين والأسرة",
        "الزواج والبيت والذرية الصالحة",
        "خدمة الإسلام ونفع الناس",
        "العمل الحلال والرزق الطيب",
        "العلم والتعلم وتطوير النفس",
        "الوقت والمسؤولية والحياة المتوازنة",
        "الأثر بعد الموت",
    )
}
