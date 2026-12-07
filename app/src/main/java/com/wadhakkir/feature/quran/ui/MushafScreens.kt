package com.wadhakkir.feature.quran.ui

import android.app.Application
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.data.MushafDownloadWorker
import com.wadhakkir.feature.quran.data.MushafInstallState
import com.wadhakkir.feature.quran.data.MushafPackageStore
import com.wadhakkir.feature.quran.data.MushafPrefs
import com.wadhakkir.feature.quran.data.QuranTextRepository
import com.wadhakkir.feature.quran.domain.MushafIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class MushafDownloadProgress(val running: Boolean, val done: Int, val total: Int, val failed: Boolean)

class MushafViewModel(
    app: Application,
    private val store: MushafPackageStore,
    private val prefs: MushafPrefs,
    text: QuranTextRepository,
    private val unmeteredOnly: suspend () -> Boolean,
) : AndroidViewModel(app) {

    private val _install = MutableStateFlow<MushafInstallState?>(null)
    /** null while the on-disk check runs (off the main thread). */
    val install: StateFlow<MushafInstallState?> = _install.asStateFlow()

    val lastPage: StateFlow<Int?> = prefs.lastPage.map<Int, Int?> { it }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val bookmarks: StateFlow<Set<Int>> = prefs.bookmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    val suraNames: StateFlow<Map<Int, String>> = text.surahs()
        .map { list -> list.associate { it.number to it.nameAr } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val progress: StateFlow<MushafDownloadProgress> = WorkManager.getInstance(app)
        .getWorkInfosForUniqueWorkFlow(MushafDownloadWorker.UNIQUE)
        .map { infos ->
            val info = infos.firstOrNull()
            val running = info?.state == WorkInfo.State.RUNNING || info?.state == WorkInfo.State.ENQUEUED
            MushafDownloadProgress(
                running = running,
                done = info?.progress?.getInt(MushafDownloadWorker.KEY_DONE, 0) ?: 0,
                total = info?.progress?.getInt(MushafDownloadWorker.KEY_TOTAL, MushafIndex.PAGE_COUNT) ?: MushafIndex.PAGE_COUNT,
                failed = info?.state == WorkInfo.State.FAILED,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MushafDownloadProgress(false, 0, MushafIndex.PAGE_COUNT, false))

    init {
        refresh()
        // Re-check the package when a download finishes.
        viewModelScope.launch {
            progress.map { it.running }.distinctUntilChanged().collect { running -> if (!running) refresh() }
        }
    }

    fun refresh() {
        viewModelScope.launch { _install.value = withContext(Dispatchers.IO) { store.state() } }
    }

    fun download() {
        viewModelScope.launch { MushafDownloadWorker.start(getApplication(), unmeteredOnly()) }
    }

    fun setLastPage(page: Int) { viewModelScope.launch { prefs.setLastPage(page) } }
    fun toggleBookmark(page: Int) { viewModelScope.launch { prefs.toggleBookmark(page) } }
    fun pageFile(page: Int): File = store.pageFile(page)
}

/**
 * Entry point of the page Mushaf. Shows the verified 604-page reader when the package is installed;
 * otherwise an honest download card (with progress) and a link to the always-available text reader.
 */
@Composable
fun MushafScreen(viewModel: MushafViewModel, onBack: () -> Unit, onOpenTextReader: () -> Unit) {
    val install by viewModel.install.collectAsStateWithLifecycle()
    val lastPage by viewModel.lastPage.collectAsStateWithLifecycle()
    when (val s = install) {
        is MushafInstallState.Installed -> {
            val start = lastPage
            if (start == null) Box(Modifier.fillMaxSize()) else MushafReader(viewModel, s.index, start, onBack)
        }
        null -> WaScreen(title = "المصحف", onBack = onBack) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        else -> MushafDownloadScreen(viewModel, s, onBack, onOpenTextReader)
    }
}

@Composable
private fun MushafDownloadScreen(
    viewModel: MushafViewModel,
    state: MushafInstallState,
    onBack: () -> Unit,
    onOpenTextReader: () -> Unit,
) {
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    WaScreen(title = "المصحف بالصفحات", onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(WaTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            WaCard {
                Text("مصحف المدينة النبوية — رواية حفص عن عاصم", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text(
                    "٦٠٤ صفحات بصورتها الرسمية من مجمع الملك فهد لطباعة المصحف الشريف. يُنزَّل مرة واحدة (نحو ٧٥ ميغابايت) " +
                        "ثم يعمل دون إنترنت، ويُتحقَّق من كل صفحة ببصمتها قبل اعتمادها.",
                    style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(WaTheme.spacing.md))
                val partial = state as? MushafInstallState.Partial
                if (progress.running) {
                    val done = progress.done
                    Text(
                        "جارٍ التنزيل والتحقق: ${WaDates.formatNumber(done.toLong())} من ${WaDates.formatNumber(progress.total.toLong())}",
                        style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textPrimary,
                    )
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    LinearProgressIndicator(progress = { if (progress.total > 0) done / progress.total.toFloat() else 0f }, modifier = Modifier.fillMaxWidth())
                } else {
                    if (partial != null && partial.verifiedPages > 0) {
                        Text(
                            "اكتمل ${WaDates.formatNumber(partial.verifiedPages.toLong())} من ${WaDates.formatNumber(partial.totalPages.toLong())} صفحة؛ المصحف ليس متاحًا دون اتصال بعد.",
                            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                        )
                        Spacer(Modifier.height(WaTheme.spacing.sm))
                    }
                    if (progress.failed) {
                        Text("تعذّر إكمال التنزيل. ستُحفظ الصفحات المكتملة ويمكنك المتابعة لاحقًا.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(WaTheme.spacing.sm))
                    }
                    WaPrimaryButton(
                        text = if (partial != null && partial.verifiedPages > 0) "متابعة التنزيل" else "تنزيل المصحف للقراءة دون اتصال",
                        onClick = viewModel::download,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            WaSecondaryButton(text = "القراءة النصية (متاحة الآن دون اتصال)", onClick = onOpenTextReader, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Page cache shared by the pager: only the visible page and its neighbours stay decoded. */
private class PageBitmapCache : LruCache<Int, ImageBitmap>(5)

@Composable
private fun MushafReader(viewModel: MushafViewModel, index: MushafIndex, startPage: Int, onBack: () -> Unit) {
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val names by viewModel.suraNames.collectAsStateWithLifecycle()
    // Page N is pager index N-1. In the app's RTL layout the pager advances right-to-left like a Mushaf.
    val pager = rememberPagerState(initialPage = (startPage - 1).coerceIn(0, index.pageCount - 1)) { index.pageCount }
    val cache = remember { PageBitmapCache() }
    val scope = rememberCoroutineScope()
    var chrome by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<String?>(null) } // "sura" | "juz" | "bookmarks"

    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { viewModel.setLastPage(it + 1) }
    }

    val page = pager.currentPage + 1
    val sura = index.suraForPage(page)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        HorizontalPager(
            state = pager,
            beyondViewportPageCount = 1,
            key = { it },
            modifier = Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { chrome = !chrome }) },
        ) { i ->
            MushafPage(viewModel.pageFile(i + 1), i + 1, cache)
        }

        if (chrome) {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)).statusBarsPadding()
                    .padding(horizontal = WaTheme.spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع") }
                Column(Modifier.weight(1f)) {
                    Text("سورة ${names[sura] ?: ""}", style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
                    Text(
                        "الجزء ${WaDates.formatNumber(index.juzForPage(page).toLong())} • الصفحة ${WaDates.formatNumber(page.toLong())}",
                        style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                    )
                }
                val marked = page in bookmarks
                IconButton(onClick = { viewModel.toggleBookmark(page) }) {
                    Icon(
                        if (marked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (marked) "إزالة علامة الصفحة" else "وضع علامة على الصفحة",
                        tint = if (marked) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                    )
                }
            }
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)).navigationBarsPadding()
                    .padding(WaTheme.spacing.xs),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TextButton(onClick = { picker = "sura" }) { Text("السور") }
                TextButton(onClick = { picker = "juz" }) { Text("الأجزاء") }
                TextButton(onClick = { picker = "bookmarks" }) { Text("العلامات") }
            }
        }
    }

    val jump: (Int) -> Unit = { target ->
        picker = null
        scope.launch { pager.scrollToPage((target - 1).coerceIn(0, index.pageCount - 1)) }
    }
    when (picker) {
        "sura" -> PickerDialog("السور", (1..MushafIndex.SURA_COUNT).map { s ->
            "${WaDates.formatNumber(s.toLong())}. ${names[s] ?: ""}" to index.pageForSura(s)
        }, onPick = jump, onDismiss = { picker = null })
        "juz" -> PickerDialog("الأجزاء", (1..MushafIndex.JUZ_COUNT).map { j ->
            "الجزء ${WaDates.formatNumber(j.toLong())}" to index.pageForJuz(j)
        }, onPick = jump, onDismiss = { picker = null })
        "bookmarks" -> PickerDialog("العلامات", bookmarks.sorted().map { p ->
            "الصفحة ${WaDates.formatNumber(p.toLong())} • سورة ${names[index.suraForPage(p)] ?: ""}" to p
        }, onPick = jump, onDismiss = { picker = null })
    }
}

@Composable
private fun PickerDialog(title: String, rows: List<Pair<String, Int>>, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (rows.isEmpty()) {
                Text("لا توجد علامات بعد.", color = WaTheme.colors.textSecondary)
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(rows, key = { it.first + it.second }) { (label, page) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(page) }.padding(vertical = WaTheme.spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Text(WaDates.formatNumber(page.toLong()), style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } },
    )
}

/** One page image, decoded off the main thread at (at most) the screen width and kept in a small LRU. */
@Composable
private fun MushafPage(file: File, page: Int, cache: PageBitmapCache) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val targetWidth = with(LocalDensity.current) { maxWidth.roundToPx() }
        val bitmap by produceState<ImageBitmap?>(initialValue = cache.get(page), page, targetWidth) {
            if (value == null) {
                value = withContext(Dispatchers.IO) { decode(file, targetWidth) }?.also { cache.put(page, it) }
            }
        }
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().semantics { contentDescription = "صفحة $page من المصحف" },
            )
        } else {
            Text(
                "الصفحة ${WaDates.formatNumber(page.toLong())}",
                color = Color.Gray, textAlign = TextAlign.Center,
            )
        }
    }
}

private fun decode(file: File, targetWidth: Int): ImageBitmap? {
    if (!file.isFile) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= targetWidth) sample *= 2
    return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}
