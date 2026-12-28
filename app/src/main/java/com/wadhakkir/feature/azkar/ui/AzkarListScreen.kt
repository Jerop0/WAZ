package com.wadhakkir.feature.azkar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSearchField
import com.wadhakkir.core.designsystem.component.WaTile
import com.wadhakkir.core.designsystem.component.WaTopAction
import com.wadhakkir.core.designsystem.component.waCardPart
import com.wadhakkir.core.designsystem.theme.CardShape
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.azkar.data.AdhkarFavorites
import com.wadhakkir.feature.azkar.data.AdhkarProgressPrefs
import com.wadhakkir.feature.azkar.data.AzkarProvenance
import com.wadhakkir.feature.azkar.data.AzkarRepository
import com.wadhakkir.feature.azkar.data.AzkarSection
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.today.domain.SectionProgress
import com.wadhakkir.feature.today.domain.TodayWorship
import com.wadhakkir.feature.today.minuteClock
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class AzkarHomeState(
    /** The section whose time it is, with how far the user came today. */
    val now: SectionProgress? = null,
    val daily: List<AzkarSection> = emptyList(),
    val chapters: List<AzkarSection> = emptyList(),
    val favorites: Int = 0,
)

/** Which adhkar fit the hour, by the user's own prayer times when they are known. */
@OptIn(ExperimentalCoroutinesApi::class)
class AzkarHomeViewModel(repository: AzkarRepository, progress: AdhkarProgressPrefs, prayers: PrayerRepository, favorites: AdhkarFavorites) : ViewModel() {
    private val section = minuteClock().flatMapLatest { now ->
        val local = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        prayers.observeToday(local.toLocalDate().toEpochDay()).map { row ->
            TodayWorship.sectionFor(local.hour * 60 + local.minute, row?.minuteOf(PrayerName.FAJR), row?.minuteOf(PrayerName.ASR))
        }
    }

    val state: StateFlow<AzkarHomeState?> = section.flatMapLatest { id ->
        val daily = repository.sections()
        val now = daily.firstOrNull { it.id == id }
        val counts = if (now == null) flowOf(emptyMap<Int, Int>()) else progress.sectionProgress(id)
        combine(counts, favorites.refs) { c, stars ->
            AzkarHomeState(
                now = now?.let { TodayWorship.progress(it.id, it.title, it.items.map { i -> i.count }, c) },
                daily = daily, chapters = repository.fullChapters(), favorites = stars.size,
            )
        }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Lists of chapters that open from the first page of the adhkar. */
private enum class ChapterList(val titleAr: String, val chapters: Set<Int>?) {
    MOSQUE("دخول المسجد والخروج منه", setOf(12, 13, 14)),
    HOME("الوضوء والمنزل", setOf(8, 9, 10, 11)),
    ALL("كل الأبواب", null),
}

/** After the obligatory prayer: chapter 25 of the book. */
private const val AFTER_PRAYER = "hisn_25"

@Composable
fun AzkarListScreen(viewModel: AzkarHomeViewModel, onBack: () -> Unit, onOpenSection: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AzkarHomeContent(state, onBack, onOpenSection)
}

@Composable
fun AzkarHomeContent(state: AzkarHomeState?, onBack: () -> Unit = {}, onOpenSection: (String) -> Unit = {}) {
    var list by rememberSaveable { mutableStateOf<ChapterList?>(null) }
    BackHandler(enabled = list != null) { list = null }
    val open = list
    if (open != null) {
        Chapters(open, state?.chapters.orEmpty(), onBack = { list = null }, onOpenSection)
        return
    }
    WaScreen(
        title = "الأذكار", onBack = onBack,
        actions = { WaTopAction(WaIcons.Search, "بحث في الأذكار", Modifier.testTag("search_adhkar")) { list = ChapterList.ALL } },
    ) { padding ->
        val s = state ?: return@WaScreen
        if (s.daily.isEmpty()) {
            WaEmptyState(title = "تعذّر تحميل الأذكار", body = "لم يُعثر على ملف الأذكار المرفق.", modifier = Modifier.padding(padding))
            return@WaScreen
        }
        WaCards(padding, Modifier.testTag("adhkar_home")) {
            s.now?.let { Now(it) { onOpenSection(it.sectionId) } }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tiles(s).chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { tile -> WaTile(tile.title, tile.about, tile.icon, Modifier.weight(1f).fillMaxHeight().testTag("tile_${tile.id}")) { onOpenSection(tile.id) } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            SectionHeader("أبواب أخرى")
            WaRows {
                ChapterList.entries.forEach { l ->
                    val count = if (l == ChapterList.ALL) WaDates.formatNumber(s.chapters.size.toLong()) + " بابًا" else null
                    WaLinkRow(l.titleAr, Modifier.testTag("chapters_${l.name}"), value = count) { list = l }
                }
            }
            WaCard(label = "متى تقرؤها؟") {
                Text(
                    "أذكار الصباح بعد الفجر، وأذكار المساء بعد العصر، وأذكار النوم قبل أن تنام. تجد زرها في إشعارات الصلاة ومنشوري الصباح والمساء.",
                    style = WaReadingStyle, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 3.dp),
                )
                WaHint("ومن فاته شيء قرأه لاحقًا. (قد تختلف أقوال العلماء في حدود الوقت.)", Modifier.padding(top = 4.dp))
            }
            WaHint(
                "المصدر: حصن المسلم، سعيد بن علي بن وهف القحطاني. " +
                    "${WaDates.formatNumber(s.chapters.size.toLong())} بابًا و${WaDates.formatNumber(s.chapters.sumOf { it.items.size }.toLong())} ذكرًا. ${AzkarProvenance.EDITION_NOTE}",
            )
        }
    }
}

@Composable
private fun Now(now: SectionProgress, onOpen: () -> Unit) {
    val of = WaDates.formatNumber(now.done.toLong()) + " من " + WaDates.formatNumber(now.total.toLong())
    WaCard(Modifier.clip(CardShape).clickable(role = Role.Button, onClick = onOpen).testTag("adhkar_now"), label = "وقتها الآن", aside = of) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(now.titleAr, style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            WaPrimaryButton(when (now.done) { 0 -> "ابدأ"; now.total -> "اكتملت"; else -> "أكمل" }, onClick = onOpen)
        }
        WaProgressLine(now.done.toFloat() / now.total.coerceAtLeast(1), Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp))
    }
}

private data class Tile(val id: String, val title: String, val about: String, val icon: ImageVector)

/** Morning, evening, sleep, after the prayer and the favourites; the one whose time it is stands above them already. */
private fun tiles(s: AzkarHomeState): List<Tile> {
    fun daily(id: String, icon: ImageVector) = s.daily.firstOrNull { it.id == id && it.id != s.now?.sectionId }
        ?.let { Tile(id, it.title, WaDates.formatNumber(it.items.size.toLong()) + " ذكرًا", icon) }
    return listOfNotNull(
        daily("morning", WaIcons.Sunrise), daily("evening", WaIcons.Moon), daily("sleep", WaIcons.Bed),
        Tile(AFTER_PRAYER, "بعد الصلاة", "أذكار الصلاة", WaIcons.Mosque),
        Tile(AzkarProvenance.FAVORITES_ID, "المفضلة", if (s.favorites == 0) "ما اخترته أنت" else WaDates.formatNumber(s.favorites.toLong()) + " ذكر", WaIcons.Star),
    )
}

@Composable
private fun Chapters(list: ChapterList, chapters: List<AzkarSection>, onBack: () -> Unit, onOpenSection: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(list, chapters, query) {
        AzkarSearch.filter(chapters.filter { list.chapters == null || it.hisnId?.let { n -> n in list.chapters } == true }, query)
    }
    WaScreen(title = list.titleAr, onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding().testTag("chapters"),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = 4.dp, bottom = 24.dp),
        ) {
            if (list == ChapterList.ALL) {
                item(key = "search") { WaSearchField(query, "ابحث في الأبواب والأذكار", { query = it }, Modifier.padding(bottom = WaTheme.spacing.cards)) }
            }
            itemsIndexed(shown, key = { _, c -> c.id }, contentType = { _, _ -> "chapter" }) { i, c ->
                WaLinkRow(c.title, Modifier.waCardPart(i == 0, i == shown.lastIndex), value = WaDates.formatNumber(c.items.size.toLong())) { onOpenSection(c.id) }
            }
            if (shown.isEmpty()) item(key = "none") { WaHint("لا نتائج لهذه الكلمات.", Modifier.padding(vertical = 16.dp)) }
        }
    }
}

/** Diacritic-insensitive search over chapter titles and adhkar text. Pure, JVM-tested. */
object AzkarSearch {
    private val DIACRITICS = Regex("[\\u064B-\\u0652\\u0670\\u0640]")

    // NFKC first: some chapter titles and texts carry Arabic presentation forms.
    fun normalize(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC).replace(DIACRITICS, "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي').trim()

    fun filter(chapters: List<AzkarSection>, query: String): List<AzkarSection> {
        val q = normalize(query)
        if (q.isEmpty()) return chapters
        return chapters.filter { c -> normalize(c.title).contains(q) || c.items.any { normalize(it.text).contains(q) } }
    }
}
