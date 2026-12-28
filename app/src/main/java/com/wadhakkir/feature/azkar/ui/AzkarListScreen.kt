package com.wadhakkir.feature.azkar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSearchField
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
        actions = {
            IconButton(onClick = { list = ChapterList.ALL }, modifier = Modifier.testTag("search_adhkar")) {
                Icon(WaIcons.Search, contentDescription = "بحث في الأذكار", tint = WaTheme.colors.textSecondary)
            }
        },
    ) { padding ->
        val s = state ?: return@WaScreen
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter)) {
            s.now?.let { Now(it) { onOpenSection(it.sectionId) } }
            Spacer(Modifier.height(16.dp))
            val tiles = tiles(s)
            tiles.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { tile -> TileBox(tile, Modifier.weight(1f).fillMaxHeight()) { onOpenSection(tile.id) } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            WaHint("أبواب أخرى", Modifier.padding(top = 6.dp))
            ChapterList.entries.forEach { l ->
                val count = if (l == ChapterList.ALL) WaDates.formatNumber(s.chapters.size.toLong()) + " بابًا" else null
                WaLinkRow(l.titleAr, Modifier.testTag("chapters_${l.name}"), value = count) { list = l }
            }
            Text("المصدر: حصن المسلم، سعيد بن علي بن وهف القحطاني.", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(vertical = 20.dp))
        }
    }
}

@Composable
private fun Now(now: SectionProgress, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).testTag("adhkar_now")) {
        Text("وقتها الآن", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 12.dp))
        Text(now.titleAr, style = MaterialTheme.typography.headlineMedium, color = WaTheme.colors.textPrimary)
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WaProgressLine(now.done.toFloat() / now.total.coerceAtLeast(1), Modifier.weight(1f))
            val of = WaDates.formatNumber(now.done.toLong()) + " من " + WaDates.formatNumber(now.total.toLong())
            Text(
                when (now.done) { 0 -> "ابدأ: $of"; now.total -> "اكتملت"; else -> "أكمل: $of" },
                style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.accent,
            )
        }
        HorizontalDivider(color = WaTheme.colors.border)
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
private fun TileBox(tile: Tile, modifier: Modifier, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.large
    Column(
        modifier.clip(shape).border(1.dp, WaTheme.colors.border, shape).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 112.dp).padding(horizontal = 16.dp, vertical = 12.dp).testTag("tile_${tile.id}"),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(tile.icon, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(26.dp))
        Column {
            Text(tile.title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
            Text(tile.about, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        }
    }
}

@Composable
private fun Chapters(list: ChapterList, chapters: List<AzkarSection>, onBack: () -> Unit, onOpenSection: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(list, chapters, query) {
        AzkarSearch.filter(chapters.filter { list.chapters == null || it.hisnId?.let { n -> n in list.chapters } == true }, query)
    }
    WaScreen(title = list.titleAr, onBack = onBack) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = WaTheme.spacing.screenGutter).testTag("chapters")) {
            if (list == ChapterList.ALL) {
                item(key = "search") { WaSearchField(query, "ابحث في الأبواب والأذكار", { query = it }, Modifier.padding(vertical = 10.dp)) }
            }
            items(shown, key = { it.id }, contentType = { "chapter" }) { c ->
                WaLinkRow(c.title, value = WaDates.formatNumber(c.items.size.toLong())) { onOpenSection(c.id) }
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
