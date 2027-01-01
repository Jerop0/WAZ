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
import com.wadhakkir.feature.content.data.ContentRepository
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.content.data.DayAyah
import com.wadhakkir.feature.content.domain.DailyContent
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.data.HadithRepository
import com.wadhakkir.feature.hadith.data.savedKey
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.data.PrayerTimeEntity
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import com.wadhakkir.feature.quran.data.DailyQuranRepository
import com.wadhakkir.feature.quran.data.QuranTextRepository
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.reminder.domain.ReminderSchedule
import com.wadhakkir.feature.today.domain.TodayWorship
import com.wadhakkir.feature.today.domain.DayTime
import com.wadhakkir.feature.today.domain.NextTime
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

/** Done by the counters, by the user's own Quran target, or by a mark in «زادي اليوم». Nothing is ever assumed. */
internal fun donePartsOf(sections: Map<String, AzkarSection>, marks: AccountabilityEntity?, tapped: Map<String, Map<Int, Int>>, quran: DailyQuranEntity?): Set<WirdPart> = WirdPart.entries.filter { part ->
    val mark = when (part) {
        WirdPart.MORNING -> AccountabilityItem.MORNING_ADHKAR
        WirdPart.QURAN -> AccountabilityItem.QURAN
        WirdPart.EVENING -> AccountabilityItem.EVENING_ADHKAR
        WirdPart.SLEEP -> AccountabilityItem.SLEEP_ADHKAR
    }
    if (marks?.isDone(mark) == true) return@filter true
    val id = part.sectionId ?: return@filter quran?.let { it.hasTarget && it.pagesRemaining == 0 && it.ayahsRemaining == 0 } == true
    val section = sections[id] ?: return@filter false
    TodayWorship.progress(id, section.title, section.items.map { it.count }, tapped[id].orEmpty()).let { it.total > 0 && it.done == it.total }
}.toSet()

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
    /** «١٥ رجب». */
    val hijriShortAr: String = "",
    /** A city or an approximate position was chosen. Never guessed. */
    val locationConfigured: Boolean = false,
    val use24h: Boolean = false,
    /** The five prayers and sunrise. */
    val times: Map<DayTime, Int> = emptyMap(),
    val next: NextTime? = null,
    /** «زادي اليوم»: what was marked today, of all that can be. */
    val marked: Int = 0,
    val markable: Int = PrayerName.entries.size + AccountabilityItem.entries.size,
    val intention: IntentionPrompt? = null,
    val wird: Wird = Wird(),
    /** The part of the wird that fits the hour: what it is, how much of it is left, and whether it was begun. */
    val wirdTitle: String = "",
    val wirdDetail: String = "",
    val wirdStarted: Boolean = false,
    /** Where the user stopped in the Quran. */
    val quranSurah: Int = 1,
    val quranAyah: Int = 1,
    val ayah: DayAyah? = null,
    val ayahSaved: Boolean = false,
    val hadith: HadithEntity? = null,
    val hadithSaved: Boolean = false,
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
    private val content: ContentLibraryRepository,
    private val savedAyat: ContentRepository,
    private val quranText: QuranTextRepository,
    private val pages: () -> MadinahPageIndex,
    hadith: HadithRepository,
    accountability: AccountabilityRepository,
) : ViewModel() {
    private val day: Flow<Long> = localDay()

    private data class PrayerPart(val location: PrayerLocation, val today: PrayerTimeEntity?, val tomorrow: PrayerTimeEntity?)
    private data class WirdStores(val quran: DailyQuranEntity?, val marks: AccountabilityEntity?, val tapped: Map<String, Map<Int, Int>>)
    private data class Texts(
        val intention: IntentionPrompt, val ayah: DayAyah?, val hadith: HadithEntity?, val savedAyat: Set<String>, val saved: Set<String>,
    )

    /** The Quran page the user stopped at, or the first one. */
    private data class Spot(val surahAr: String, val page: Int?)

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

    private fun sunrise(l: PrayerLocation, epochDay: Long): Int? =
        if (l.lat == null || l.lon == null) null else PrayerTimes.sunrise(LocalDate.ofEpochDay(epochDay), l.lat, l.lon, offsetHours(epochDay))

    private val sections: Map<String, AzkarSection> by lazy { azkar.sections().associateBy { it.id } }

    private val tapped: Flow<Map<String, Map<Int, Int>>> =
        combine(WirdPart.entries.mapNotNull { it.sectionId }.map { id -> progress.sectionProgress(id).map { id to it } }) { it.toMap() }

    private val spot: Flow<Spot> = combine(
        prefs.settings.map { it.lastQuranSurah.coerceAtLeast(1) to it.lastQuranAyah.coerceAtLeast(1) }.distinctUntilChanged(), quranText.surahs(),
    ) { (surah, ayah), names ->
        Spot(names.firstOrNull { it.number == surah }?.nameAr.orEmpty(), runCatching { pages().pageForAyah(surah, ayah) }.getOrNull())
    }

    val state: StateFlow<TodayState> = day.flatMapLatest { d ->
        val prayerPart = combine(location, prayers.observeToday(d), prayers.observeToday(d + 1), ::PrayerPart)
        val stores = combine(quran.observeToday(d), accountability.observeToday(d), tapped, ::WirdStores)
        val place = DailyContent.ayahFor(d)
        val ayah = quranText.ayat(place.surahNumber).map { rows -> DayAyah.of(place, rows.associate { it.ayah to it.textAr }) }
        val intention = intentionOf(content, d)
        val texts = combine(intention, ayah, hadith.ofTheDay(d), savedAyat.observeSavedRefs(), content.favoriteKeys(), ::Texts)
        val settings = combine(prefs.settings, spot) { s, at -> s to at }
        combine(prayerPart, stores, texts, settings, minuteClock()) { p, w, t, (s, at), now -> build(d, p, w, t, s, at, now) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    private fun build(epochDay: Long, p: PrayerPart, w: WirdStores, texts: Texts, s: AppSettings, spot: Spot, now: Long): TodayState {
        val zone = ZoneId.systemDefault()
        val times = if (p.location.isConfigured) timesOf(p.today) else emptyMap()
        val tomorrow = if (p.location.isConfigured) timesOf(p.tomorrow) else emptyMap()
        val local = Instant.ofEpochMilli(now).atZone(zone)
        val minute = local.hour * 60 + local.minute
        val hijri = HijriDates.from(LocalDate.ofEpochDay(epochDay), s.hijriAdjustment)
        val wird = TodayWorship.wird(donePartsOf(sections, w.marks, w.tapped, w.quran), TodayWorship.sectionFor(minute, times[PrayerName.FAJR], times[PrayerName.ASR]))
        val section = wird.next?.sectionId?.let(sections::get)?.let { sec -> TodayWorship.progress(sec.id, sec.title, sec.items.map { it.count }, w.tapped[sec.id].orEmpty()) }
        return TodayState(
            loading = false,
            dateAr = WaDates.weekdayFullAr(LocalDate.ofEpochDay(epochDay).dayOfWeek) + " " + WaDates.formatDayShort(epochDay),
            hijriAr = "${WaDates.formatNumber(hijri.day.toLong())} ${hijri.monthNameAr} ${WaDates.formatYear(hijri.year)}",
            locationConfigured = p.location.isConfigured,
            use24h = s.use24hTime,
            times = DayTime.of(times, sunrise(p.location, epochDay)),
            next = TodayWorship.next(DayTime.of(times, sunrise(p.location, epochDay)), DayTime.of(tomorrow, null), now, zone),
            marked = PrayerName.entries.count { p.today?.isDone(it) == true } + AccountabilityItem.entries.count { w.marks?.isDone(it) == true },
            intention = texts.intention,
            hijriShortAr = "${WaDates.formatNumber(hijri.day.toLong())} ${hijri.monthNameAr}",
            wird = wird,
            wirdTitle = when (wird.next) {
                null -> ""
                WirdPart.QURAN -> if (spot.surahAr.isEmpty()) "ورد القرآن" else "سورة ${spot.surahAr}"
                else -> section?.titleAr.orEmpty()
            },
            wirdDetail = when (wird.next) {
                null -> ""
                WirdPart.QURAN -> listOfNotNull(spot.page?.let { "الصفحة ${WaDates.formatNumber(it.toLong())}" }, w.quran?.let(TodayWorship::leftToRead)).joinToString(" · ")
                else -> section?.let { WaDates.progress(it.done, it.total) }.orEmpty()
            },
            wirdStarted = if (wird.next == WirdPart.QURAN) (w.quran?.let { it.pagesRead + it.ayahsRead } ?: 0) > 0 else (section?.done ?: 0) > 0,
            quranSurah = s.lastQuranSurah.coerceAtLeast(1),
            quranAyah = s.lastQuranAyah.coerceAtLeast(1),
            ayah = texts.ayah,
            ayahSaved = texts.ayah?.place?.ref in texts.savedAyat,
            hadith = texts.hadith,
            hadithSaved = texts.hadith?.savedKey in texts.saved,
            reliabilityHintDismissed = s.backgroundHintDismissed,
        )
    }

    fun saveAyah() {
        val ayah = state.value.ayah ?: return
        viewModelScope.launch { keepRunning("WaToday", "ayah") { savedAyat.toggleSaved(ayah.place, ayah.text) } }
    }

    fun saveHadith() {
        val key = state.value.hadith?.savedKey ?: return
        viewModelScope.launch { keepRunning("WaToday", "hadith") { content.toggleFavorite(key) } }
    }

    fun dismissReliabilityHint() { viewModelScope.launch { keepRunning("WaToday", "hint") { prefs.setBackgroundHintDismissed(true) } } }
}
