package com.wadhakkir.feature.quran.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.data.prefs.QURAN_TEXT_DEFAULT
import com.wadhakkir.core.data.prefs.QURAN_TEXT_SIZES
import com.wadhakkir.core.designsystem.component.LimitedTextSize
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaSmallTile
import com.wadhakkir.core.designsystem.component.WaTabs
import com.wadhakkir.core.designsystem.component.WaTopAction
import com.wadhakkir.core.designsystem.component.waCardPart
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.text.AyahText
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import com.wadhakkir.feature.quran.data.DailyQuranRepository
import com.wadhakkir.feature.quran.data.MushafPrefs
import com.wadhakkir.feature.quran.data.QuranSurahEntity
import com.wadhakkir.feature.quran.data.QuranTextRepository
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.today.localDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Juz start ayat of the Madinah Mushaf (Hafs). Juz 4 begins at 3:92 («لَن تَنَالُوا الْبِرَّ»), as the
 * official page 62 shows; each entry is cross-checked against the verified juz start pages in tests.
 */
val JUZ_STARTS: List<Pair<Int, Int>> = listOf(
    1 to 1, 2 to 142, 2 to 253, 3 to 92, 4 to 24, 4 to 148, 5 to 82, 6 to 111, 7 to 88, 8 to 41,
    9 to 93, 11 to 6, 12 to 53, 15 to 1, 17 to 1, 18 to 75, 21 to 1, 23 to 1, 25 to 21, 27 to 56,
    29 to 46, 33 to 31, 36 to 28, 39 to 32, 41 to 47, 46 to 1, 51 to 31, 58 to 1, 67 to 1, 78 to 1,
)

private enum class BrowseMode(val labelAr: String) { SURAHS("السور"), JUZ("الأجزاء"), PAGES("الصفحات") }

data class QuranHomeState(
    val surahs: List<QuranSurahEntity> = emptyList(),
    val lastSurah: Int = 0,
    val lastAyah: Int = 0,
    val textReady: Boolean = true,
    val textSize: Int = QURAN_TEXT_DEFAULT,
    /** The first ayah of the Quran, to show the size of the letters with. */
    val sample: String = "",
    val today: DailyQuranEntity? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class QuranHomeViewModel(
    repo: QuranTextRepository,
    daily: DailyQuranRepository,
    private val prefs: AppPrefs,
    private val index: () -> MadinahPageIndex,
    private val mushafPrefs: MushafPrefs? = null,
) : ViewModel() {
    val state: StateFlow<QuranHomeState> = combine(
        repo.surahs(), prefs.settings, repo.isReady(), repo.byRef(listOf("1:1")), localDay().flatMapLatest(daily::observeToday),
    ) { surahs, s, ready, first, today ->
        QuranHomeState(surahs, s.lastQuranSurah, s.lastQuranAyah, ready, s.quranTextSize, first.firstOrNull()?.textAr.orEmpty(), today)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuranHomeState())

    var pageIndex: MadinahPageIndex? by mutableStateOf(null)
        private set

    fun setTextSize(size: Int) { viewModelScope.launch { prefs.setQuranTextSize(size) } }

    init {
        viewModelScope.launch {
            val idx = withContext(Dispatchers.Default) { index() }
            pageIndex = idx
            // One-time: a reading position saved by the retired page reader (a Madinah page) becomes the
            // first ayah of that page, but only if it is newer information than the text position.
            val mp = mushafPrefs ?: return@launch
            if (!mp.textPositionRestored()) {
                val page = mp.lastPageOnce()
                if (page != null) {
                    val (s, a) = idx.firstAyahOf(page)
                    prefs.setLastQuranPosition(s, a)
                }
                mp.markTextPositionRestored()
            }
        }
    }
}

data class QuranHomeActions(
    val onOpenAt: (surah: Int, ayah: Int) -> Unit = { _, _ -> },
    val onPlan: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onBookmarks: () -> Unit = {},
    val onMore: () -> Unit = {},
)

/** «القرآن»: where the reading stopped, the wird, the search, the bookmarks and the letters, then every way into the Quran. */
@Composable
fun QuranHomeScreen(viewModel: QuranHomeViewModel, actions: QuranHomeActions, onBack: (() -> Unit)? = null) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    QuranHomeContent(state, viewModel.pageIndex, actions, viewModel::setTextSize, onBack)
}

@Composable
fun QuranHomeContent(
    state: QuranHomeState,
    index: MadinahPageIndex?,
    actions: QuranHomeActions = QuranHomeActions(),
    onTextSize: (Int) -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    var mode by rememberSaveable { mutableStateOf(BrowseMode.SURAHS) }
    var sizing by rememberSaveable { mutableStateOf(false) }
    if (sizing) QuranTextSizeDialog(state.textSize, state.sample, onTextSize) { sizing = false }
    WaScreen(
        title = "القرآن", onBack = onBack,
        actions = { WaTopAction(WaIcons.Menu, "المزيد والإعدادات", Modifier.testTag("open_more"), onClick = actions.onMore) },
    ) { padding ->
        if (state.surahs.isEmpty() || !state.textReady) {
            WaEmptyState(
                icon = WaIcons.Quran,
                title = "جارٍ تجهيز نص المصحف",
                body = "يُجهَّز النص الكامل من ملفات التطبيق عند أول تشغيل، ثم يعمل دون إنترنت.",
                modifier = Modifier.padding(padding),
            )
            return@WaScreen
        }
        fun name(surah: Int) = state.surahs.firstOrNull { it.number == surah }?.nameAr.orEmpty()
        val gutter = Modifier.padding(horizontal = WaTheme.spacing.screenGutter)
        LazyColumn(Modifier.fillMaxSize().padding(padding).testTag("quran_home"), contentPadding = PaddingValues(top = 2.dp, bottom = WaTheme.spacing.lg)) {
            item(key = "continue") { Continue(state, index, name(state.lastSurah.coerceAtLeast(1)), actions, gutter) }
            item(key = "tiles") {
                Row(gutter.fillMaxWidth().padding(top = WaTheme.spacing.cards).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    val tile = Modifier.weight(1f).fillMaxHeight()
                    LimitedTextSize(1.3f) {
                        WaSmallTile("وردي", WaIcons.Clock, tile.testTag("quran_plan"), actions.onPlan)
                        WaSmallTile("ابحث", WaIcons.Search, tile.testTag("quran_search"), actions.onSearch)
                        WaSmallTile("علاماتي", WaIcons.Bookmark, tile.testTag("quran_bookmarks"), actions.onBookmarks)
                        WaSmallTile("الخط", WaIcons.TextSize, tile.testTag("quran_text_size")) { sizing = true }
                    }
                }
            }
            item(key = "mode") {
                // The pages need the index, which is read from a file a moment after the page opens.
                val modes = BrowseMode.entries.filter { it != BrowseMode.PAGES || index != null }
                WaTabs(modes.map { it.labelAr }, modes.indexOf(mode).coerceAtLeast(0), gutter.padding(top = 10.dp, bottom = 8.dp)) { mode = modes[it] }
            }
            when (mode) {
                BrowseMode.SURAHS -> itemsIndexed(state.surahs, key = { _, s -> "s${s.number}" }) { i, s ->
                    Place(
                        i, state.surahs.size, s.number, s.nameAr,
                        listOfNotNull(s.revelationPlaceAr, ayatCount(s.ayahCount), index?.let { "الصفحة ${WaDates.formatNumber(it.pageForSura(s.number).toLong())}" }).joinToString(" · "),
                        gutter.testTag("surah_${s.number}"),
                    ) { actions.onOpenAt(s.number, 1) }
                }
                BrowseMode.JUZ -> items(JUZ_STARTS.size, key = { "j$it" }) { i ->
                    val (surah, ayah) = JUZ_STARTS[i]
                    Place(
                        i, JUZ_STARTS.size, i + 1, "الجزء ${WaDates.formatNumber(i + 1L)}", "يبدأ من سورة ${name(surah)}، الآية ${WaDates.formatNumber(ayah.toLong())}", gutter,
                    ) { actions.onOpenAt(surah, ayah) }
                }
                BrowseMode.PAGES -> if (index != null) items(index.pageCount, key = { "p$it" }) { i ->
                    val (surah, ayah) = index.firstAyahOf(i + 1)
                    Place(
                        i, index.pageCount, null, "الصفحة ${WaDates.formatNumber(i + 1L)}",
                        "سورة ${name(surah)}، من الآية ${WaDates.formatNumber(ayah.toLong())} · الجزء ${WaDates.formatNumber(index.juzForPage(i + 1).toLong())}", gutter,
                    ) { actions.onOpenAt(surah, ayah) }
                }
            }
        }
    }
}

/** «٧ آيات», «٢٨٦ آية». */
internal fun ayatCount(n: Int): String = WaDates.formatNumber(n.toLong()) + if (n % 100 in 3..10) " آيات" else " آية"

@Composable
private fun Continue(state: QuranHomeState, index: MadinahPageIndex?, name: String, actions: QuranHomeActions, modifier: Modifier) {
    val surah = state.lastSurah.coerceAtLeast(1)
    val ayah = state.lastAyah.coerceAtLeast(1)
    val today = state.today
    val pages = (today?.targetPages ?: 0) > 0
    val target = if (pages) today?.targetPages ?: 0 else today?.targetAyahs ?: 0
    val read = (if (pages) today?.pagesRead else today?.ayahsRead) ?: 0
    WaCard(
        modifier.testTag("quran_continue"), label = if (state.lastSurah in 1..114) "تابع القراءة" else "ابدأ القراءة",
        aside = if (target == 0) null else "${WaDates.formatNumber(read.toLong())} من ${WaDates.formatNumber(target.toLong())} ${if (pages) (if (target in 3..10) "صفحات" else "صفحة") else (if (target in 3..10) "آيات" else "آية")}",
    ) {
        if (target > 0) WaProgressLine(read.toFloat() / target, Modifier.fillMaxWidth().padding(top = 10.dp))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("سورة $name", style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
                Text(
                    listOfNotNull("الآية ${WaDates.formatNumber(ayah.toLong())}", index?.pageForAyah(surah, ayah)?.let { "الصفحة ${WaDates.formatNumber(it.toLong())}" }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                )
            }
            WaPrimaryButton("اقرأ", onClick = { actions.onOpenAt(surah, ayah) }, modifier = Modifier.testTag("quran_read"))
        }
    }
}

/** A row of the long list. [number] stands in the ring of the Hafs font. */
@Composable
private fun Place(at: Int, count: Int, number: Int?, title: String, about: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).waCardPart(at == 0, at == count - 1).heightIn(min = 58.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        if (number != null) {
            Text(
                remember(number) { AyahText.ring(number) }, style = WaQuranReadingStyle.copy(fontSize = 25.sp, lineHeight = 1.3.em), color = WaTheme.colors.ring,
                textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 34.dp).clearAndSetSemantics {},
            )
        }
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
            Text(about, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        }
    }
}

/** «الخط»: the size of the letters in the reader, with an ayah that shows it. */
@Composable
fun QuranTextSizeDialog(size: Int, sample: String, onSize: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WaTheme.colors.card,
        title = { Text("حجم خط المصحف", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) {
                Text(
                    sample, style = WaQuranReadingStyle.copy(fontSize = size.sp), color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WaSecondaryButton("أصغر", onClick = { onSize(size - STEP) }, modifier = Modifier.weight(1f).testTag("text_smaller"), enabled = size > QURAN_TEXT_SIZES.first)
                    WaSecondaryButton("أكبر", onClick = { onSize(size + STEP) }, modifier = Modifier.weight(1f).testTag("text_larger"), enabled = size < QURAN_TEXT_SIZES.last)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تم") } },
    )
}

private const val STEP = 2
