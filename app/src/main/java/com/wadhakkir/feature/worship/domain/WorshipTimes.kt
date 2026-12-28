package com.wadhakkir.feature.worship.domain

/** The choices of the reminder before a prayer, and how a number of minutes is written. Pure. */
object WorshipTimes {
    /** Pre-prayer preparation choices. «إيقاف» is not a minute value: it switches the reminder off. */
    val PREPARATION_OPTIONS = listOf(5, 10, 15, 20, 30)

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
