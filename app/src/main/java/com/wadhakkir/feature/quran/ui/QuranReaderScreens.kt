@file:OptIn(ExperimentalMaterial3Api::class)

package com.wadhakkir.feature.quran.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.data.prefs.QURAN_TEXT_DEFAULT
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.WaAyah
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaTopAction
import com.wadhakkir.core.designsystem.component.ayah
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.Ayah
import com.wadhakkir.feature.content.data.ContentRepository
import com.wadhakkir.feature.content.data.DayAyah
import com.wadhakkir.feature.quran.data.MushafPrefs
import com.wadhakkir.feature.quran.data.QuranBookmarkEntity
import com.wadhakkir.feature.quran.data.QuranBookmarkRepository
import com.wadhakkir.feature.quran.data.QuranSurahEntity
import com.wadhakkir.feature.quran.data.QuranTextRepository
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.quran.domain.QuranReading
import com.wadhakkir.feature.quran.domain.ReadingAyah
import com.wadhakkir.feature.quran.domain.ReadingPage
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---- reader ------------------------------------------------------------------------------------

data class QuranReaderState(
    val loaded: Boolean = false,
    val surah: QuranSurahEntity? = null,
    /** The sura's basmala heading (dataset text), or null for al-Fatiha and at-Tawbah. */
    val basmala: String? = null,
    /** The sura's ayat grouped by Madinah page; every ayah exactly once. */
    val pages: List<ReadingPage> = emptyList(),
    val bookmarkedRefs: Set<String> = emptySet(),
    /** In sp; chosen by «الخط». */
    val textSize: Int = QURAN_TEXT_DEFAULT,
)

class QuranReaderViewModel(
    repo: QuranTextRepository,
    private val bookmarks: QuranBookmarkRepository,
    private val prefs: AppPrefs,
    index: () -> MadinahPageIndex,
    private val surahNumber: Int,
    val focusAyah: Int?,
) : ViewModel() {

    // Only this sura is loaded; grouping happens off the main thread.
    val state: StateFlow<QuranReaderState> = combine(
        repo.surah(surahNumber), repo.ayat(surahNumber), bookmarks.observeRefs(), repo.ayat(1), prefs.settings.map { it.quranTextSize }.distinctUntilChanged(),
    ) { s, ayat, refs, fatiha, size ->
        val pages = QuranReading.pages(surahNumber, ayat.map { ReadingAyah(it.surah, it.ayah, it.textAr) }, index())
        QuranReaderState(true, s, fatiha.firstOrNull()?.textAr?.takeIf { QuranReading.hasBasmalaLine(surahNumber) }, pages, refs.toSet(), size)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuranReaderState())

    init {
        viewModelScope.launch { prefs.setLastQuranPosition(surahNumber, focusAyah ?: 1) }
    }

    fun setTextSize(size: Int) { viewModelScope.launch { prefs.setQuranTextSize(size) } }

    fun savePosition(ayah: Int) { viewModelScope.launch { prefs.setLastQuranPosition(surahNumber, ayah) } }

    fun toggleBookmark(ayah: ReadingAyah, storedText: String) {
        val name = state.value.surah?.nameAr ?: ""
        viewModelScope.launch { bookmarks.toggle(ayah.sura, ayah.ayah, name, storedText) }
    }
}

@Composable
fun QuranReaderScreen(viewModel: QuranReaderViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var sizing by rememberSaveable { mutableStateOf(false) }
    if (sizing) QuranTextSizeDialog(state.textSize, state.basmala ?: state.pages.firstOrNull()?.ayat?.firstOrNull()?.text.orEmpty(), viewModel::setTextSize) { sizing = false }
    WaScreen(
        title = state.surah?.nameAr?.let { "سورة $it" } ?: "القرآن", onBack = onBack,
        actions = { WaTopAction(WaIcons.TextSize, "حجم الخط") { sizing = true } },
    ) { padding ->
        if (!state.loaded) return@WaScreen
        if (state.pages.isEmpty()) {
            WaEmptyState(
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                title = "جارٍ تجهيز نص المصحف",
                body = "يُجهَّز النص الكامل من ملفات التطبيق عند أول تشغيل، ثم يعمل دون إنترنت.",
                modifier = Modifier.padding(padding),
            )
            return@WaScreen
        }
        val focus = viewModel.focusAyah
        // Items: 0 = heading, 1 = basmala (when present), then one item per Madinah page.
        val firstPageItem = if (state.basmala != null) 2 else 1
        val focusItem = focus?.let { f -> state.pages.indexOfFirst { p -> p.ayat.any { it.ayah == f } }.takeIf { it >= 0 } }
            ?.let { it + firstPageItem } ?: 0
        val list = rememberLazyListState(initialFirstVisibleItemIndex = focusItem)
        var selected by remember(state.surah?.number) { mutableStateOf<ReadingAyah?>(null) }

        // Remember where the reader is: the first ayah of the topmost visible page.
        LaunchedEffect(list, state.pages) {
            snapshotFlow { list.firstVisibleItemIndex }.distinctUntilChanged().collect { i ->
                state.pages.getOrNull(i - firstPageItem)?.ayat?.firstOrNull()?.let { viewModel.savePosition(it.ayah) }
            }
        }

        Column(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(horizontal = WaTheme.spacing.screenGutter, vertical = WaTheme.spacing.sm),
            ) {
                item(key = "heading", contentType = "heading") {
                    val s = state.surah
                    if (s != null) {
                        Column(Modifier.fillMaxWidth().padding(bottom = WaTheme.spacing.sm)) {
                            Text(
                                "سورة ${s.nameAr}", style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary,
                                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                "${s.revelationPlaceAr ?: ""} · ${ayatCount(s.ayahCount)}",
                                style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                state.basmala?.let { b ->
                    // Shown once, above ayah 1 (see QuranReading).
                    item(key = "basmala", contentType = "basmala") {
                        Text(
                            b, style = WaQuranReadingStyle.copy(color = WaTheme.colors.textPrimary, fontSize = state.textSize.sp),
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = WaTheme.spacing.sm),
                        )
                    }
                }
                items(state.pages, key = { "page${it.page}" }, contentType = { "page" }) { page ->
                    PageBlock(
                        page = page,
                        focusAyah = focus,
                        selectedAyah = selected?.ayah,
                        textSize = state.textSize,
                        onSelect = { a -> selected = if (selected?.ayah == a.ayah) null else a },
                    )
                }
                item(key = "source", contentType = "source") {
                    Text(
                        "النص والخط: مجمع الملك فهد لطباعة المصحف الشريف، رواية حفص عن عاصم، دون تغيير. " +
                            "أرقام الصفحات وفق مصحف المدينة النبوية (٦٠٤ صفحات).",
                        style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                        modifier = Modifier.fillMaxWidth().padding(vertical = WaTheme.spacing.md), textAlign = TextAlign.Center,
                    )
                }
            }

            val sel = selected
            if (sel != null) {
                val ref = "${sel.sura}:${sel.ayah}"
                val bookmarked = ref in state.bookmarkedRefs
                val about = "الآية ${WaDates.formatNumber(sel.ayah.toLong())}"
                WaCard(Modifier.padding(horizontal = WaTheme.spacing.screenGutter, vertical = WaTheme.spacing.sm), label = about, padding = CardPaddingWithActions) {
                    CopyShareRow(about, saved = bookmarked, onSave = { viewModel.toggleBookmark(sel, sel.text) }) {
                        ShareText.ayah(sel.text, state.surah?.nameAr.orEmpty(), sel.ayah)
                    }
                }
            }
        }
    }
}

/** One Madinah page of the sura: flowing text, each ayah with its number in the ring; a tap on an ayah selects it. */
@Composable
private fun PageBlock(page: ReadingPage, focusAyah: Int?, selectedAyah: Int?, textSize: Int, onSelect: (ReadingAyah) -> Unit) {
    val textColor = WaTheme.colors.textPrimary
    val focusColor = MaterialTheme.colorScheme.primary
    val ring = WaTheme.colors.ring
    val built: Pair<AnnotatedString, List<IntArray>> = remember(page, focusAyah, selectedAyah, textColor, focusColor, ring) {
        val ranges = ArrayList<IntArray>(page.ayat.size) // [ayah, start, end]
        val text = buildAnnotatedString {
            page.ayat.forEach { a ->
                val start = length
                val color = if (a.ayah == focusAyah || a.ayah == selectedAyah) focusColor else textColor
                withStyle(SpanStyle(color = color)) {
                    ayah(a.text, a.ayah, ring)
                    append(" ")
                }
                ranges.add(intArrayOf(a.ayah, start, length))
            }
        }
        text to ranges
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = built.first,
            style = WaQuranReadingStyle.copy(color = textColor, fontSize = textSize.sp),
            textAlign = TextAlign.Justify,
            onTextLayout = { layout = it },
            modifier = Modifier.fillMaxWidth().pointerInput(built.second) {
                detectTapGestures { pos ->
                    val lay = layout ?: return@detectTapGestures
                    val off = lay.getOffsetForPosition(pos)
                    val hit = built.second.firstOrNull { off >= it[1] && off < it[2] } ?: return@detectTapGestures
                    page.ayat.firstOrNull { it.ayah == hit[0] }?.let(onSelect)
                }
            },
        )
        Text(
            "— الصفحة ${WaDates.formatNumber(page.page.toLong())} —",
            style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = WaTheme.spacing.sm),
        )
    }
}

// ---- bookmarks ---------------------------------------------------------------------------------

@OptIn(ExperimentalCoroutinesApi::class)
class QuranBookmarksViewModel(
    private val bookmarks: QuranBookmarkRepository,
    quran: QuranTextRepository,
    private val saved: ContentRepository,
    mushafPrefs: MushafPrefs? = null,
) : ViewModel() {
    /** Each with its words from the Quran file: a bookmark of an older version still holds the letters of another font. */
    val items: StateFlow<List<QuranBookmarkEntity>> =
        bookmarks.observeAll().flatMapLatest { list ->
            quran.byRef(list.map { it.ref }).map { rows ->
                val words = rows.associate { it.ref to it.textAr }
                list.mapNotNull { b -> words[b.ref]?.let { b.copy(textAr = it) } }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Page bookmarks saved in the retired page reader; kept and opened at the page's first ayah. */
    val pageBookmarks: StateFlow<List<Int>> = (mushafPrefs?.bookmarks ?: flowOf(emptySet()))
        .map { it.sorted() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** «آية اليوم» that were kept from the first page. */
    val ofTheDay: StateFlow<List<DayAyah>> = saved.observeSaved().flatMapLatest { list ->
        quran.byRef(list.flatMap { d -> (d.ayahStart..d.ayahEnd).map { "${d.surahNumber}:$it" } }).map { rows ->
            list.mapNotNull { d ->
                DayAyah.of(Ayah(d.surahNumber, d.surahNameAr, d.ayahStart, d.ayahEnd), rows.filter { it.surah == d.surahNumber }.associate { it.ayah to it.textAr })
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun remove(ref: String) { viewModelScope.launch { bookmarks.remove(ref) } }
    fun removeOfTheDay(ref: String) { viewModelScope.launch { saved.remove(ref) } }
}

@Composable
fun QuranBookmarksScreen(
    viewModel: QuranBookmarksViewModel,
    onBack: () -> Unit,
    onOpenAt: (Int, Int) -> Unit,
    index: MadinahPageIndex? = null,
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val pages by viewModel.pageBookmarks.collectAsStateWithLifecycle()
    val ofTheDay by viewModel.ofTheDay.collectAsStateWithLifecycle()
    WaScreen(title = "علاماتي", onBack = onBack) { padding ->
        if (items.isEmpty() && pages.isEmpty() && ofTheDay.isEmpty()) {
            WaEmptyState(
                icon = WaIcons.Bookmark,
                title = "لا توجد آيات محفوظة",
                body = "احفظ الآيات أثناء القراءة لتعود إليها بسهولة.",
                modifier = Modifier.padding(padding),
            )
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = WaTheme.spacing.lg, top = WaTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            items(items, key = { "a${it.ref}" }) { b ->
                val page = index?.pageForAyah(b.surah, b.ayah)?.let { "الصفحة ${WaDates.formatNumber(it.toLong())}" }
                Marked("سورة ${b.surahNameAr}، الآية ${WaDates.formatNumber(b.ayah.toLong())}", page, listOf(b.ayah to b.textAr), { onOpenAt(b.surah, b.ayah) }, { viewModel.remove(b.ref) }) {
                    ShareText.ayah(b.textAr, b.surahNameAr, b.ayah)
                }
            }
            items(ofTheDay, key = { "d${it.place.ref}" }) { d ->
                Marked("سورة ${d.place.referenceAr}", "آية اليوم", d.parts, { onOpenAt(d.place.surahNumber, d.place.ayahStart) }, { viewModel.removeOfTheDay(d.place.ref) }) {
                    ShareText.ayah(d)
                }
            }
            if (index != null) {
                items(pages, key = { "p$it" }) { p ->
                    val (s, a) = index.firstAyahOf(p)
                    WaRows { WaLinkRow("الصفحة ${WaDates.formatNumber(p.toLong())}", value = "الجزء ${WaDates.formatNumber(index.juzForPage(p).toLong())}") { onOpenAt(s, a) } }
                }
            }
        }
    }
}

/** What was kept: ayat with their numbers, from the Quran file. */
@Composable
private fun Marked(reference: String, aside: String?, ayat: List<Pair<Int, String>>, onOpen: () -> Unit, onRemove: () -> Unit, share: () -> String) {
    WaCard(label = reference, aside = aside, padding = CardPaddingWithActions) {
        Column(Modifier.fillMaxWidth().padding(top = 4.dp).clickable(onClickLabel = "فتح في المصحف", onClick = onOpen)) {
            ayat.forEach { (number, text) -> WaAyah(text, number) }
        }
        CopyShareRow(reference, saved = true, onSave = onRemove, text = share)
    }
}
