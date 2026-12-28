package com.wadhakkir.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.accountability.data.AccountabilityEntity
import com.wadhakkir.feature.accountability.data.AccountabilityItem
import com.wadhakkir.feature.accountability.data.AccountabilityRepository
import com.wadhakkir.feature.accountability.data.isDone
import com.wadhakkir.feature.azkar.data.AdhkarProgressPrefs
import com.wadhakkir.feature.azkar.data.AzkarRepository
import com.wadhakkir.feature.azkar.data.AzkarSection
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.content.data.DayAyah
import com.wadhakkir.feature.content.domain.DailyContent
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.data.HadithRepository
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.data.PrayerTimeEntity
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import com.wadhakkir.feature.quran.data.DailyQuranRepository
import com.wadhakkir.feature.quran.data.QuranTextRepository
import com.wadhakkir.feature.reminder.domain.ReminderSchedule
import com.wadhakkir.feature.today.domain.TodayWorship
import com.wadhakkir.feature.today.domain.UpcomingPrayer
import com.wadhakkir.feature.today.domain.Wird
import com.wadhakkir.feature.today.domain.WirdPart
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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

internal fun timesOf(row: PrayerTimeEntity?): Map<PrayerName, Int> =
    if (row == null) emptyMap()
    else PrayerName.entries.mapNotNull { name -> row.minuteOf(name)?.let { name to it } }.toMap()

/** [itemId] is the post to read, or null for the built-in line of the app. */
data class IntentionPrompt(val textAr: String, val itemId: Long?)

private const val INTENTION_TOPIC = "intention_general"

/** About four lines. */
private const val MAX_INTENTION = 150

/** The intention of one day, the same on «اليوم» and in «رمضان»: a published post, else the built-in line. */
internal fun intentionOf(content: ContentLibraryRepository, epochDay: Long): Flow<IntentionPrompt> =
    content.itemsIn(listOf(ContentSection.POSTS, ContentSection.INTENTION)).map { items ->
        val post = TodayWorship.ofTheDay(items.filter { it.topicId == INTENTION_TOPIC }.sortedBy { it.id }, epochDay)
        if (post != null) {
            // The post says what to intend; its title alone («نية العمل») does not.
            IntentionPrompt(post.bodyAr?.substringBefore('\n')?.takeIf { it.length <= MAX_INTENTION && it.isNotBlank() } ?: post.titleAr, post.id)
        } else {
            val zone = ZoneId.systemDefault()
            val noon = LocalDate.ofEpochDay(epochDay).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
            IntentionPrompt(ReminderSchedule.intention(noon, zone), null)
        }
    }

/** The first page. Everything on it is read from stores that have their own pages; it keeps nothing of its own. */
data class TodayState(
    val loading: Boolean = true,
    /** «الخميس ٢٤ ديسمبر» and «١٥ رجب ١٤٤٨». */
    val dateAr: String = "",
    val hijriAr: String = "",
    /** A city or an approximate position was chosen. Never guessed. */
    val locationConfigured: Boolean = false,
    val use24h: Boolean = false,
    val times: Map<PrayerName, Int> = emptyMap(),
    val nowMinute: Int = 0,
    val upcoming: UpcomingPrayer? = null,
    val intention: IntentionPrompt? = null,
    val wird: Wird = Wird(),
    val ayah: DayAyah? = null,
    val hadith: HadithEntity? = null,
    val reliabilityHintDismissed: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val prayers: PrayerRepository,
    location: Flow<PrayerLocation>,
    private val prefs: AppPrefs,
    quran: DailyQuranRepository,
    progress: AdhkarProgressPrefs,
    azkar: AzkarRepository,
    content: ContentLibraryRepository,
    quranText: QuranTextRepository,
    hadith: HadithRepository,
    accountability: AccountabilityRepository,
) : ViewModel() {
    private val day: Flow<Long> = localDay()

    private data class PrayerPart(val location: PrayerLocation, val today: PrayerTimeEntity?, val tomorrow: PrayerTimeEntity?)
    private data class WirdStores(val quran: DailyQuranEntity?, val marks: AccountabilityEntity?, val tapped: Map<String, Map<Int, Int>>)
    private data class Texts(val intention: IntentionPrompt, val ayah: DayAyah?, val hadith: HadithEntity?)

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
        combine(WirdPart.entries.mapNotNull { it.sectionId }.map { id -> progress.sectionProgress(id).map { id to it } }) { it.toMap() }

    val state: StateFlow<TodayState> = day.flatMapLatest { d ->
        val prayerPart = combine(location, prayers.observeToday(d), prayers.observeToday(d + 1), ::PrayerPart)
        val stores = combine(quran.observeToday(d), accountability.observeToday(d), tapped, ::WirdStores)
        val place = DailyContent.ayahFor(d)
        val ayah = quranText.ayat(place.surahNumber).map { rows -> DayAyah.of(place, rows.associate { it.ayah to it.textAr }) }
        val intention = intentionOf(content, d)
        val texts = combine(intention, ayah, hadith.ofTheDay(d), ::Texts)
        combine(prayerPart, stores, texts, prefs.settings, minuteClock()) { p, w, t, s, now -> build(d, p, w, t, s, now) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    private fun build(epochDay: Long, p: PrayerPart, w: WirdStores, texts: Texts, s: AppSettings, now: Long): TodayState {
        val zone = ZoneId.systemDefault()
        val times = if (p.location.isConfigured) timesOf(p.today) else emptyMap()
        val tomorrow = if (p.location.isConfigured) timesOf(p.tomorrow) else emptyMap()
        val local = Instant.ofEpochMilli(now).atZone(zone)
        val minute = local.hour * 60 + local.minute
        val hijri = HijriDates.from(LocalDate.ofEpochDay(epochDay), s.hijriAdjustment)
        return TodayState(
            loading = false,
            dateAr = WaDates.weekdayFullAr(LocalDate.ofEpochDay(epochDay).dayOfWeek) + " " + WaDates.formatDayShort(epochDay),
            hijriAr = "${WaDates.formatNumber(hijri.day.toLong())} ${hijri.monthNameAr} ${WaDates.formatYear(hijri.year)}",
            locationConfigured = p.location.isConfigured,
            use24h = s.use24hTime,
            times = times,
            nowMinute = minute,
            upcoming = TodayWorship.upcoming(times, tomorrow, now, zone),
            intention = texts.intention,
            wird = TodayWorship.wird(done(w), TodayWorship.sectionFor(minute, times[PrayerName.FAJR], times[PrayerName.ASR])),
            ayah = texts.ayah,
            hadith = texts.hadith,
            reliabilityHintDismissed = s.backgroundHintDismissed,
        )
    }

    /** Done by the counters, by the user's own Quran target, or by a mark in «حاسب نفسك». Nothing is ever assumed. */
    private fun done(w: WirdStores): Set<WirdPart> = WirdPart.entries.filter { part ->
        val mark = when (part) {
            WirdPart.MORNING -> AccountabilityItem.MORNING_ADHKAR
            WirdPart.QURAN -> AccountabilityItem.QURAN
            WirdPart.EVENING -> AccountabilityItem.EVENING_ADHKAR
            WirdPart.SLEEP -> AccountabilityItem.SLEEP_ADHKAR
        }
        if (w.marks?.isDone(mark) == true) return@filter true
        val id = part.sectionId ?: return@filter w.quran?.let { it.hasTarget && it.pagesRemaining == 0 && it.ayahsRemaining == 0 } == true
        val section = sections[id] ?: return@filter false
        TodayWorship.progress(id, section.title, section.items.map { it.count }, w.tapped[id].orEmpty()).let { it.total > 0 && it.done == it.total }
    }.toSet()

    fun dismissReliabilityHint() { viewModelScope.launch { keepRunning("WaToday", "hint") { prefs.setBackgroundHintDismissed(true) } } }
}
