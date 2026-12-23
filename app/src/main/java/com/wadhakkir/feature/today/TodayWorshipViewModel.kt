package com.wadhakkir.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.adhkar.data.DhikrRepository
import com.wadhakkir.feature.azkar.data.AdhkarProgressPrefs
import com.wadhakkir.feature.azkar.data.AzkarRepository
import com.wadhakkir.feature.azkar.data.AzkarSection
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.data.PrayerTimeEntity
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import com.wadhakkir.feature.quran.data.DailyQuranRepository
import com.wadhakkir.feature.reminder.domain.ReminderSchedule
import com.wadhakkir.feature.today.domain.SectionProgress
import com.wadhakkir.feature.today.domain.TodayWorship
import com.wadhakkir.feature.today.domain.UpcomingPrayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The time now, then again at every new minute. */
internal fun minuteClock(): Flow<Long> = flow {
    while (true) {
        val now = System.currentTimeMillis()
        emit(now)
        delay(60_000L - now % 60_000L)
    }
}

/** Today's local day, and the next one when midnight passes while the app is open. */
internal fun localDay(): Flow<Long> = minuteClock().map { WaDates.epochDayOf(it) }.distinctUntilChanged()

/** [itemId] is the post to read, or null for the built-in editorial line. */
data class IntentionPrompt(val textAr: String, val itemId: Long?)

data class TodayWorshipState(
    val loading: Boolean = true,
    /** A city or a one-time approximate position was chosen. Never guessed. */
    val locationConfigured: Boolean = false,
    val use24h: Boolean = false,
    val times: Map<PrayerName, Int> = emptyMap(),
    val upcoming: UpcomingPrayer? = null,
    val prayersDone: Set<PrayerName> = emptySet(),
    val intention: IntentionPrompt? = null,
    val quran: DailyQuranEntity? = null,
    val dhikrDone: Int = 0,
    val dhikrTotal: Int = 0,
    val adhkar: SectionProgress? = null,
)

/**
 * The worship part of Today. It only reads the existing prayer, Quran, Wird and adhkar stores; it has no
 * state of its own. Prayer times are filled through the same repository call as the prayer screen.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayWorshipViewModel(
    private val prayers: PrayerRepository,
    location: Flow<PrayerLocation>,
    settings: Flow<AppSettings>,
    quran: DailyQuranRepository,
    dhikr: DhikrRepository,
    progress: AdhkarProgressPrefs,
    azkar: AzkarRepository,
    content: ContentLibraryRepository,
) : ViewModel() {

    private val clock: Flow<Long> = minuteClock()
    private val day: Flow<Long> = localDay()

    private data class PrayerPart(val location: PrayerLocation, val today: PrayerTimeEntity?, val tomorrow: PrayerTimeEntity?)
    private data class WirdPart(val quran: DailyQuranEntity?, val dhikrDone: Int, val dhikrTotal: Int, val tapped: Map<String, Map<Int, Int>>)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            combine(day, location.distinctUntilChanged()) { d, l -> d to l }.collect { (d, l) ->
                if (l.isConfigured) keepRunning("WaToday", "prayer times") { listOf(d, d + 1).forEach { prayers.autofillTimes(it, l, offsetHours(it)) } }
            }
        }
    }

    private fun offsetHours(epochDay: Long): Double {
        val zone = ZoneId.systemDefault()
        val noon = LocalDate.ofEpochDay(epochDay).atTime(12, 0).atZone(zone).toInstant()
        return zone.rules.getOffset(noon).totalSeconds / 3600.0
    }

    private val sections: Map<String, AzkarSection> by lazy { azkar.sections().associateBy { it.id } }

    private val tapped: Flow<Map<String, Map<Int, Int>>> =
        combine(DAILY_SECTIONS.map { id -> progress.sectionProgress(id).map { id to it } }) { it.toMap() }

    val state: StateFlow<TodayWorshipState> = day.flatMapLatest { d ->
        val prayerPart = combine(location, prayers.observeToday(d), prayers.observeToday(d + 1), ::PrayerPart)
        val wirdPart = combine(quran.observeToday(d), dhikr.observeActive(d), tapped) { q, list, taps ->
            val counted = list.filter { it.target > 0 }
            WirdPart(q, counted.count { it.isComplete }, counted.size, taps)
        }
        val intention = content.itemsIn(listOf(ContentSection.POSTS, ContentSection.INTENTION)).map { items ->
            val post = TodayWorship.ofTheDay(items.filter { it.topicId == INTENTION_TOPIC }.sortedBy { it.id }, d)
            if (post != null) {
                IntentionPrompt(post.titleAr, post.id)
            } else {
                val zone = ZoneId.systemDefault()
                val noon = LocalDate.ofEpochDay(d).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
                IntentionPrompt(ReminderSchedule.intention(noon, zone), null)
            }
        }
        combine(prayerPart, wirdPart, intention, settings, clock) { p, w, prompt, s, now -> build(p, w, prompt, s, now) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayWorshipState())

    private fun build(p: PrayerPart, w: WirdPart, prompt: IntentionPrompt, s: AppSettings, now: Long): TodayWorshipState {
        val zone = ZoneId.systemDefault()
        val times = if (p.location.isConfigured) timesOf(p.today) else emptyMap()
        val tomorrow = if (p.location.isConfigured) timesOf(p.tomorrow) else emptyMap()
        val local = Instant.ofEpochMilli(now).atZone(zone)
        val sectionId = TodayWorship.sectionFor(local.hour * 60 + local.minute, times[PrayerName.FAJR], times[PrayerName.ASR])
        return TodayWorshipState(
            loading = false,
            locationConfigured = p.location.isConfigured,
            use24h = s.use24hTime,
            times = times,
            upcoming = TodayWorship.upcoming(times, tomorrow, now, zone),
            prayersDone = PrayerName.entries.filter { p.today?.isDone(it) == true }.toSet(),
            intention = prompt,
            quran = w.quran,
            dhikrDone = w.dhikrDone,
            dhikrTotal = w.dhikrTotal,
            adhkar = sections[sectionId]?.let { section ->
                TodayWorship.progress(sectionId, section.title, section.items.map { it.count }, w.tapped[sectionId].orEmpty())
            },
        )
    }

    private fun timesOf(row: PrayerTimeEntity?): Map<PrayerName, Int> =
        if (row == null) emptyMap()
        else PrayerName.entries.mapNotNull { name -> row.minuteOf(name)?.let { name to it } }.toMap()

    private companion object {
        val DAILY_SECTIONS = listOf("morning", "evening", "sleep")
        const val INTENTION_TOPIC = "intention_general"
    }
}
