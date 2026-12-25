package com.wadhakkir.feature.prayer.domain

import com.wadhakkir.feature.prayer.data.CalculationMethod
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure astronomical prayer-time calculation (no Android imports; JVM-tested). Port of the
 * well-known praytimes.org algorithm. Needs the selected city's latitude/longitude, the
 * local time-zone offset for the date, the calculation [CalculationMethod], and the Asr
 * convention. Returns minutes-from-local-midnight for each of the five daily prayers.
 *
 * Requires geographical coordinates — the device clock/zone alone cannot produce accurate
 * times (see docs/HANDOFF_V1_RESTRUCTURE.md §6). No GPS: coordinates come from a city the
 * user picks from the bundled list.
 */
object PrayerTimes {

    enum class AsrMethod { STANDARD, HANAFI }

    private data class Params(
        val fajrAngle: Double,
        val ishaAngle: Double?,       // null => use ishaIntervalMin after maghrib
        val ishaIntervalMin: Int = 0,
        val maghribAngle: Double = 0.833, // sunset (standard)
    )

    private fun paramsOf(method: CalculationMethod): Params = when (method) {
        CalculationMethod.MWL -> Params(18.0, 17.0)
        CalculationMethod.ISNA -> Params(15.0, 15.0)
        CalculationMethod.EGYPT -> Params(19.5, 17.5)
        CalculationMethod.MAKKAH -> Params(18.5, null, ishaIntervalMin = 90)
        CalculationMethod.KARACHI -> Params(18.0, 18.0)
        CalculationMethod.TEHRAN -> Params(17.7, 14.0)
        CalculationMethod.JAFARI -> Params(16.0, 14.0)
        CalculationMethod.CUSTOM -> Params(18.0, 17.0)
    }

    /** @return minutes-from-midnight per prayer, or an empty map if times are undefined. */
    fun compute(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        timezoneOffsetHours: Double,
        method: CalculationMethod,
        asr: AsrMethod = AsrMethod.STANDARD,
    ): Map<PrayerName, Int> {
        val p = paramsOf(method)
        val jDate = julianDate(date.year, date.monthValue, date.dayOfMonth) - longitude / (15.0 * 24.0)

        // Initial guesses (hours) -> day portions.
        var fajr = 5.0 / 24.0
        var dhuhr = 12.0 / 24.0
        var asrT = 13.0 / 24.0
        var sunset = 18.0 / 24.0
        var maghrib = 18.0 / 24.0
        var isha = 18.0 / 24.0

        // Two iterations converge to minute accuracy. The results are hours, and the next iteration needs them as a
        // part of the day again: until 1.0.1 the hours went in as days, so each time was that of the sun many days
        // later (Maghrib in Cairo was 21 minutes early in September).
        repeat(2) {
            fajr = sunAngleTime(jDate, latitude, p.fajrAngle, fajr, ccw = true) / 24.0
            dhuhr = midDay(jDate, dhuhr) / 24.0
            asrT = asrTime(jDate, latitude, asrFactor(asr), asrT) / 24.0
            sunset = sunAngleTime(jDate, latitude, 0.833, sunset, ccw = false) / 24.0
            maghrib = sunAngleTime(jDate, latitude, p.maghribAngle, maghrib, ccw = false) / 24.0
            isha = if (p.ishaAngle != null) sunAngleTime(jDate, latitude, p.ishaAngle, isha, ccw = false) / 24.0 else sunset
        }
        fajr *= 24.0; dhuhr *= 24.0; asrT *= 24.0; sunset *= 24.0; maghrib *= 24.0; isha *= 24.0

        val tzAdjust = timezoneOffsetHours - longitude / 15.0
        val fajrH = fajr + tzAdjust
        val dhuhrH = dhuhr + tzAdjust + 1.0 / 60.0 // +1 min safety past zenith
        val asrH = asrT + tzAdjust
        val maghribH = maghrib + tzAdjust
        val ishaH = if (p.ishaAngle != null) isha + tzAdjust else (sunset + tzAdjust) + p.ishaIntervalMin / 60.0

        val result = linkedMapOf<PrayerName, Int>()
        listOf(
            PrayerName.FAJR to fajrH, PrayerName.DHUHR to dhuhrH, PrayerName.ASR to asrH,
            PrayerName.MAGHRIB to maghribH, PrayerName.ISHA to ishaH,
        ).forEach { (name, h) ->
            val minutes = toMinutes(h) ?: return emptyMap()
            result[name] = minutes
        }
        return result
    }

    /** Separate from the five required prayers. No time is fabricated during polar day/night. */
    fun sunrise(date: LocalDate, latitude: Double, longitude: Double, offsetHours: Double): Int? {
        val jd = julianDate(date.year, date.monthValue, date.dayOfMonth) - longitude / 360.0
        var hours = 6.0
        repeat(2) { hours = sunAngleTime(jd, latitude, 0.833, hours / 24.0, ccw = true) }
        return toMinutes(hours + offsetHours - longitude / 15.0)
    }

    data class Night(val isha: Int, val dawn: Int, val lastThird: Int, val middle: Int)

    /** Use elapsed duration across DST changes, measured from sunset to the following dawn. */
    fun night(date: LocalDate, zone: java.time.ZoneId, sunset: Int, isha: Int, dawn: Int): Night? {
        if (listOf(sunset, isha, dawn).any { it !in 0..1439 }) return null
        fun at(day: LocalDate, minute: Int) = day.atTime(minute / 60, minute % 60).atZone(zone)
        val start = at(date, sunset)
        val end = at(date.plusDays(1), dawn)
        val prayer = at(if (isha < sunset) date.plusDays(1) else date, isha)
        if (!prayer.isAfter(start) || !prayer.isBefore(end)) return null
        val length = java.time.Duration.between(start, end).seconds
        val third = end.minusSeconds(length / 3)
        val middle = start.plusSeconds(length / 2)
        return Night(isha, dawn, third.hour * 60 + third.minute, middle.hour * 60 + middle.minute)
    }

    private fun asrFactor(asr: AsrMethod) = if (asr == AsrMethod.HANAFI) 2.0 else 1.0

    // --- astronomy (degrees-based trig) ---

    private fun dtr(d: Double) = d * Math.PI / 180.0
    private fun rtd(r: Double) = r * 180.0 / Math.PI
    private fun sinD(d: Double) = sin(dtr(d))
    private fun cosD(d: Double) = cos(dtr(d))
    private fun tanD(d: Double) = tan(dtr(d))
    private fun arcsinD(x: Double) = rtd(asin(x))
    private fun arccosD(x: Double) = rtd(acos(x))
    private fun arccotD(x: Double) = rtd(atan(1.0 / x))
    private fun arctan2D(y: Double, x: Double) = rtd(atan2(y, x))
    private fun fixAngle(a: Double) = fix(a, 360.0)
    private fun fixHour(a: Double) = fix(a, 24.0)
    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return if (r < 0) r + b else r }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year; var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private data class SunPos(val declination: Double, val equation: Double)

    private fun sunPosition(jd: Double): SunPos {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinD(g) + 0.020 * sinD(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = arctan2D(cosD(e) * sinD(l), cosD(l)) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = arcsinD(sinD(e) * sinD(l))
        return SunPos(decl, eqt)
    }

    private fun midDay(jDate: Double, time: Double): Double {
        val eqt = sunPosition(jDate + time).equation
        return fixHour(12.0 - eqt)
    }

    private fun sunAngleTime(jDate: Double, lat: Double, angle: Double, time: Double, ccw: Boolean): Double {
        val decl = sunPosition(jDate + time).declination
        val noon = midDay(jDate, time)
        val inner = (-sinD(angle) - sinD(decl) * sinD(lat)) / (cosD(decl) * cosD(lat))
        val t = (1.0 / 15.0) * arccosD(inner)
        return noon + if (ccw) -t else t
    }

    private fun asrTime(jDate: Double, lat: Double, factor: Double, time: Double): Double {
        val decl = sunPosition(jDate + time).declination
        val angle = -arccotD(factor + tanD(abs(lat - decl)))
        return sunAngleTime(jDate, lat, angle, time, ccw = false)
    }

    private fun toMinutes(hours: Double): Int? {
        if (hours.isNaN() || hours.isInfinite()) return null
        val h = fixHour(hours + 0.5 / 60.0) // round to nearest minute
        return (floor(h * 60.0)).toInt().coerceIn(0, 24 * 60 - 1)
    }
}
