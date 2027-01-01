package com.wadhakkir.core.time

import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Date helpers. All "day" logic uses the device time zone via java.time, so it is
 * correct across DST changes. Pure JVM code (unit-tested in WaDatesTest).
 */
object WaDates {

    val arabic: Locale = Locale("ar")

    fun systemZone(): ZoneId = ZoneId.systemDefault()

    fun localDate(ms: Long, zone: ZoneId = systemZone()): LocalDate =
        Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    /** Epoch millis of local midnight for the day containing [ms]. */
    fun startOfDayMs(ms: Long, zone: ZoneId = systemZone()): Long =
        localDate(ms, zone).atStartOfDay(zone).toInstant().toEpochMilli()

    fun isSameDay(a: Long, b: Long, zone: ZoneId = systemZone()): Boolean =
        localDate(a, zone) == localDate(b, zone)

    /** Whole calendar days from [fromMs]'s date to [toMs]'s date (negative = past). */
    fun daysBetween(fromMs: Long, toMs: Long, zone: ZoneId = systemZone()): Long =
        ChronoUnit.DAYS.between(localDate(fromMs, zone), localDate(toMs, zone))

    /**
     * Material's DatePicker reports the chosen day as UTC midnight. Convert it to the
     * local start of that same calendar day (what we store), and back.
     */
    fun pickerUtcToLocalStartMs(utcMs: Long, zone: ZoneId = systemZone()): Long =
        Instant.ofEpochMilli(utcMs).atZone(ZoneOffset.UTC).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()

    fun localStartToPickerUtcMs(localMs: Long, zone: ZoneId = systemZone()): Long =
        localDate(localMs, zone).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun formatFullDate(ms: Long, zone: ZoneId = systemZone()): String =
        digits(DateTimeFormatter.ofPattern("EEEE، d MMMM yyyy", arabic).format(Instant.ofEpochMilli(ms).atZone(zone)))

    fun formatShortDate(ms: Long, zone: ZoneId = systemZone()): String =
        digits(DateTimeFormatter.ofPattern("d MMMM yyyy", arabic).format(Instant.ofEpochMilli(ms).atZone(zone)))

    /** Every number in the app is written with Arabic digits, whatever the phone's own formatter gives. */
    fun digits(text: String): String = buildString(text.length) { text.forEach { append(if (it in '0'..'9') '٠' + (it - '0') else it) } }

    private val LATIN_WORD = Regex("[^\\s\u0600-\u06FF]*[A-Za-z][^\\s\u0600-\u06FF]*")

    /** [digits] for a whole text: what belongs to a Latin word, such as an address, stays as it is. */
    fun textDigits(text: String): String {
        if (text.none { it in '0'..'9' }) return text
        val out = StringBuilder(text.length)
        var from = 0
        for (word in LATIN_WORD.findAll(text)) {
            out.append(digits(text.substring(from, word.range.first))).append(word.value)
            from = word.range.last + 1
        }
        return out.append(digits(text.substring(from))).toString()
    }

    fun formatNumber(n: Long): String = digits(NumberFormat.getIntegerInstance(arabic).format(n))

    /** «٨ من ٢١»; before the first one it says so in words. */
    fun progress(done: Int, total: Int): String = if (done <= 0) "لم تبدأ بعد" else formatNumber(done.toLong()) + " من " + formatNumber(total.toLong())

    /** A year is written without a thousands mark: ١٤٤٨, not ١٬٤٤٨. */
    fun formatYear(year: Int): String = digits(year.toString())

    /** "يوم" / "يومين" / "N أيام" / "N يومًا" — Arabic count agreement for days. */
    fun daysPhrase(n: Long): String = when {
        n == 1L -> "يوم"
        n == 2L -> "يومين"
        n in 3..10 -> "${formatNumber(n)} أيام"
        else -> "${formatNumber(n)} يومًا"
    }

    /** Neutral relative label for a target date: اليوم / غدًا / أمس / بعد … / منذ … */
    fun relativeDayLabel(targetMs: Long, nowMs: Long, zone: ZoneId = systemZone()): String {
        val d = daysBetween(nowMs, targetMs, zone)
        return when {
            d == 0L -> "اليوم"
            d == 1L -> "غدًا"
            d == -1L -> "أمس"
            d > 1L -> "بعد ${daysPhrase(d)}"
            else -> "منذ ${daysPhrase(-d)}"
        }
    }

    // --- Calendar days (LocalDate.toEpochDay) used by tasks and the schedule ---

    fun todayEpochDay(zone: ZoneId = systemZone()): Long = LocalDate.now(zone).toEpochDay()

    fun epochDayOf(ms: Long, zone: ZoneId = systemZone()): Long = localDate(ms, zone).toEpochDay()

    /** DatePicker (UTC-midnight millis) <-> calendar day, with no time-zone drift. */
    fun epochDayToPickerUtcMs(day: Long): Long =
        LocalDate.ofEpochDay(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun pickerUtcMsToEpochDay(utcMs: Long): Long =
        Instant.ofEpochMilli(utcMs).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()

    fun formatDayFull(day: Long): String =
        digits(DateTimeFormatter.ofPattern("EEEE، d MMMM yyyy", arabic).format(LocalDate.ofEpochDay(day)))

    fun formatDayShort(day: Long): String =
        digits(DateTimeFormatter.ofPattern("d MMMM", arabic).format(LocalDate.ofEpochDay(day)))

    fun dayOfMonth(day: Long): String = formatNumber(LocalDate.ofEpochDay(day).dayOfMonth.toLong())

    fun weekdayShortAr(d: DayOfWeek): String = when (d) {
        DayOfWeek.SATURDAY -> "سبت"
        DayOfWeek.SUNDAY -> "أحد"
        DayOfWeek.MONDAY -> "اثنين"
        DayOfWeek.TUESDAY -> "ثلاثاء"
        DayOfWeek.WEDNESDAY -> "أربعاء"
        DayOfWeek.THURSDAY -> "خميس"
        DayOfWeek.FRIDAY -> "جمعة"
    }

    fun weekdayFullAr(d: DayOfWeek): String = when (d) {
        DayOfWeek.SATURDAY -> "السبت"
        DayOfWeek.SUNDAY -> "الأحد"
        DayOfWeek.MONDAY -> "الاثنين"
        DayOfWeek.TUESDAY -> "الثلاثاء"
        DayOfWeek.WEDNESDAY -> "الأربعاء"
        DayOfWeek.THURSDAY -> "الخميس"
        DayOfWeek.FRIDAY -> "الجمعة"
    }

    /** «ديسمبر ٢٠٢٦». */
    fun formatMonthYear(date: LocalDate): String = date.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, arabic) + " " + formatYear(date.year)

    /** اليوم / غدًا / أمس / بعد … / منذ … for a calendar day relative to [today]. */
    fun relativeEpochDayLabel(day: Long, today: Long): String {
        val d = day - today
        return when {
            d == 0L -> "اليوم"
            d == 1L -> "غدًا"
            d == -1L -> "أمس"
            d > 1L -> "بعد ${daysPhrase(d)}"
            else -> "منذ ${daysPhrase(-d)}"
        }
    }
}
