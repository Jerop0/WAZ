package com.wadhakkir.feature.worship.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.accountability.data.AccountabilityEntity
import com.wadhakkir.feature.accountability.data.AccountabilityItem
import com.wadhakkir.feature.accountability.data.AccountabilityRepository
import com.wadhakkir.feature.accountability.data.isDone
import com.wadhakkir.feature.adhkar.data.DhikrRepository
import com.wadhakkir.feature.azkar.data.AdhkarProgressPrefs
import com.wadhakkir.feature.azkar.data.AzkarRepository
import com.wadhakkir.feature.azkar.data.AzkarSection
import com.wadhakkir.feature.fasting.data.FastingRepository
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.data.HadithRepository
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.data.PrayerTimeEntity
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.today.domain.DayTime
import com.wadhakkir.feature.today.domain.SectionProgress
import com.wadhakkir.feature.today.domain.TodayWorship
import com.wadhakkir.feature.today.domain.WirdPart
import com.wadhakkir.feature.today.donePartsOf
import com.wadhakkir.feature.today.localDay
import com.wadhakkir.feature.today.minuteClock
import com.wadhakkir.feature.worship.domain.NextFast
import com.wadhakkir.feature.worship.domain.WorshipNow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One of the five prayers of today. A prayer whose time has not come cannot be marked yet; without a city the app does not know. */
data class PrayerMark(val prayer: PrayerName, val timeAr: String, val done: Boolean, val canMark: Boolean)

/** The card «الآن»: what fits this hour, what is done of it, and where its button leads. */
data class NowCard(val titleAr: String, val aboutAr: String, val buttonAr: String, val route: String)

/** What the page shows; everything is read from the pages that own it. Each line is null until it is known. */
data class WorshipState(
    val now: NowCard? = null,
    val marks: List<PrayerMark> = emptyList(),
    val prayerAr: String? = null,
    val adhkarAr: String? = null,
    val ownAdhkarAr: String? = null,
    val fastingAr: String? = null,
    val hijriAr: String? = null,
    val provisionAr: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class WorshipViewModel(
    private val prayers: PrayerRepository,
    location: Flow<PrayerLocation>,
    settings: Flow<AppSettings>,
    private val accountability: AccountabilityRepository,
    private val progress: AdhkarProgressPrefs,
    azkar: AzkarRepository,
    own: DhikrRepository,
    fasting: FastingRepository,
    hadith: HadithRepository,
) : ViewModel() {
    private data class Day(val location: PrayerLocation, val row: PrayerTimeEntity?, val marks: AccountabilityEntity?, val tapped: Map<String, Map<Int, Int>>)
    private data class Beside(val hadith: HadithEntity?, val own: Int, val fastingAr: String?)

    private val sections: Map<String, AzkarSection> by lazy { azkar.sections().associateBy { it.id } }
    private val tapped: Flow<Map<String, Map<Int, Int>>> =
        combine(WirdPart.entries.mapNotNull { it.sectionId }.map { id -> progress.sectionProgress(id).map { id to it } }) { it.toMap() }

    val state: StateFlow<WorshipState> = localDay().flatMapLatest { day ->
        val today = LocalDate.ofEpochDay(day)
        val beside = combine(hadith.ofTheDay(day), own.observeActive(day), settings) { h, all, _ ->
            val of = fasting.calendar()
            Beside(h, all.size, NextFast.words((0L..NextFast.DAYS_AHEAD).map { of(today.plusDays(it)) }))
        }
        combine(combine(location, prayers.observeToday(day), accountability.observeToday(day), tapped, ::Day), beside, settings, minuteClock()) { d, b, s, now -> build(day, d, b, s, now) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorshipState())

    private fun build(epochDay: Long, d: Day, b: Beside, s: AppSettings, now: Long): WorshipState {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.ofEpochDay(epochDay)
        val times = timesOn(d.location, today, zone)
        val minute = Instant.ofEpochMilli(now).atZone(zone).let { it.hour * 60 + it.minute }
        val done = donePartsOf(sections, d.marks, d.tapped, null)
        val next = TodayWorship.next(times, timesOn(d.location, today.plusDays(1), zone), now, zone)
        fun clock(minute: Int) = TaskSchedule.formatClock(minute, s.use24hTime)
        fun progressOf(part: WirdPart) = sections[part.sectionId]?.let { sec -> TodayWorship.progress(sec.id, sec.title, sec.items.map { it.count }, d.tapped[sec.id].orEmpty()) }
        // The adhkar that stand on the card are those of this half of the day.
        val adhkar = progressOf(WirdPart.entries.first { it.sectionId == TodayWorship.sectionFor(minute, times[DayTime.FAJR], times[DayTime.ASR]) })
        val marked = PrayerName.entries.count { d.row?.isDone(it) == true } + AccountabilityItem.entries.count { d.marks?.isDone(it) == true }
        val hijri = HijriDates.from(today, s.hijriAdjustment)
        return WorshipState(
            now = nowCard(WorshipNow.of(minute, times, done), ::progressOf, b.hadith),
            marks = PrayerName.entries.map { p ->
                val at = times[DayTime.entries.first { it.prayer == p }]
                PrayerMark(p, at?.let(::clock).orEmpty(), d.row?.isDone(p) == true, at == null || at <= minute)
            },
            prayerAr = if (!d.location.isConfigured) "اختر مدينتك" else next?.let { "${it.prayer.prayer.labelAr} ${clock(it.prayer.minuteOfDay)}" },
            adhkarAr = adhkar?.let { "${it.titleAr}: ${WaDates.progress(it.done, it.total)}" },
            ownAdhkarAr = when (b.own) { 0 -> "أضف ذكرًا وعُدَّه"; 1 -> "ذكر واحد"; 2 -> "ذكران"; else -> WaDates.formatNumber(b.own.toLong()) + if (b.own % 100 in 3..10) " أذكار" else " ذكرًا" },
            fastingAr = b.fastingAr ?: "أيامه وأسراره",
            hijriAr = "${WaDates.formatNumber(hijri.day.toLong())} ${hijri.monthNameAr} ${WaDates.formatYear(hijri.year)}",
            provisionAr = WaDates.progress(marked, PrayerName.entries.size + AccountabilityItem.entries.size),
        )
    }

    private fun timesOn(place: PrayerLocation, date: LocalDate, zone: ZoneId): Map<DayTime, Int> {
        val (lat, lon) = (place.lat ?: return emptyMap()) to (place.lon ?: return emptyMap())
        val offset = date.atTime(12, 0).atZone(zone).offset.totalSeconds / 3600.0
        return DayTime.of(place.timesOn(date, offset), PrayerTimes.sunrise(date, lat, lon, offset))
    }

    private fun nowCard(now: WorshipNow, progressOf: (WirdPart) -> SectionProgress?, hadith: HadithEntity?): NowCard? {
        val part = now.kind.part
        return when {
            part != null -> progressOf(part)?.let { NowCard(it.titleAr, WaDates.progress(it.done, it.total), if (it.done > 0) "أكمل" else "ابدأ", "adhkar/${it.sectionId}") }
            now.kind == WorshipNow.Kind.AFTER_PRAYER -> NowCard("أذكار بعد صلاة ${now.prayer?.labelAr.orEmpty()}", "ما يقال بعد السلام", "اقرأها", "adhkar/hisn_25")
            else -> hadith?.let { NowCard("حديث اليوم", ShareText.referenceOf(it), "اقرأه", "hadith/${it.id}") }
        }
    }

    /** The same mark as in «زادي اليوم» and on the widget. */
    fun mark(prayer: PrayerName, done: Boolean) {
        viewModelScope.launch { keepRunning("WaWorship", "a mark") { prayers.setDone(WaDates.todayEpochDay(), prayer, done) } }
    }
}
