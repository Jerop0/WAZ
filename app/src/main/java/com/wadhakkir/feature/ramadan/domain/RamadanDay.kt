package com.wadhakkir.feature.ramadan.domain

import com.wadhakkir.core.time.DurationWords
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.domain.PrayerName

/** One line of «يومي». The marks belong to one day and begin again the next day. */
enum class RamadanDeed { PRAYERS, QURAN, EVENING_ADHKAR, TARAWIH, CHARITY }

/** What the large line of a Ramadan day counts to. [minutesLeft] is rounded up. */
data class RamadanCount(val toIftar: Boolean, val minutesLeft: Int) {
    val labelAr: String get() = if (toIftar) "الإفطار بعد" else "ينتهي السحور بعد"

    /** It stands after «بعد», so the dual takes its ya: «ساعتين و١٠ دقائق». */
    val words: String get() = DurationWords.of(minutesLeft, subject = false)
}

/** Pure rules of the pages of the month: what is counted, the nights, and the words of the numbers. */
object RamadanDay {
    private const val DAY = 24 * 60

    /**
     * From dawn to Maghrib the time left to iftar; before dawn, and after Maghrib, the time left to the end of suhur. After the
     * Maghrib of the last day there is nothing left to count.
     */
    fun count(nowMinute: Int, today: Map<PrayerName, Int>, tomorrow: Map<PrayerName, Int>, lastDay: Boolean): RamadanCount? {
        val fajr = today[PrayerName.FAJR] ?: return null
        val maghrib = today[PrayerName.MAGHRIB] ?: return null
        return when {
            nowMinute < fajr -> RamadanCount(false, fajr - nowMinute)
            nowMinute < maghrib -> RamadanCount(true, maghrib - nowMinute)
            lastDay -> null
            else -> tomorrow[PrayerName.FAJR]?.let { RamadanCount(false, DAY - nowMinute + it) }
        }
    }

    /** The night that belongs to [day]: a night comes before its day, so after Maghrib it is already the next one. Null in daylight. */
    fun night(day: Int, nowMinute: Int, today: Map<PrayerName, Int>): Int? {
        val fajr = today[PrayerName.FAJR] ?: return null
        val maghrib = today[PrayerName.MAGHRIB] ?: return null
        return when {
            nowMinute < fajr -> day
            nowMinute >= maghrib && day < 30 -> day + 1
            else -> null
        }
    }

    /** The quiet heading of the last ten nights, from the Maghrib of the twentieth day; null before them. */
    fun lastTen(day: Int, night: Int?): String? = when {
        (night ?: day) < 21 -> null
        night != null -> "العشر الأواخر · ليلة ${WaDates.formatNumber(night.toLong())}"
        else -> "العشر الأواخر"
    }

    /** The large number and the words under it: «٤٦» and «يومًا على رمضان». */
    fun left(days: Int): Pair<String, String> = when {
        days <= 1 -> "غدًا" to "أول أيام رمضان"
        days == 2 -> "يومان" to "على رمضان"
        else -> WaDates.formatNumber(days.toLong()) to noun(days) + " على رمضان"
    }

    private fun noun(n: Int): String = when (n % 100) {
        in 3..10 -> "أيام"
        in 11..99 -> "يومًا"
        else -> "يوم"
    }

    /** «في ١٢ يومًا»: how many days a line was marked, said as a fact and never as a score. */
    fun inDays(n: Int): String = when (n) {
        1 -> "في يوم واحد"
        2 -> "في يومين"
        else -> "في ${WaDates.formatNumber(n.toLong())} ${noun(n)}"
    }

    fun labelOf(deed: RamadanDeed, day: Int): String = when (deed) {
        RamadanDeed.PRAYERS -> "الصلوات في وقتها"
        RamadanDeed.QURAN -> "وردي: الجزء " + JUZ[(day - 1).coerceIn(0, 29)]
        RamadanDeed.EVENING_ADHKAR -> "أذكار المساء"
        RamadanDeed.TARAWIH -> "التراويح"
        RamadanDeed.CHARITY -> "صدقة اليوم"
    }

    /** The name of the same line when the month is over. */
    fun closingOf(deed: RamadanDeed): String = if (deed == RamadanDeed.QURAN) "ورد القرآن" else labelOf(deed, 1)

    private val ONES = listOf("الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع")
    private val JUZ: List<String> =
        ONES + "العاشر" + "الحادي عشر" + ONES.drop(1).map { "$it عشر" } + "العشرون" +
            "الحادي والعشرون" + ONES.drop(1).map { "$it والعشرون" } + "الثلاثون"
}
