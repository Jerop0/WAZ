package com.wadhakkir.feature.worship.domain

import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.fasting.domain.FastingDay
import com.wadhakkir.feature.fasting.domain.NoFastReason
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.today.domain.DayTime
import com.wadhakkir.feature.today.domain.WirdPart

/** What fits this hour, for the one card «الآن» of «عبادتي». [prayer] only for the adhkar after a prayer. Pure. */
data class WorshipNow(val kind: Kind, val prayer: PrayerName? = null) {
    enum class Kind(val part: WirdPart? = null) { MORNING(WirdPart.MORNING), EVENING(WirdPart.EVENING), SLEEP(WirdPart.SLEEP), AFTER_PRAYER, HADITH }

    companion object {
        /** How long the adhkar after a prayer are offered, in minutes. */
        const val AFTER = 45
        private const val FAJR = 4 * 60
        private const val DHUHR = 12 * 60
        private const val ASR = 15 * 60 + 30
        private const val ISHA = 20 * 60

        /**
         * The morning adhkar from الفجر, the evening ones from العصر, those of sleep after العشاء, and the adhkar after the prayer in
         * between. What was already done, or an hour without any of them, brings the hadith of the day. Without a city usual hours are
         * taken, and no prayer is named.
         */
        fun of(minute: Int, times: Map<DayTime, Int>, done: Set<WirdPart>): WorshipNow {
            fun at(time: DayTime, usual: Int) = times[time] ?: usual
            val justPrayed = listOf(DayTime.DHUHR, DayTime.MAGHRIB, DayTime.ISHA).firstOrNull { t -> times[t]?.let { minute - it in 0 until AFTER } == true }
            if (justPrayed != null) return WorshipNow(Kind.AFTER_PRAYER, justPrayed.prayer)
            val kind = when {
                minute < at(DayTime.FAJR, FAJR) || minute >= at(DayTime.ISHA, ISHA) -> Kind.SLEEP
                minute < at(DayTime.DHUHR, DHUHR) -> Kind.MORNING
                minute < at(DayTime.ASR, ASR) -> Kind.HADITH
                else -> Kind.EVENING
            }
            return WorshipNow(if (kind.part in done) Kind.HADITH else kind)
        }
    }
}

/** The next day of voluntary fasting, in a few words: «الخميس غدًا». Pure. */
object NextFast {
    const val DAYS_AHEAD = 30

    /** [days] begin with today. Null when none of them is recommended. */
    fun words(days: List<FastingDay>): String? {
        if (days.firstOrNull()?.noFast == NoFastReason.RAMADAN) return "أنت في رمضان"
        val at = days.indexOfFirst { it.suggested }
        if (at < 0) return null
        // The rarest reason names the day.
        val name = days[at].occasions.maxBy { it.ordinal }.labelAr
        return name + " " + when (at) {
            0 -> "اليوم"
            1 -> "غدًا"
            2 -> "بعد غد"
            in 3..10 -> "بعد ${WaDates.formatNumber(at.toLong())} أيام"
            else -> "بعد ${WaDates.formatNumber(at.toLong())} يومًا"
        }
    }
}
