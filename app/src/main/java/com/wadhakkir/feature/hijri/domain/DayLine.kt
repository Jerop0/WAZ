package com.wadhakkir.feature.hijri.domain

import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.ramadan.domain.RamadanCalendar
import com.wadhakkir.feature.ramadan.domain.RamadanPhase
import com.wadhakkir.feature.ramadan.domain.RamadanRegion
import java.time.LocalDate

/** What the user wants to see. */
enum class DayContent(val labelAr: String) {
    BOTH("التاريخ الهجري وعداد رمضان"),
    HIJRI("التاريخ الهجري فقط"),
    RAMADAN("عداد رمضان فقط"),
}

/** The lines of one day, the same on the first page, the widget and the lock screen. Pure. */
object DayLine {
    /** [adjustment] is the user's own correction of the Hijri date. Never empty. */
    fun of(content: DayContent, today: LocalDate, adjustment: Int, region: RamadanRegion?): List<String> {
        val hijri = HijriDates.from(today, adjustment).formattedAr
        val countdown = ramadan(RamadanCalendar.phase(region, today))
        return when (content) {
            DayContent.HIJRI -> listOf(hijri)
            DayContent.RAMADAN -> listOf(countdown ?: hijri)
            DayContent.BOTH -> listOfNotNull(hijri, countdown)
        }
    }

    /** Null when no date is known. «متوقع» stays until the authority announces the month. */
    fun ramadan(phase: RamadanPhase): String? = when (phase) {
        is RamadanPhase.Preparing -> "باقٍ على رمضان " + days(phase.daysLeft) + if (phase.season.confirmed) "" else " (موعد متوقع)"
        is RamadanPhase.Active -> "اليوم ${WaDates.formatNumber(phase.day.toLong())} من رمضان" + if (phase.season.confirmed) "" else " (موعد متوقع)"
        is RamadanPhase.After, RamadanPhase.Unknown -> null
    }

    private fun days(n: Int): String = when {
        n == 1 -> "يوم واحد"
        n == 2 -> "يومان"
        n in 3..10 -> WaDates.formatNumber(n.toLong()) + " أيام"
        else -> WaDates.formatNumber(n.toLong()) + " يومًا"
    }
}
