@file:OptIn(ExperimentalMaterial3Api::class)

package com.wadhakkir.feature.quran.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.ayah
import com.wadhakkir.core.designsystem.component.WaChip
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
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

private enum class BrowseMode { SURAHS, JUZ, PAGES }

data class SurahListState(
    val surahs: List<QuranSurahEntity> = emptyList(),
    val lastSurah: Int = 0,
    val lastAyah: Int = 0,
    val textReady: Boolean = true,
)

class QuranSurahListViewModel(
    repo: QuranTextRepository,
    private val prefs: AppPrefs,
    private val index: () -> MadinahPageIndex,
    private val mushafPrefs: MushafPrefs? = null,
) : ViewModel() {
    val state: StateFlow<SurahListState> = combine(repo.surahs(), prefs.settings, repo.isReady()) { surahs, s, ready ->
        SurahListState(surahs, s.lastQuranSurah, s.lastQuranAyah, textReady = ready)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SurahListState())

    var pageIndex: MadinahPageIndex? by mutableStateOf(null)
        private set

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

@Composable
fun QuranSurahListScreen(
    viewModel: QuranSurahListViewModel,
    onBack: () -> Unit,
    onOpenSurah: (Int) -> Unit,
    onOpenAt: (surah: Int, ayah: Int) -> Unit,
    onOpenBookmarks: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf(BrowseMode.SURAHS) }
    val index = viewModel.pageIndex

    WaScreen(
        title = "القرآن الكريم",
        onBack = onBack,
        actions = { IconButton(onClick = onOpenBookmarks) { Icon(Icons.Outlined.Bookmarks, contentDescription = "المحفوظات", tint = WaTheme.colors.textSecondary) } },
    ) { padding ->
        if (state.surahs.isEmpty() || !state.textReady) {
            WaEmptyState(
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                title = "جارٍ تجهيز نص المصحف",
                body = "يُجهَّز النص الكامل من ملفات التطبيق عند أول تشغيل، ثم يعمل دون إنترنت.",
                modifier = Modifier.padding(padding),
            )
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
        ) {
            if (state.lastSurah in 1..114) {
                item(key = "continue") {
                    val name = state.surahs.firstOrNull { it.number == state.lastSurah }?.nameAr ?: ""
                    val ayah = state.lastAyah.coerceAtLeast(1)
                    val page = index?.pageForAyah(state.lastSurah, ayah)
                    WaCard(modifier = Modifier.clickable { onOpenAt(state.lastSurah, ayah) }) {
                        Text("تابع القراءة", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
                        Spacer(Modifier.height(WaTheme.spacing.xs))
                        Text(
                            "سورة $name · الآية ${WaDates.formatNumber(ayah.toLong())}" +
                                (page?.let { " · الصفحة ${WaDates.formatNumber(it.toLong())}" } ?: ""),
                            style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary,
                        )
                    }
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                }
            }
            item(key = "mode") {
                Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm), modifier = Modifier.padding(bottom = WaTheme.spacing.sm)) {
                    WaChip("السور", mode == BrowseMode.SURAHS) { mode = BrowseMode.SURAHS }
                    WaChip("الأجزاء", mode == BrowseMode.JUZ) { mode = BrowseMode.JUZ }
                    if (index != null) {
                        WaChip("الصفحات", mode == BrowseMode.PAGES) { mode = BrowseMode.PAGES }
                    }
                }
            }
            when (mode) {
                BrowseMode.SURAHS -> items(state.surahs, key = { "s${it.number}" }) { s ->
                    ListRow(
                        number = s.number,
                        title = s.nameAr,
                        subtitle = "${s.revelationPlaceAr ?: ""} · ${WaDates.formatNumber(s.ayahCount.toLong())} آية" +
                            (index?.let { " · الصفحة ${WaDates.formatNumber(it.pageForSura(s.number).toLong())}" } ?: ""),
                        onClick = { onOpenSurah(s.number) },
                    )
                }
                BrowseMode.JUZ -> items(JUZ_STARTS.size, key = { "j$it" }) { i ->
                    val (surah, ayah) = JUZ_STARTS[i]
                    val name = state.surahs.firstOrNull { it.number == surah }?.nameAr ?: ""
                    ListRow(
                        number = i + 1,
                        title = "الجزء ${WaDates.formatNumber((i + 1).toLong())}",
                        subtitle = "يبدأ من سورة $name، الآية ${WaDates.formatNumber(ayah.toLong())}",
                        onClick = { onOpenAt(surah, ayah) },
                    )
                }
                BrowseMode.PAGES -> if (index != null) {
                    items(index.pageCount, key = { "p$it" }) { i ->
                        val (surah, ayah) = index.firstAyahOf(i + 1)
                        val name = state.surahs.firstOrNull { it.number == surah }?.nameAr ?: ""
                        ListRow(
                            number = i + 1,
                            title = "الصفحة ${WaDates.formatNumber((i + 1).toLong())}",
                            subtitle = "سورة $name، من الآية ${WaDates.formatNumber(ayah.toLong())} · الجزء ${WaDates.formatNumber(index.juzForPage(i + 1).toLong())}",
                            onClick = { onOpenAt(surah, ayah) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ListRow(number: Int, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = WaTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(WaDates.formatNumber(number.toLong()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(start = WaTheme.spacing.md)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        }
    }
    HorizontalDivider(color = WaTheme.colors.border)
}

// ---- reader ------------------------------------------------------------------------------------

data class QuranReaderState(
    val loaded: Boolean = false,
    val surah: QuranSurahEntity? = null,
    /** The sura's basmala heading (dataset text), or null for al-Fatiha and at-Tawbah. */
    val basmala: String? = null,
    /** The sura's ayat grouped by Madinah page; every ayah exactly once. */
    val pages: List<ReadingPage> = emptyList(),
    val bookmarkedRefs: Set<String> = emptySet(),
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
    val state: StateFlow<QuranReaderState> = combine(repo.surah(surahNumber), repo.ayat(surahNumber), bookmarks.observeRefs(), repo.ayat(1)) { s, ayat, refs, fatiha ->
        val pages = QuranReading.pages(surahNumber, ayat.map { ReadingAyah(it.surah, it.ayah, it.textAr) }, index())
        QuranReaderState(true, s, fatiha.firstOrNull()?.textAr?.takeIf { QuranReading.hasBasmalaLine(surahNumber) }, pages, refs.toSet())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuranReaderState())

    init {
        viewModelScope.launch { prefs.setLastQuranPosition(surahNumber, focusAyah ?: 1) }
    }

    fun savePosition(ayah: Int) { viewModelScope.launch { prefs.setLastQuranPosition(surahNumber, ayah) } }

    fun toggleBookmark(ayah: ReadingAyah, storedText: String) {
        val name = state.value.surah?.nameAr ?: ""
        viewModelScope.launch { bookmarks.toggle(ayah.sura, ayah.ayah, name, storedText) }
    }
}

@Composable
fun QuranReaderScreen(viewModel: QuranReaderViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    WaScreen(title = state.surah?.nameAr ?: "القرآن", onBack = onBack) { padding ->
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
                                "سورة ${s.nameAr}", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                "${s.revelationPlaceAr ?: ""} · ${WaDates.formatNumber(s.ayahCount.toLong())} آية",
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
                            b, style = WaQuranReadingStyle.copy(color = WaTheme.colors.textPrimary),
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = WaTheme.spacing.sm),
                        )
                    }
                }
                items(state.pages, key = { "page${it.page}" }, contentType = { "page" }) { page ->
                    PageBlock(
                        page = page,
                        focusAyah = focus,
                        selectedAyah = selected?.ayah,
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
                HorizontalDivider(color = WaTheme.colors.border)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = WaTheme.spacing.screenGutter, vertical = WaTheme.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "الآية ${WaDates.formatNumber(sel.ayah.toLong())}",
                        style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.toggleBookmark(sel, sel.text) }) {
                        Icon(
                            if (bookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (bookmarked) "محفوظة" else "حفظ الآية",
                            tint = if (bookmarked) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                        )
                    }
                }
                CopyShareRow("الآية ${WaDates.formatNumber(sel.ayah.toLong())}", Modifier.padding(horizontal = WaTheme.spacing.sm)) {
                    ShareText.ayah(sel.text, state.surah?.nameAr.orEmpty(), sel.ayah)
                }
            }
        }
    }
}

/** One Madinah page of the sura: flowing text, each ayah with its number in the ring; a tap on an ayah selects it. */
@Composable
private fun PageBlock(page: ReadingPage, focusAyah: Int?, selectedAyah: Int?, onSelect: (ReadingAyah) -> Unit) {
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
            style = WaQuranReadingStyle.copy(color = textColor),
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

    fun remove(ref: String) { viewModelScope.launch { bookmarks.remove(ref) } }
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
    WaScreen(title = "المحفوظات", onBack = onBack) { padding ->
        if (items.isEmpty() && pages.isEmpty()) {
            WaEmptyState(
                icon = Icons.Outlined.Bookmarks,
                title = "لا توجد آيات محفوظة",
                body = "احفظ الآيات أثناء القراءة لتعود إليها بسهولة.",
                modifier = Modifier.padding(padding),
            )
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            items(items, key = { "a${it.ref}" }) { b ->
                WaCard(modifier = Modifier.clickable { onOpenAt(b.surah, b.ayah) }) {
                    Text(
                        "سورة ${b.surahNameAr} · الآية ${WaDates.formatNumber(b.ayah.toLong())}" +
                            (index?.pageForAyah(b.surah, b.ayah)?.let { " · الصفحة ${WaDates.formatNumber(it.toLong())}" } ?: ""),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(b.textAr, style = WaQuranReadingStyle, color = WaTheme.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth()) {
                        CopyShareRow("سورة ${b.surahNameAr}، الآية ${WaDates.formatNumber(b.ayah.toLong())}") {
                            ShareText.ayah(b.textAr, b.surahNameAr, b.ayah)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { viewModel.remove(b.ref) }) {
                            Icon(Icons.Outlined.Bookmark, contentDescription = "إزالة", tint = WaTheme.colors.accent)
                        }
                    }
                }
            }
            if (index != null) {
                items(pages, key = { "p$it" }) { p ->
                    val (s, a) = index.firstAyahOf(p)
                    WaCard(modifier = Modifier.clickable { onOpenAt(s, a) }) {
                        Text(
                            "علامة صفحة: الصفحة ${WaDates.formatNumber(p.toLong())} · الجزء ${WaDates.formatNumber(index.juzForPage(p).toLong())}",
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}
