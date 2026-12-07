package com.wadhakkir.feature.quran.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.data.MushafDownloadWorker
import com.wadhakkir.feature.quran.data.MushafFailure
import com.wadhakkir.feature.quran.data.MushafInstallState
import com.wadhakkir.feature.quran.data.MushafPackageStore
import com.wadhakkir.feature.quran.data.MushafPrefs
import com.wadhakkir.feature.quran.data.QuranBookmarkRepository
import com.wadhakkir.feature.quran.data.QuranTextRepository
import com.wadhakkir.feature.quran.domain.LegacyAyahRef
import com.wadhakkir.feature.quran.domain.LegacyPlacement
import com.wadhakkir.feature.quran.domain.MushafIndex
import com.wadhakkir.feature.quran.domain.MushafLegacyMapping
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class MushafDownloadProgress(
    val running: Boolean,
    val verifiedPages: Int,
    val totalPages: Int,
    val verifiedBytes: Long,
    val totalBytes: Long,
    val failure: MushafFailure?,
    val neededBytes: Long,
)

/** A bookmark row of the picker: an official page bookmark or a legacy ayah bookmark placed on its page. */
data class MushafBookmarkRow(val label: String, val page: Int?)

class MushafViewModel(
    app: Application,
    private val store: MushafPackageStore,
    private val prefs: MushafPrefs,
    text: QuranTextRepository,
    legacyBookmarkRepository: QuranBookmarkRepository,
    private val appPrefs: AppPrefs,
    /** Page requested by a deep link (notification); overrides the last-read page. */
    private val requestedPage: Int?,
    /** Sura (and ayah) requested by a deep link (daily ayah, legacy links); placed on its verified page. */
    private val requestedSura: Int? = null,
    private val requestedAyah: Int = 1,
    private val unmeteredOnly: suspend () -> Boolean,
) : AndroidViewModel(app) {

    private val _index = MutableStateFlow<MushafIndex?>(null)
    val index: StateFlow<MushafIndex?> = _index.asStateFlow()

    private val _install = MutableStateFlow<MushafInstallState?>(null)
    /** null while the on-disk check runs (off the main thread). */
    val install: StateFlow<MushafInstallState?> = _install.asStateFlow()

    private val _startPage = MutableStateFlow<Int?>(null)
    /** Page the reader opens at, resolved once: deep link, else last read (incl. migrated legacy position), else 1. */
    val startPage: StateFlow<Int?> = _startPage.asStateFlow()

    val bookmarks: StateFlow<Set<Int>> = prefs.bookmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    val suraNames: StateFlow<Map<Int, String>> = text.surahs()
        .map { list -> list.associate { it.number to it.nameAr } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Legacy ayah bookmarks of the retired text reader, each kept as sura:aya and shown on its verified page. */
    val legacyBookmarks: StateFlow<List<LegacyPlacement>> = combine(legacyBookmarkRepository.observeAll(), index.filterNotNull()) { rows, idx ->
        rows.map { MushafLegacyMapping.place(LegacyAyahRef(it.surah, it.ayah), idx) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val progress: StateFlow<MushafDownloadProgress> = WorkManager.getInstance(app)
        .getWorkInfosForUniqueWorkFlow(MushafDownloadWorker.UNIQUE)
        .map { infos ->
            val info = infos.firstOrNull()
            val running = info?.state == WorkInfo.State.RUNNING || info?.state == WorkInfo.State.ENQUEUED
            val failed = info?.state == WorkInfo.State.FAILED
            MushafDownloadProgress(
                running = running,
                verifiedPages = info?.progress?.getInt(MushafDownloadWorker.KEY_DONE, 0) ?: 0,
                totalPages = info?.progress?.getInt(MushafDownloadWorker.KEY_TOTAL, MushafIndex.PAGE_COUNT) ?: MushafIndex.PAGE_COUNT,
                verifiedBytes = info?.progress?.getLong(MushafDownloadWorker.KEY_BYTES_DONE, 0L) ?: 0L,
                totalBytes = info?.progress?.getLong(MushafDownloadWorker.KEY_BYTES_TOTAL, 0L) ?: 0L,
                failure = if (failed) {
                    MushafFailure.entries.firstOrNull { it.name == info?.outputData?.getString(MushafDownloadWorker.KEY_ERROR) }
                        ?: MushafFailure.NETWORK
                } else {
                    null
                },
                neededBytes = info?.outputData?.getLong(MushafDownloadWorker.KEY_NEEDED_BYTES, 0L) ?: 0L,
            )
        }
        .stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000),
            MushafDownloadProgress(false, 0, MushafIndex.PAGE_COUNT, 0, 0, null, 0),
        )

    init {
        viewModelScope.launch {
            val idx = withContext(Dispatchers.IO) { store.index }
            _index.value = idx
            _startPage.value = resolveStartPage(idx)
            refresh()
        }
        // Re-check the package when a download stops.
        viewModelScope.launch {
            progress.map { it.running }.distinctUntilChanged().collect { running -> if (!running && _index.value != null) refresh() }
        }
    }

    private suspend fun resolveStartPage(idx: MushafIndex): Int {
        if (!prefs.legacyMigrated()) {
            // One-time: place the text reader's last-read ayah on its verified official page.
            val s = appPrefs.settings.first()
            prefs.completeLegacyMigration(MushafLegacyMapping.resumePage(prefs.lastPageOnce(), s.lastQuranSurah, s.lastQuranAyah, idx))
        }
        val fromAyah = requestedSura?.let { s -> idx.pageForAyah(s, requestedAyah) ?: idx.pageForSura(s) }
        return (requestedPage ?: fromAyah ?: prefs.lastPageOnce() ?: 1).coerceIn(1, idx.pageCount)
    }

    fun refresh() {
        viewModelScope.launch { _install.value = withContext(Dispatchers.IO) { store.state() } }
    }

    fun download() {
        viewModelScope.launch { MushafDownloadWorker.start(getApplication(), unmeteredOnly()) }
    }

    suspend fun wifiOnly(): Boolean = unmeteredOnly()

    fun setLastPage(page: Int) { viewModelScope.launch { prefs.setLastPage(page) } }
    fun toggleBookmark(page: Int) { viewModelScope.launch { prefs.toggleBookmark(page) } }
    fun pageFile(page: Int): File = store.pageFile(page)
}

/**
 * The Quran in WADHAKKIR: the official Madinah Mushaf (KFGQPC, Hafs) page images, read offline. Until all
 * 604 pages are installed and verified, only the one-time download is offered; there is no other Quran
 * presentation in the app.
 */
@Composable
fun MushafScreen(viewModel: MushafViewModel, onBack: () -> Unit) {
    val install by viewModel.install.collectAsStateWithLifecycle()
    val start by viewModel.startPage.collectAsStateWithLifecycle()
    val s = install
    val page = start
    when {
        s is MushafInstallState.Installed && page != null -> MushafReader(viewModel, s.index, page, onBack)
        s is MushafInstallState.NotInstalled -> MushafDownloadScreen(viewModel, s, onBack)
        else -> WaScreen(title = "المصحف", onBack = onBack) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

private fun megabytes(bytes: Long): String = WaDates.formatNumber(((bytes + 999_999) / 1_000_000).coerceAtLeast(0))

@Composable
private fun MushafDownloadScreen(viewModel: MushafViewModel, state: MushafInstallState.NotInstalled, onBack: () -> Unit) {
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val index by viewModel.index.collectAsStateWithLifecycle()
    val wifiOnly by produceState(initialValue = false) { value = viewModel.wifiOnly() }
    val total = index?.totalBytes ?: 0L
    WaScreen(title = "المصحف", onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(WaTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            WaCard {
                Text("مصحف المدينة النبوية — رواية حفص عن عاصم", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text(
                    "صفحات المصحف الرسمية (٦٠٤ صفحات) كما نشرها مجمع الملك فهد لطباعة المصحف الشريف، دون أي تعديل. " +
                        "تُنزَّل مرة واحدة (نحو ${megabytes(total)} ميغابايت) ثم تُقرأ دون اتصال بالإنترنت، " +
                        "ويُتحقَّق من كل صفحة ببصمتها قبل اعتمادها.",
                    style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(WaTheme.spacing.md))
                if (progress.running) {
                    val done = progress.verifiedPages
                    val remaining = (progress.totalBytes - progress.verifiedBytes).takeIf { progress.totalBytes > 0 } ?: state.remainingBytes
                    Text(
                        "جارٍ التنزيل والتحقق: ${WaDates.formatNumber(done.toLong())} من ${WaDates.formatNumber(progress.totalPages.toLong())} صفحة",
                        style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textPrimary,
                    )
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    LinearProgressIndicator(
                        progress = { if (progress.totalPages > 0) done / progress.totalPages.toFloat() else 0f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text("المتبقي نحو ${megabytes(remaining)} ميغابايت", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                    if (wifiOnly) {
                        Text("ينتظر التنزيل شبكة Wi-Fi حسب إعداد تنزيل الوسائط.", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                    }
                } else {
                    if (state.presentPages > 0) {
                        Text(
                            "اكتمل ${WaDates.formatNumber(state.presentPages.toLong())} من ${WaDates.formatNumber(state.totalPages.toLong())} صفحة " +
                                "(المتبقي نحو ${megabytes(state.remainingBytes)} ميغابايت). لن يُعدّ المصحف متاحًا دون اتصال حتى تكتمل كل الصفحات.",
                            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                        )
                        Spacer(Modifier.height(WaTheme.spacing.sm))
                    }
                    when (progress.failure) {
                        MushafFailure.STORAGE -> Text(
                            "لا توجد مساحة كافية. يلزم نحو ${megabytes(progress.neededBytes)} ميغابايت متاحة؛ حرّر بعض المساحة ثم أعد المحاولة.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                        )
                        null -> Unit
                        else -> Text(
                            "تعذّر إكمال التنزيل. الصفحات المكتملة محفوظة، وستُستكمل البقية عند إعادة المحاولة.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (progress.failure != null) Spacer(Modifier.height(WaTheme.spacing.sm))
                    WaPrimaryButton(
                        text = when {
                            progress.failure != null -> "إعادة المحاولة"
                            state.presentPages > 0 -> "متابعة التنزيل"
                            else -> "تنزيل المصحف للقراءة دون اتصال"
                        },
                        onClick = viewModel::download,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            SourceNotice()
        }
    }
}

@Composable
private fun SourceNotice() {
    Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
        Text(
            "مصحف المدينة النبوية — مجمع الملك فهد لطباعة المصحف الشريف، المدينة المنورة، رواية حفص عن عاصم.",
            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textPrimary,
        )
        Text(
            "النسخة الرقمية الرسمية (qurancomplex.gov.sa) متاحة للاستخدام في البرامج الحاسوبية وفق حقوق الاستخدام المنشورة، " +
                "وتُعرض صفحاتها هنا كما هي دون تعديل. هذا التطبيق غير تابع للمجمع ولا يمثّله.",
            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
        )
    }
}

/** Decoded pages, bounded by bytes: only the visible page and its neighbours stay in memory. */
private class PageBitmapCache(maxBytes: Int) : LruCache<Int, Bitmap>(maxBytes) {
    override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
}

@Composable
private fun MushafReader(viewModel: MushafViewModel, index: MushafIndex, startPage: Int, onBack: () -> Unit) {
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val legacy by viewModel.legacyBookmarks.collectAsStateWithLifecycle()
    val names by viewModel.suraNames.collectAsStateWithLifecycle()
    val pager = rememberPagerState(initialPage = (startPage - 1).coerceIn(0, index.pageCount - 1)) { index.pageCount }
    val cache = remember { PageBitmapCache((Runtime.getRuntime().maxMemory() / 8).toInt().coerceAtMost(64 * 1024 * 1024)) }
    val scope = rememberCoroutineScope()
    var chrome by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<String?>(null) } // "sura" | "juz" | "bookmarks" | "source"
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().collect {
            viewModel.setLastPage(it + 1)
            zoom = 1f
            pan = Offset.Zero
        }
    }

    val page = pager.currentPage + 1
    val sura = index.suraForPage(page)
    Box(Modifier.fillMaxSize().background(Color.White)) {
        // A Mushaf is read right-to-left whatever the device locale: page N+1 lies to the left of page N,
        // so the reader swipes rightwards to advance.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            HorizontalPager(
                state = pager,
                beyondViewportPageCount = 1,
                userScrollEnabled = zoom <= 1f,
                key = { it },
                modifier = Modifier.fillMaxSize(),
            ) { i ->
                val current = i == pager.currentPage
                MushafPage(
                    file = viewModel.pageFile(i + 1),
                    page = i + 1,
                    cache = cache,
                    zoom = if (current) zoom else 1f,
                    pan = if (current) pan else Offset.Zero,
                    onTransform = { z, p -> zoom = z; pan = p },
                    onTap = { chrome = !chrome },
                )
            }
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
                TextButton(onClick = { picker = "source" }) { Text("المصدر") }
            }
        }
    }

    val jump: (Int) -> Unit = { target ->
        picker = null
        scope.launch { pager.scrollToPage((target - 1).coerceIn(0, index.pageCount - 1)) }
    }
    when (picker) {
        "sura" -> PickerDialog("السور", (1..MushafIndex.SURA_COUNT).map { s ->
            MushafBookmarkRow("${WaDates.formatNumber(s.toLong())}. ${names[s] ?: ""}", index.pageForSura(s))
        }, onPick = jump, onDismiss = { picker = null })
        "juz" -> PickerDialog("الأجزاء", (1..MushafIndex.JUZ_COUNT).map { j ->
            MushafBookmarkRow("الجزء ${WaDates.formatNumber(j.toLong())}", index.pageForJuz(j))
        }, onPick = jump, onDismiss = { picker = null })
        "bookmarks" -> {
            val rows = bookmarks.sorted().map { p ->
                MushafBookmarkRow("الصفحة ${WaDates.formatNumber(p.toLong())} • سورة ${names[index.suraForPage(p)] ?: ""}", p)
            } + legacy.map { placement ->
                when (placement) {
                    is LegacyPlacement.OnPage -> MushafBookmarkRow(
                        "آية محفوظة: سورة ${names[placement.ref.sura] ?: ""} • الآية ${WaDates.formatNumber(placement.ref.aya.toLong())}",
                        placement.page,
                    )
                    // Kept as a recoverable reference: the user resumes from the sura instead of losing it.
                    is LegacyPlacement.Unmapped -> MushafBookmarkRow(
                        "مرجع محفوظ ${WaDates.formatNumber(placement.ref.sura.toLong())}:${WaDates.formatNumber(placement.ref.aya.toLong())} — افتح السورة من قائمة السور",
                        null,
                    )
                }
            }
            PickerDialog("العلامات", rows, onPick = jump, onDismiss = { picker = null })
        }
        "source" -> AlertDialog(
            onDismissRequest = { picker = null },
            title = { Text("مصدر المصحف") },
            text = { SourceNotice() },
            confirmButton = { TextButton(onClick = { picker = null }) { Text("إغلاق") } },
        )
    }
}

@Composable
private fun PickerDialog(title: String, rows: List<MushafBookmarkRow>, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (rows.isEmpty()) {
                Text("لا توجد علامات بعد.", color = WaTheme.colors.textSecondary)
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(rows, key = { it.label + it.page }) { row ->
                        val target = row.page
                        Row(
                            Modifier.fillMaxWidth()
                                .then(if (target != null) Modifier.clickable { onPick(target) } else Modifier)
                                .padding(vertical = WaTheme.spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(row.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            if (target != null) {
                                Text(WaDates.formatNumber(target.toLong()), style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } },
    )
}

/**
 * One official page, shown whole (ContentScale.Fit keeps its aspect ratio; nothing is cropped or drawn
 * over it). Decoded off the main thread and kept in a small byte-bounded LRU. Pinch or double-tap zooms;
 * while zoomed, one finger pans and the pager does not turn.
 */
@Composable
private fun MushafPage(
    file: File,
    page: Int,
    cache: PageBitmapCache,
    zoom: Float,
    pan: Offset,
    onTransform: (Float, Offset) -> Unit,
    onTap: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val maxPanX = constraints.maxWidth / 2f
        val maxPanY = constraints.maxHeight / 2f
        // Gesture handlers live across recompositions; always read the latest zoom, pan and callbacks.
        val currentZoom by rememberUpdatedState(zoom)
        val currentPan by rememberUpdatedState(pan)
        val transform by rememberUpdatedState(onTransform)
        val tap by rememberUpdatedState(onTap)
        val bitmap by produceState<Bitmap?>(initialValue = cache.get(page), page) {
            if (value == null) value = withContext(Dispatchers.IO) { decode(file) }?.also { cache.put(page, it) }
        }
        val bmp = bitmap
        if (bmp != null) {
            val image = remember(bmp) { bmp.asImageBitmap() }
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
                    .semantics { contentDescription = "الصفحة $page من المصحف" }
                    .pointerInput(page) {
                        detectTapGestures(
                            onTap = { tap() },
                            onDoubleTap = { if (currentZoom > 1f) transform(1f, Offset.Zero) else transform(2.5f, Offset.Zero) },
                        )
                    }
                    .pointerInput(page) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var z = currentZoom
                            var p = currentPan
                            do {
                                val event = awaitPointerEvent()
                                val multi = event.changes.count { it.pressed } > 1
                                if (multi || z > 1f) {
                                    z = (z * event.calculateZoom()).coerceIn(1f, 5f)
                                    val next = p + event.calculatePan()
                                    p = if (z <= 1f) Offset.Zero else Offset(
                                        next.x.coerceIn(-maxPanX * (z - 1), maxPanX * (z - 1)),
                                        next.y.coerceIn(-maxPanY * (z - 1), maxPanY * (z - 1)),
                                    )
                                    transform(z, p)
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                    },
            )
        } else {
            Text("الصفحة ${WaDates.formatNumber(page.toLong())}", color = Color.Gray, textAlign = TextAlign.Center)
        }
    }
}

/** Full-resolution decode (pages are 1440 px wide) so zooming stays sharp; never upscaled. */
private fun decode(file: File): Bitmap? =
    if (file.isFile) BitmapFactory.decodeFile(file.absolutePath) else null
