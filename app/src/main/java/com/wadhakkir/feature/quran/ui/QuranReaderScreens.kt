@file:OptIn(ExperimentalMaterial3Api::class)

package com.wadhakkir.feature.quran.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.data.QuranAyahEntity
import com.wadhakkir.feature.quran.data.QuranBookmarkEntity
import com.wadhakkir.feature.quran.data.QuranBookmarkRepository
import com.wadhakkir.feature.quran.data.QuranNotifyPrefs
import com.wadhakkir.feature.quran.data.QuranSurahEntity
import com.wadhakkir.feature.quran.data.QuranTextRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Standard 30-juz start positions (surah, firstAyah). */
val JUZ_STARTS: List<Pair<Int, Int>> = listOf(
    1 to 1, 2 to 142, 2 to 253, 3 to 93, 4 to 24, 4 to 148, 5 to 82, 6 to 111, 7 to 88, 8 to 41,
    9 to 93, 11 to 6, 12 to 53, 15 to 1, 17 to 1, 18 to 75, 21 to 1, 23 to 1, 25 to 21, 27 to 56,
    29 to 46, 33 to 31, 36 to 28, 39 to 32, 41 to 47, 46 to 1, 51 to 31, 58 to 1, 67 to 1, 78 to 1,
)

private enum class BrowseMode { SURAHS, JUZ }

data class SurahListState(
    val surahs: List<QuranSurahEntity> = emptyList(),
    val lastSurah: Int = 0,
    val lastAyah: Int = 0,
)

class QuranSurahListViewModel(repo: QuranTextRepository, prefs: AppPrefs) : ViewModel() {
    val state: StateFlow<SurahListState> = combine(repo.surahs(), prefs.settings) { surahs, s ->
        SurahListState(surahs, s.lastQuranSurah, s.lastQuranAyah)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SurahListState())
}

@Composable
fun QuranSurahListScreen(
    viewModel: QuranSurahListViewModel,
    onBack: () -> Unit,
    onOpenSurah: (Int) -> Unit,
    onOpenAt: (surah: Int, ayah: Int) -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenMushaf: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf(BrowseMode.SURAHS) }

    WaScreen(
        title = "القرآن الكريم",
        onBack = onBack,
        actions = { IconButton(onClick = onOpenBookmarks) { Icon(Icons.Outlined.Bookmarks, contentDescription = "المحفوظات") } },
    ) { padding ->
        if (state.surahs.isEmpty()) {
            WaEmptyState(
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                title = "لم يُحمَّل نص المصحف بعد",
                body = "سيُحمَّل المصحف كاملًا عند أول تشغيل، ثم يعمل دون إنترنت.",
                modifier = Modifier.padding(padding),
            )
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
        ) {
            item(key = "mushaf") {
                WaCard(modifier = Modifier.clickable(onClick = onOpenMushaf)) {
                    Text("المصحف بالصفحات", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(
                        "مصحف المدينة النبوية • ٦٠٤ صفحات بالصورة الرسمية",
                        style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary,
                    )
                }
                Spacer(Modifier.height(WaTheme.spacing.sm))
            }
            if (state.lastSurah in 1..114) {
                item(key = "continue") {
                    val name = state.surahs.firstOrNull { it.number == state.lastSurah }?.nameAr ?: ""
                    WaCard(modifier = Modifier.clickable { onOpenAt(state.lastSurah, state.lastAyah.coerceAtLeast(1)) }) {
                        Text("تابع القراءة", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
                        Spacer(Modifier.height(WaTheme.spacing.xs))
                        Text(
                            "سورة $name • الآية ${WaDates.formatNumber(state.lastAyah.coerceAtLeast(1).toLong())}",
                            style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary,
                        )
                    }
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                }
            }
            item(key = "mode") {
                Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm), modifier = Modifier.padding(bottom = WaTheme.spacing.sm)) {
                    FilterChip(selected = mode == BrowseMode.SURAHS, onClick = { mode = BrowseMode.SURAHS }, label = { Text("السور") })
                    FilterChip(selected = mode == BrowseMode.JUZ, onClick = { mode = BrowseMode.JUZ }, label = { Text("الأجزاء") })
                }
            }
            if (mode == BrowseMode.SURAHS) {
                items(state.surahs, key = { it.number }) { s ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenSurah(s.number) }.padding(vertical = WaTheme.spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(WaDates.formatNumber(s.number.toLong()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(start = WaTheme.spacing.md)) {
                            Text(s.nameAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                            Text(
                                "${s.revelationPlaceAr ?: ""} · ${WaDates.formatNumber(s.ayahCount.toLong())} آية",
                                style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                            )
                        }
                    }
                    HorizontalDivider(color = WaTheme.colors.border)
                }
            } else {
                items(JUZ_STARTS.size, key = { it }) { i ->
                    val (surah, ayah) = JUZ_STARTS[i]
                    val name = state.surahs.firstOrNull { it.number == surah }?.nameAr ?: ""
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenAt(surah, ayah) }.padding(vertical = WaTheme.spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(WaDates.formatNumber((i + 1).toLong()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(start = WaTheme.spacing.md)) {
                            Text("الجزء ${WaDates.formatNumber((i + 1).toLong())}", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                            Text("يبدأ من سورة $name", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                        }
                    }
                    HorizontalDivider(color = WaTheme.colors.border)
                }
            }
        }
    }
}

data class QuranReaderState(
    val surah: QuranSurahEntity? = null,
    val ayat: List<QuranAyahEntity> = emptyList(),
    val focusAyah: Int? = null,
    val bookmarkedRefs: Set<String> = emptySet(),
    val notifyPreferredRefs: Set<String> = emptySet(),
)

class QuranReaderViewModel(
    private val repo: QuranTextRepository,
    private val bookmarks: QuranBookmarkRepository,
    private val notifyPrefs: QuranNotifyPrefs,
    private val prefs: AppPrefs,
    private val surahNumber: Int,
    val focusAyah: Int?,
) : ViewModel() {

    val state: StateFlow<QuranReaderState> = combine(
        repo.surah(surahNumber),
        repo.ayat(surahNumber),
        bookmarks.observeRefs(),
        notifyPrefs.refs,
    ) { s, ayat, refs, notifyRefs ->
        QuranReaderState(s, ayat, focusAyah, refs.toSet(), notifyRefs.toSet())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuranReaderState())

    init {
        viewModelScope.launch { prefs.setLastQuranPosition(surahNumber, focusAyah ?: 1) }
    }

    fun toggleBookmark(ayah: QuranAyahEntity) {
        val name = state.value.surah?.nameAr ?: ""
        viewModelScope.launch { bookmarks.toggle(ayah.surah, ayah.ayah, name, ayah.textAr) }
    }

    /** Mark/unmark this ayah as preferred for reminder selection ("أولوية التذكير"). */
    fun toggleNotifyPreferred(ayah: QuranAyahEntity) {
        viewModelScope.launch { notifyPrefs.toggle(ayah.surah, ayah.ayah) }
    }
}

@Composable
fun QuranReaderScreen(viewModel: QuranReaderViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    WaScreen(title = state.surah?.nameAr ?: "القرآن", onBack = onBack) { padding ->
        if (state.ayat.isEmpty()) {
            WaEmptyState(
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                title = "لم يُحمَّل نص المصحف بعد",
                body = "سيُحمَّل المصحف كاملًا لاحقًا ويُقرأ هنا في السياق.",
                modifier = Modifier.padding(padding),
            )
            return@WaScreen
        }

        val textColor = WaTheme.colors.textPrimary
        val focusColor = MaterialTheme.colorScheme.primary

        var selectedAyah by remember(state.surah?.number) { mutableStateOf<Int?>(null) }
        val scroll = rememberScrollState()
        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

        // Mushaf-style continuous reading: all ayat flow as one connected, justified passage with
        // inline verse-end markers ﴿N﴾ — not one card per ayah. We also record each ayah's character
        // range so a tap selects the right ayah and a deep-link can scroll to it. The text is stable
        // across taps (selection only drives the action bar), so long surahs tap without rebuilding.
        val built = remember(state.ayat, state.focusAyah, textColor, focusColor) {
            val ranges = ArrayList<IntArray>() // [ayah, startOffset, endOffset]
            val anno = buildAnnotatedString {
                state.ayat.forEach { a ->
                    val start = length
                    val color = if (a.ayah == state.focusAyah) focusColor else textColor
                    withStyle(SpanStyle(color = color)) {
                        append(a.textAr)
                        append("  ﴿${WaDates.formatNumber(a.ayah.toLong())}﴾  ")
                    }
                    ranges.add(intArrayOf(a.ayah, start, length))
                }
            }
            anno to ranges
        }
        val annotated = built.first
        val ranges = built.second

        // Open at the deep-linked / last-read ayah once the text is laid out.
        LaunchedEffect(state.focusAyah, layout, annotated) {
            val focus = state.focusAyah ?: return@LaunchedEffect
            val lay = layout ?: return@LaunchedEffect
            val r = ranges.firstOrNull { it[0] == focus } ?: return@LaunchedEffect
            val y = lay.getLineTop(lay.getLineForOffset(r[1])).toInt()
            runCatching { scroll.scrollTo(y) }
        }

        Column(Modifier.fillMaxSize().padding(padding)) {
            // Pinned surah heading (name · revelation place · ayah count) + page-focused surface.
            state.surah?.let { s ->
                Column(Modifier.fillMaxWidth().padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.sm)) {
                    Text(
                        s.nameAr, style = MaterialTheme.typography.headlineSmall, color = focusColor,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "${s.revelationPlaceAr ?: ""} · ${WaDates.formatNumber(s.ayahCount.toLong())} آية",
                        style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    )
                }
                HorizontalDivider(color = WaTheme.colors.border)
            }

            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)
                    .padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.md),
            ) {
                // البسملة على سطر مستقل في منتصف الصفحة في كل السور، عدا الفاتحة (هي الآية الأولى
                // فيها) والتوبة (لا بسملة في أولها).
                val surahNumber = state.surah?.number
                if (surahNumber != null && surahNumber != 1 && surahNumber != 9) {
                    Text(
                        "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
                        style = WaQuranReadingStyle.copy(color = textColor),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(WaTheme.spacing.md))
                }
                Text(
                    text = annotated,
                    style = WaQuranReadingStyle.copy(color = textColor),
                    textAlign = TextAlign.Justify,
                    onTextLayout = { layout = it },
                    modifier = Modifier.fillMaxWidth().pointerInput(ranges) {
                        detectTapGestures { pos ->
                            val lay = layout ?: return@detectTapGestures
                            val off = lay.getOffsetForPosition(pos)
                            val hit = ranges.firstOrNull { off >= it[1] && off < it[2] }
                            selectedAyah = if (hit != null && hit[0] != selectedAyah) hit[0] else null
                        }
                    },
                )
                Spacer(Modifier.height(WaTheme.spacing.md))
                Text(
                    "اضغط على آية لحفظها أو إضافتها إلى أولوية التذكير.",
                    style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text(
                    "نص المصحف: مشروع تنزيل (tanzil.net) — رواية حفص، غير محرَّف. الخط: Amiri Quran.",
                    style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
            }

            // Action bar for the tapped ayah — bookmark / أولوية التذكير / return in context.
            val sel = selectedAyah
            val ayah = sel?.let { n -> state.ayat.firstOrNull { it.ayah == n } }
            if (ayah != null) {
                val bookmarked = ayah.ref in state.bookmarkedRefs
                val notifyPreferred = ayah.ref in state.notifyPreferredRefs
                HorizontalDivider(color = WaTheme.colors.border)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "الآية ${WaDates.formatNumber(ayah.ayah.toLong())}",
                        style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.toggleNotifyPreferred(ayah) }) {
                        Icon(
                            if (notifyPreferred) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsNone,
                            contentDescription = if (notifyPreferred) "ضمن أولوية التذكير" else "أولوية التذكير",
                            tint = if (notifyPreferred) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                        )
                    }
                    IconButton(onClick = { viewModel.toggleBookmark(ayah) }) {
                        Icon(
                            if (bookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (bookmarked) "محفوظة" else "حفظ الآية",
                            tint = if (bookmarked) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

class QuranBookmarksViewModel(private val bookmarks: QuranBookmarkRepository) : ViewModel() {
    val items: StateFlow<List<QuranBookmarkEntity>> =
        bookmarks.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun remove(ref: String) { viewModelScope.launch { bookmarks.remove(ref) } }
}

@Composable
fun QuranBookmarksScreen(viewModel: QuranBookmarksViewModel, onBack: () -> Unit, onOpenAt: (Int, Int) -> Unit) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    WaScreen(title = "المحفوظات", onBack = onBack) { padding ->
        if (items.isEmpty()) {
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
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            items(items, key = { it.ref }) { b ->
                WaCard(modifier = Modifier.clickable { onOpenAt(b.surah, b.ayah) }) {
                    Text(
                        "سورة ${b.surahNameAr} • الآية ${WaDates.formatNumber(b.ayah.toLong())}",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(b.textAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { viewModel.remove(b.ref) }) {
                            Icon(Icons.Outlined.Bookmark, contentDescription = "إزالة", tint = WaTheme.colors.accent)
                        }
                    }
                }
            }
        }
    }
}
