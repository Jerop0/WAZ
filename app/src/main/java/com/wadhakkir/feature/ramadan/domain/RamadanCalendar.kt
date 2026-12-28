package com.wadhakkir.feature.ramadan.domain

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Ramadan dates of one region and Hijri year. [confirmed] is true only after the region's authority
 * announced the crescent sighting; until then [start] is an expectation (`موعد متوقع`).
 */
data class RamadanSeason(
    val hijriYear: Int,
    val start: LocalDate,
    /** Last day of Ramadan when announced; unknown before (the month has 29 or 30 days). */
    val end: LocalDate?,
    val confirmed: Boolean,
    val announcementUrl: String? = null,
    val updatedAt: String? = null,
) {
    /** The last day still treated as Ramadan: the announced end, else the 30th day. */
    val lastDay: LocalDate get() = end ?: start.plusDays(29)
}

data class RamadanRegion(
    val id: String,
    val nameAr: String,
    val timeZone: String,
    val authorityAr: String,
    val authorityUrl: String?,
    val seasons: List<RamadanSeason>,
) {
    val zone: ZoneId get() = runCatching { ZoneId.of(timeZone) }.getOrDefault(ZoneId.systemDefault())
}

data class RamadanDates(val updatedAt: String?, val regions: List<RamadanRegion>) {
    fun region(id: String?): RamadanRegion? = regions.firstOrNull { it.id == id } ?: regions.firstOrNull()
}

/** The hub's state on one local calendar day. */
sealed interface RamadanPhase {
    /** Before the month: [daysLeft] date boundaries between today and the first fasting day (>= 1). */
    data class Preparing(val season: RamadanSeason, val daysLeft: Int) : RamadanPhase

    /** During the month: [day] is the local Ramadan day, 1-based. */
    data class Active(val season: RamadanSeason, val day: Int) : RamadanPhase

    /** The last known month has ended and the next one's date is not published yet. */
    data class After(val season: RamadanSeason) : RamadanPhase

    /** No dates for this region. */
    data object Unknown : RamadanPhase
}

object RamadanCalendar {
    const val TITLE_PREPARING = "الاستعداد لرمضان"
    const val TITLE_ACTIVE = "رمضان"
    const val TITLE_AFTER = "بعد رمضان"
    const val LABEL_EXPECTED = "موعد متوقع"
    const val LABEL_CONFIRMED = "تم تأكيد الموعد رسميًا"

    /** Today's date in the region's own time zone (never the device's, never ms / 86 400 000). */
    fun today(region: RamadanRegion, nowMs: Long): LocalDate = Instant.ofEpochMilli(nowMs).atZone(region.zone).toLocalDate()

    fun phase(region: RamadanRegion?, today: LocalDate): RamadanPhase {
        val seasons = region?.seasons?.sortedBy { it.start }.orEmpty()
        if (seasons.isEmpty()) return RamadanPhase.Unknown
        seasons.firstOrNull { !today.isBefore(it.start) && !today.isAfter(it.lastDay) }?.let {
            return RamadanPhase.Active(it, ChronoUnit.DAYS.between(it.start, today).toInt() + 1)
        }
        seasons.firstOrNull { it.start.isAfter(today) }?.let {
            return RamadanPhase.Preparing(it, ChronoUnit.DAYS.between(today, it.start).toInt())
        }
        return RamadanPhase.After(seasons.last())
    }

    /** The title of the page; the tab is always «رمضان». */
    fun title(phase: RamadanPhase): String = when (phase) {
        is RamadanPhase.Active -> TITLE_ACTIVE
        is RamadanPhase.After -> TITLE_AFTER
        else -> TITLE_PREPARING
    }

    /** The month that ended within the last [days] days, so its closing stands beside the next countdown. */
    fun justEnded(region: RamadanRegion?, today: LocalDate, days: Long = 40): RamadanSeason? =
        region?.seasons?.filter { it.lastDay.isBefore(today) && !it.lastDay.isBefore(today.minusDays(days)) }?.maxByOrNull { it.start }

    /** The season whose preparation plan the hub shows (the upcoming, current or last one). */
    fun planYear(phase: RamadanPhase): Int? = when (phase) {
        is RamadanPhase.Preparing -> phase.season.hijriYear
        is RamadanPhase.Active -> phase.season.hijriYear
        is RamadanPhase.After -> phase.season.hijriYear
        RamadanPhase.Unknown -> null
    }

    /**
     * Which copy of the dates to use. An app update can bundle newer dates than the copy cached from
     * the server long ago, so the cached one wins only when it is at least as recent.
     */
    fun newest(cached: RamadanDates?, bundled: RamadanDates?): RamadanDates? {
        val usable = cached?.takeIf { it.regions.isNotEmpty() } ?: return bundled
        if (bundled == null || bundled.regions.isEmpty()) return usable
        fun at(d: RamadanDates): Instant = runCatching { Instant.parse(d.updatedAt.orEmpty()) }.getOrDefault(Instant.EPOCH)
        return if (at(usable).isBefore(at(bundled))) bundled else usable
    }

    /** Parses the shared dates file (backend/data/ramadan_dates.json, served at /api/v1/ramadan). */
    fun parse(json: String): RamadanDates {
        val o = JSONObject(json)
        val regions = o.optJSONArray("regions")
        return RamadanDates(
            updatedAt = o.optString("updatedAt").takeIf { it.isNotBlank() && it != "null" },
            regions = (0 until (regions?.length() ?: 0)).map { i ->
                val r = regions!!.getJSONObject(i)
                val seasons = r.optJSONArray("seasons")
                RamadanRegion(
                    id = r.getString("id"),
                    nameAr = r.getString("nameAr"),
                    timeZone = r.getString("timeZone"),
                    authorityAr = r.getString("authorityAr"),
                    authorityUrl = r.optString("authorityUrl").takeIf { it.isNotBlank() && it != "null" },
                    seasons = (0 until (seasons?.length() ?: 0)).map { j ->
                        val s = seasons!!.getJSONObject(j)
                        RamadanSeason(
                            hijriYear = s.getInt("hijriYear"),
                            start = LocalDate.parse(s.getString("start")),
                            end = s.optString("end").takeIf { it.isNotBlank() && it != "null" }?.let(LocalDate::parse),
                            confirmed = s.optString("status") == "confirmed",
                            announcementUrl = s.optString("announcementUrl").takeIf { it.isNotBlank() && it != "null" },
                            updatedAt = s.optString("updatedAt").takeIf { it.isNotBlank() && it != "null" },
                        )
                    },
                )
            },
        )
    }

    /**
     * Optional planning suggestions — not conditions of a valid Ramadan, not a religious checklist.
     * The user picks, edits or ignores them.
     */
    val SUGGESTIONS: List<String> = listOf(
        "مراجعة أحكام الصيام من مصدر موثوق",
        "وضع خطة واقعية لقراءة القرآن",
        "تحديد ورد يومي من الأذكار",
        "تنظيم أوقات النوم والعمل والعبادة",
        "تحديد هدف شخصي في الصلاة والقيام",
        "التوبة وترك عادة أريد تغييرها",
        "ترتيب الالتزامات العائلية والعملية حتى لا تطغى على العبادة",
        "إعداد قائمة أدعية واحتياجات شخصية",
    )
}
