package com.wadhakkir.feature.prayer.domain

/** Short built-in texts used only when the worship library cannot be read, and the fasting day names. */
object PrayerContextContent {
    private val intentions = listOf(
        "توضّأ بنية الطهارة والاستعداد للصلاة.",
        "استحضر الإخلاص قبل التكبير، ولا تجعل صلاتك عادة بلا حضور.",
        "إن خرجت إلى المسجد فاحتسب خطواتك. من فضلها رفع الدرجات ومحو الخطايا (البخاري ٦٤٧).",
        "اترك ما يشغلك لحظة وفكّر في معنى ما تقرأ.",
        "انوِ أن يظهر أثر صلاتك في معاملتك للناس اليوم.",
        "أحسن وضوءك، وأقبل على صلاتك بسكينة.",
        "استحضر أنك تناجي الله، وخذ وقتك في الركوع والسجود.",
    )

    fun intention(prayer: PrayerName, day: Long): String =
        intentions[Math.floorMod(day * 5 + prayer.ordinal, intentions.size.toLong()).toInt()]

    fun fastingReason(month: Int, day: Int, weekday: java.time.DayOfWeek): String? = when {
        month == 9 || (month == 10 && day == 1) || (month == 12 && day in 10..13) -> null
        day in 13..15 -> "من الأيام البيض"
        weekday == java.time.DayOfWeek.MONDAY -> "الاثنين"
        weekday == java.time.DayOfWeek.THURSDAY -> "الخميس"
        else -> null
    }

    fun after(prayer: PrayerName, day: Long): String {
        val lines = listOf(
            "إذا سلّمت، خذ وقتك لأذكار الصلاة.",
            "استغفر الله بعد الصلاة واستحضر معنى ما تقول.",
            "بعد التسليم، ابدأ أذكارك بقلب حاضر.",
        )
        val base = lines[Math.floorMod(day + prayer.ordinal, lines.size.toLong()).toInt()]
        return if (prayer == PrayerName.FAJR) "$base ثم افتح وردك من القرآن ولو صفحة." else base
    }

    fun title(prayer: PrayerName): String = "اقترب وقت ${prayer.labelAr}"

    fun lead(prayer: PrayerName, minutesBeforeLabel: String): String =
        "بعد $minutesBeforeLabel دقيقة يدخل وقت ${prayer.labelAr}. تهيّأ للوقوف بين يدي الله."
}
