package com.wadhakkir.feature.worship.domain

/**
 * Worship windows from the app's own prayer times (minutes from local midnight). Pure.
 *
 * Duha: never at sunrise, which is a prohibited time (Muslim 831). Default start 15 minutes after sunrise
 * (Ibn Baz: "قيد رمح، بعد طلوعها بنحو ربع ساعة") and end 10 minutes before Dhuhr (Ibn Uthaymeen as quoted
 * by islamqa 22389). Both are configurable because the fatwas estimate the end differently; see
 * content/ar/RESEARCH_REPORT.md. The last third of the night is PrayerTimes.night (sunset to dawn).
 */
object WorshipTimes {
    const val DUHA_START_AFTER_SUNRISE = 15
    const val DUHA_END_BEFORE_DHUHR = 10

    data class Window(val start: Int, val end: Int) {
        /** The preferred Duha time ("حين ترمض الفصال"): halfway through the window. */
        val middle: Int get() = start + (end - start) / 2
    }

    fun duha(
        sunrise: Int?,
        dhuhr: Int?,
        startAfterSunrise: Int = DUHA_START_AFTER_SUNRISE,
        endBeforeDhuhr: Int = DUHA_END_BEFORE_DHUHR,
    ): Window? {
        if (sunrise == null || dhuhr == null) return null
        if (startAfterSunrise !in 5..60 || endBeforeDhuhr !in 5..60) return null
        val start = sunrise + startAfterSunrise
        val end = dhuhr - endBeforeDhuhr
        return if (start in 0..1439 && end in 0..1439 && end - start >= 15) Window(start, end) else null
    }

    /** Pre-prayer preparation choices. Disabled is the reminders switch, not a minute value. */
    val PREPARATION_OPTIONS = listOf(5, 10, 15, 30)

    /** "٥ دقائق", "١٥ دقيقة": Arabic counted noun (3..10 plural, otherwise singular accusative form). */
    fun minutesPhraseAr(n: Int, digits: (Long) -> String = { it.toString() }): String = when (n) {
        1 -> "دقيقة"
        2 -> "دقيقتين"
        in 3..10 -> "${digits(n.toLong())} دقائق"
        else -> "${digits(n.toLong())} دقيقة"
    }

    /** Migrates the old 0..45 slider value to the nearest option (ties go to the shorter time). */
    fun nearestPreparation(minutes: Int): Int =
        PREPARATION_OPTIONS.minWith(compareBy<Int>({ kotlin.math.abs(it - minutes) }, { it }))
}
