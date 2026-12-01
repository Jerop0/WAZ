package com.wadhakkir.core.time

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.chrono.HijrahChronology
import java.time.temporal.ChronoField

/**
 * Hijri (Islamic) calendar helpers backed by java.time's Umm al-Qura implementation
 * ([HijrahChronology.INSTANCE]). Available on every supported device — the app's
 * minSdk is 26, which is exactly when `java.time.chrono.HijrahDate` became part of the
 * platform, so there is NO older-API fallback and no second algorithm. Pure JVM code
 * (unit-tested in HijriDatesTest).
 *
 * CONVENTION: **Umm al-Qura (أم القرى)** — the civil Hijri calendar of Saudi Arabia and
 * the default for most apps. Local moon-sighting announcements can differ by ±1 day, so
 * the user can nudge the displayed date via [adjustmentDays] (−1 / 0 / +1) in Settings.
 *
 * The adjustment shifts ONLY the displayed Hijri date (and the calendar, consistently).
 * It never changes the Gregorian system date or prayer-time math. Everything is computed
 * from the device's current local date — nothing is stored as a stale permanent value.
 */
data class HijriDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..30
    /** The Gregorian date the user should treat as "this Hijri day" (adjustment applied). */
    val gregorian: LocalDate,
) {
    val monthNameAr: String get() = HijriDates.monthNameAr(month)

    /** e.g. "21 جمادى الآخرة 1448 هـ" (Arabic-Indic digits). */
    val formattedAr: String
        get() = "${WaDates.formatNumber(day.toLong())} $monthNameAr ${WaDates.formatNumber(year.toLong())} هـ"
}

/** One cell in the month grid. */
data class HijriDay(
    val hijriDay: Int,
    val gregorian: LocalDate,
    val isFriday: Boolean,
    val isToday: Boolean,
)

/** A full Hijri month, ready for the calendar grid. */
data class HijriMonth(
    val year: Int,
    val month: Int,
    val monthNameAr: String,
    val days: List<HijriDay>,
) {
    /** Weekday of the displayed day 1 — drives the number of leading blank cells. */
    val firstWeekday: DayOfWeek get() = days.first().gregorian.dayOfWeek
}

object HijriDates {

    /** The 12 Hijri month names in Arabic. */
    private val monthsAr = arrayOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )

    fun monthNameAr(month: Int): String = monthsAr[(month - 1).coerceIn(0, 11)]

    /** Convert a Gregorian [date] to its Hijri date, applying the ±day [adjustmentDays]. */
    fun from(date: LocalDate, adjustmentDays: Int = 0): HijriDate {
        val shifted = date.plusDays(adjustmentDays.toLong())
        val h = HijrahChronology.INSTANCE.date(shifted)
        return HijriDate(
            year = h.get(ChronoField.YEAR_OF_ERA),
            month = h.get(ChronoField.MONTH_OF_YEAR),
            day = h.get(ChronoField.DAY_OF_MONTH),
            gregorian = date, // report the real local date, not the shifted one
        )
    }

    /**
     * The Gregorian date to display under a given Hijri day. The adjustment shifts the
     * whole calendar, so we subtract it back here to keep today's cell aligned with the
     * real current Gregorian date (see the consistency note in the class header).
     */
    fun gregorianOf(year: Int, month: Int, day: Int, adjustmentDays: Int = 0): LocalDate =
        LocalDate.from(HijrahChronology.INSTANCE.date(year, month, day)).minusDays(adjustmentDays.toLong())

    /** Number of days in a Hijri month (29 or 30 per Umm al-Qura). */
    fun lengthOfMonth(year: Int, month: Int): Int =
        HijrahChronology.INSTANCE.date(year, month, 1).lengthOfMonth()

    fun previousMonth(year: Int, month: Int): Pair<Int, Int> =
        if (month == 1) (year - 1) to 12 else year to (month - 1)

    fun nextMonth(year: Int, month: Int): Pair<Int, Int> =
        if (month == 12) (year + 1) to 1 else year to (month + 1)

    /**
     * Build a full month grid. [today] defaults to the device's current local date, so
     * the "today" highlight recalculates whenever the screen is recomposed on a new day.
     */
    fun month(
        year: Int,
        month: Int,
        adjustmentDays: Int = 0,
        today: LocalDate = LocalDate.now(),
    ): HijriMonth {
        val todayHijri = from(today, adjustmentDays)
        val length = lengthOfMonth(year, month)
        val days = (1..length).map { d ->
            val greg = gregorianOf(year, month, d, adjustmentDays)
            HijriDay(
                hijriDay = d,
                gregorian = greg,
                isFriday = greg.dayOfWeek == DayOfWeek.FRIDAY,
                isToday = todayHijri.year == year && todayHijri.month == month && todayHijri.day == d,
            )
        }
        return HijriMonth(year, month, monthNameAr(month), days)
    }
}
