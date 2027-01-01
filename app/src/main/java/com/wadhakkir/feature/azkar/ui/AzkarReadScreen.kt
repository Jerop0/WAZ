package com.wadhakkir.feature.azkar.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.LimitedTextSize
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaAyah
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.WaRing
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.component.WaTopAction
import com.wadhakkir.core.designsystem.theme.WaDhikrStyle
import com.wadhakkir.core.designsystem.theme.WaNaskhSmallStyle
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.azkar.data.AdhkarFavorites
import com.wadhakkir.feature.azkar.data.AdhkarProgressPrefs
import com.wadhakkir.feature.azkar.data.AzkarItem
import com.wadhakkir.feature.azkar.data.AzkarProvenance
import com.wadhakkir.feature.azkar.data.AzkarRepository
import com.wadhakkir.feature.azkar.data.AzkarSection
import com.wadhakkir.feature.azkar.domain.AdhkarBenefit
import com.wadhakkir.feature.azkar.domain.AdhkarReading
import com.wadhakkir.feature.azkar.domain.DhikrDisplay
import com.wadhakkir.feature.azkar.domain.DhikrPart
import com.wadhakkir.feature.quran.data.QuranTextRepository
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.TextSharing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One dhikr ready for the page, with everything that is known about it. */
data class ReadyDhikr(
    val item: AzkarItem, val parts: List<DhikrPart>, val benefit: AdhkarBenefit?, val meaning: String?, val ayat: List<String>,
) {
    /** Letters of the whole dhikr, for the size of the text. */
    val length: Int get() = parts.sumOf { p -> when (p) { is DhikrPart.Words -> p.text.length; is DhikrPart.Ayat -> p.rows.sumOf { it.second.length } } }
}

data class AzkarReadState(
    val title: String,
    val dhikr: List<ReadyDhikr>,
    val index: Int,
    val counts: Map<Int, Int> = emptyMap(),
    val textStep: Int = AdhkarProgressPrefs.DEFAULT_STEP,
    val finished: Boolean = false,
    /** The dhikr of the last tap, so that a tap by mistake can be taken back even after the page moved on. */
    val lastTap: Int? = null,
    val favorites: Set<Int> = emptySet(),
    /** When this chapter is said, and what it means, from the owner's guide. */
    val occasion: String? = null,
    val guide: String? = null,
    val guideSource: String? = null,
    /** The chapters beside this one in the book. */
    val previousChapter: AzkarSection? = null,
    val nextChapter: AzkarSection? = null,
) {
    val count: Int get() = counts[index] ?: 0
    val target: Int get() = dhikr[index].item.count
    val done: Int get() = AdhkarReading.doneOf(dhikr.map { it.item.count }, counts)
}

/** Reads one section, one dhikr at a time. The counts are saved at every tap and start again on a new day. */
class AzkarReadViewModel(
    val sectionId: String,
    private val repository: AzkarRepository,
    private val progress: AdhkarProgressPrefs,
    private val favorites: AdhkarFavorites,
    private val quran: QuranTextRepository,
) : ViewModel() {
    private data class Place(val index: Int, val finished: Boolean = false, val lastTap: Int? = null)
    private data class Loaded(val section: AzkarSection, val dhikr: List<ReadyDhikr>, val occasion: String?, val guide: AzkarSection?, val beside: Pair<AzkarSection?, AzkarSection?>)

    private val loaded = MutableStateFlow<Loaded?>(null)
    private val place = MutableStateFlow<Place?>(null)
    private val taps = Mutex()

    /** True when there is no such section, for example no favourite yet. */
    val missing = MutableStateFlow(false)

    /** Counts up at each completed dhikr: the screen answers it with a short vibration. */
    val completed = MutableStateFlow(0)

    val state: StateFlow<AzkarReadState?> = combine(loaded, place, progress.sectionProgress(sectionId), progress.textStep, favorites.refs) { l, p, counts, step, stars ->
        if (l == null || p == null) null
        else AzkarReadState(l.section.title, l.dhikr, p.index, counts, step, p.finished, p.lastTap, stars, l.occasion, l.guide?.meaning, l.guide?.meaningSource, l.beside.first, l.beside.second)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            // «المفضلة» is read once, so taking a star away does not move what is on the page.
            val section = if (sectionId == AzkarProvenance.FAVORITES_ID) repository.favoritesSection(favorites.refs.value) else repository.section(sectionId)
            if (section == null || section.items.isEmpty()) {
                missing.value = true
                return@launch
            }
            val benefits = repository.benefitsByRef()
            val suras = section.items.flatMap { repository.passages[it.ref].orEmpty() }.map { it.surah }.distinct()
                .associateWith { s -> quran.ayat(s).first().associate { it.ayah to it.textAr } }
            val guide = repository.guideFor(section)
            loaded.value = Loaded(
                section,
                section.items.map { item ->
                    ReadyDhikr(
                        item, DhikrDisplay.parts(item.text, item.count, repository.passages[item.ref].orEmpty()) { s, a -> suras[s]?.get(a) },
                        item.ref?.let { benefits[it] }, item.ref?.let { repository.meaningsByRef[it] }, item.ref?.let { repository.quranRefs[it] }.orEmpty(),
                    )
                },
                guide?.occasion, guide, repository.neighbours(section),
            )
            place.value = Place(AdhkarReading.start(section.items.map { it.count }, progress.sectionProgress(sectionId).first()))
        }
    }

    private fun targets(): List<Int> = loaded.value?.section?.items.orEmpty().map { it.count }

    /** One repetition. At the last one the next dhikr that is left comes by itself. */
    fun tap() {
        viewModelScope.launch {
            // One after the other: two quick taps must count as two.
            taps.withLock {
                val p = place.value ?: return@withLock
                val targets = targets()
                if (p.finished || AdhkarReading.isDone(p.index, targets, progress.sectionProgress(sectionId).first())) return@withLock
                progress.increment(sectionId, p.index, targets[p.index])
                val counts = progress.sectionProgress(sectionId).first()
                if (!AdhkarReading.isDone(p.index, targets, counts)) {
                    place.value = p.copy(lastTap = p.index)
                    return@withLock
                }
                completed.value += 1
                val next = AdhkarReading.next(p.index, targets, counts)
                place.value = if (next == null) Place(p.index, finished = true, lastTap = p.index) else Place(next, lastTap = p.index)
            }
        }
    }

    /** Takes the last tap back, and returns to its dhikr. */
    fun undo() {
        viewModelScope.launch {
            taps.withLock {
                val last = place.value?.lastTap ?: return@withLock
                progress.decrement(sectionId, last)
                val left = progress.sectionProgress(sectionId).first()[last] ?: 0
                place.value = Place(last, lastTap = last.takeIf { left > 0 })
            }
        }
    }

    /** Starts the count of the dhikr on the page again. */
    fun resetItem() {
        viewModelScope.launch {
            taps.withLock {
                val p = place.value ?: return@withLock
                progress.resetItem(sectionId, p.index)
                place.value = Place(p.index)
            }
        }
    }

    fun previous() { place.value?.let { place.value = Place(if (it.finished) it.index else (it.index - 1).coerceAtLeast(0)) } }

    fun next() {
        val p = place.value ?: return
        place.value = if (p.index >= targets().lastIndex) Place(p.index, finished = true) else Place(p.index + 1)
    }

    fun changeSize() { viewModelScope.launch { progress.setTextStep((progress.textStep.first() + 1) % AdhkarProgressPrefs.TEXT_STEPS.size) } }

    fun reset() {
        viewModelScope.launch {
            taps.withLock {
                progress.resetSection(sectionId)
                place.value = Place(0)
            }
        }
    }

    fun toggleFavorite(ref: Int) = favorites.toggle(ref)
}

data class AzkarReadActions(
    val onClose: () -> Unit = {},
    val onTap: () -> Unit = {},
    val onUndo: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onSize: () -> Unit = {},
    val onReset: () -> Unit = {},
    val onFavorite: (Int) -> Unit = {},
    val onReadSurah: ((Int) -> Unit)? = null,
    val onResetItem: () -> Unit = {},
    val onOpenSection: ((String) -> Unit)? = null,
)

@Composable
fun AzkarReadScreen(viewModel: AzkarReadViewModel, onBack: () -> Unit, onReadSurah: ((Int) -> Unit)? = null, onOpenSection: ((String) -> Unit)? = null) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val missing by viewModel.missing.collectAsStateWithLifecycle()
    val completed by viewModel.completed.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val before = remember { completed }
    androidx.compose.runtime.LaunchedEffect(completed) { if (completed > before) pulse(context) }
    val actions = AzkarReadActions(
        onBack, viewModel::tap, viewModel::undo, viewModel::previous, viewModel::next, viewModel::changeSize, viewModel::reset, viewModel::toggleFavorite,
        onReadSurah.takeIf { viewModel.sectionId == "sleep" },
        viewModel::resetItem, onOpenSection,
    )
    val s = state
    if (missing) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("لا أذكار هنا بعد", style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary)
            WaHint("افتح أي ذكر، واختر «إضافة إلى المفضلة» من القائمة أعلى الصفحة.", Modifier.padding(vertical = 12.dp))
            WaPrimaryButton("رجوع", onClick = onBack)
        }
    } else if (s != null) {
        val visits = remember { context.getSharedPreferences("adhkar_page", Context.MODE_PRIVATE).let { p -> p.getInt("visits", 0).also { if (it < HINTS) p.edit().putInt("visits", it + 1).apply() } } }
        AzkarReadContent(s, actions, hint = visits < HINTS)
    }
}

/** After so many visits everyone knows where to press. */
private const val HINTS = 3

/** One short vibration at the end of a dhikr. It follows the phone: nothing is felt where the user switched touch vibration off. */
private fun pulse(context: Context) {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    vibrator?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
}

/** One dhikr on the page. A tap anywhere counts, a swipe goes to the next or the one before; the buttons keep their own taps. */
@Composable
fun AzkarReadContent(s: AzkarReadState, actions: AzkarReadActions = AzkarReadActions(), /** Said on the first three visits only. */ hint: Boolean = false) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopLine(s, actions)
        WaProgressLine(s.done.toFloat() / s.dhikr.size, Modifier.fillMaxWidth().padding(horizontal = WaTheme.spacing.screenGutter, vertical = 6.dp))
        if (s.finished) {
            Finished(s, actions, Modifier.weight(1f))
            return@Column
        }
        val current = s.dhikr[s.index]
        val touch = remember { MutableInteractionSource() }
        val now by rememberUpdatedState(actions)
        var meaning by remember(s.index) { mutableStateOf(false) }
        Column(
            Modifier.weight(1f).fillMaxWidth()
                .pointerInput(Unit) {
                    val enough = 56.dp.toPx()
                    var moved = 0f
                    detectHorizontalDragGestures(onDragStart = { moved = 0f }, onDragEnd = {
                        // The pages lie from right to left: pulling to the right brings the next one.
                        if (moved > enough) now.onNext() else if (moved < -enough) now.onPrevious()
                    }) { _, by -> moved += by }
                }
                .clickable(touch, indication = null, onClick = actions.onTap)
                .testTag("dhikr_page"),
        ) {
            key(s.index) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val scroll = rememberScrollState()
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = maxHeight).padding(horizontal = WaTheme.spacing.screenGutter, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards, Alignment.CenterVertically),
                    ) {
                        DhikrText(current, AdhkarProgressPrefs.TEXT_STEPS[s.textStep])
                        current.item.countNote?.let { WaHint(it, Modifier.align(Alignment.CenterHorizontally)) }
                        About(current, meaning)
                    }
                }
            }
            if (hint) WaHint("اضغط في أي مكان لتعدّ · اسحب للذكر التالي", Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp).testTag("dhikr_hint"))
        }
        HorizontalDivider(Modifier.padding(horizontal = WaTheme.spacing.screenGutter), color = WaTheme.colors.border)
        Counter(s, actions, meaning.takeIf { current.item.ref != null && current.meaning != null }) { meaning = !meaning }
    }
}

@Composable
private fun TopLine(s: AzkarReadState, actions: AzkarReadActions) {
    var menu by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var guide by remember { mutableStateOf(false) }
    val item = s.dhikr[s.index].item
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        WaTopAction(WaIcons.Close, "إغلاق", onClick = actions.onClose)
        Text(
            s.title + " · " + WaDates.formatNumber(s.index + 1L) + " من " + WaDates.formatNumber(s.dhikr.size.toLong()),
            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary, textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).testTag("dhikr_place"),
        )
        WaTopAction(WaIcons.Share, TextSharing.SHARE, Modifier.testTag("share_text")) {
            s.dhikr[s.index].let { d -> context.startActivity(TextSharing.chooser(ShareText.dhikr(d.item, s.title, d.benefit, d.ayat))) }
        }
        Box {
            WaTopAction(WaIcons.More, "خيارات", Modifier.testTag("dhikr_menu")) { menu = true }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = WaTheme.colors.card) {
                @Composable
                fun option(text: String, action: () -> Unit) = DropdownMenuItem(
                    text = { Text(text, style = MaterialTheme.typography.bodyLarge) }, onClick = { menu = false; action() },
                )
                if (!s.finished) option("الذكر التالي", actions.onNext)
                if (s.index > 0) option("الذكر السابق", actions.onPrevious)
                option("حجم الخط", actions.onSize)
                item.ref?.let { ref -> option(if (ref in s.favorites) "إزالة من المفضلة" else "إضافة إلى المفضلة") { actions.onFavorite(ref) } }
                option("نسخ") { TextSharing.copy(context, ShareText.dhikr(item, s.title, s.dhikr[s.index].benefit, s.dhikr[s.index].ayat)) }
                if (s.guide != null) option("متى يُقال، ومعناه") { guide = true }
                if (s.count > 0) option("تصفير هذا الذكر", actions.onResetItem)
                option("ابدأ العدّ من جديد") { asking = true }
            }
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            containerColor = WaTheme.colors.card,
            title = { Text("ابدأ العدّ من جديد؟", style = MaterialTheme.typography.titleLarge) },
            text = { Text("يعود عدّاد هذا الباب اليوم إلى الصفر.", style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { TextButton(onClick = { asking = false; actions.onReset() }) { Text("ابدأ من جديد") } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("إلغاء") } },
        )
    }
    if (guide) {
        AlertDialog(
            onDismissRequest = { guide = false },
            containerColor = WaTheme.colors.card,
            title = { Text(s.title, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    s.occasion?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary) }
                    Text(s.guide.orEmpty(), style = WaReadingStyle)
                    Text("شرح تربوي للباب، وليس من نص الكتاب ولا حديثًا" + (s.guideSource?.let { " — " + WaDates.textDigits(it) } ?: "") + ".", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                }
            },
            confirmButton = { TextButton(onClick = { guide = false }) { Text("إغلاق") } },
            dismissButton = {
                TextButton(
                    onClick = {
                        val origin = "شرح تربوي للباب، وليس من نص الكتاب ولا حديثًا" + (s.guideSource?.let { " — $it" } ?: "")
                        context.startActivity(TextSharing.chooser(ShareText.of("المعنى والفائدة", s.guide.orEmpty(), listOf(origin))))
                    },
                ) { Text(TextSharing.SHARE) }
            },
        )
    }
}

@Composable
private fun DhikrText(d: ReadyDhikr, scale: Float) {
    // 34 sp for a short dhikr, less for a long one.
    val size = AdhkarReading.size(d.length) * 0.9f * scale
    d.parts.forEach { part ->
        when (part) {
            is DhikrPart.Words -> Text(part.text, style = WaDhikrStyle.copy(fontSize = size.sp), color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().testTag("dhikr_text"))
            is DhikrPart.Ayat -> part.rows.forEach { (number, text) ->
                WaAyah(text, number, Modifier.fillMaxWidth(), WaQuranReadingStyle.copy(fontSize = (size + 1).sp), textAlign = TextAlign.Center)
            }
        }
    }
}

/** The virtue with its source when it is known; the place in the book always; the simple meaning on request. */
@Composable
private fun About(d: ReadyDhikr, openMeaning: Boolean) {
    d.benefit?.let { b ->
        WaCard(label = "فضله") {
            WaReadingText(b.benefitAr, Modifier.fillMaxWidth().padding(top = 3.dp), style = WaNaskhSmallStyle)
            Text(
                b.collectionAr.orEmpty() + "، رقم " + WaDates.digits(b.hadithNumber.orEmpty()), style = MaterialTheme.typography.labelSmall,
                color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = 3.dp).testTag("dhikr_source"),
            )
        }
    }
    val ref = d.item.ref ?: return
    d.meaning?.takeIf { openMeaning }?.let { meaning ->
        WaCard(label = AzkarProvenance.MEANING_LABEL) {
            Text(meaning, style = WaReadingStyle, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 3.dp))
            WaHint(AzkarProvenance.MEANING_NOTE, Modifier.padding(top = 4.dp))
        }
    }
    // A dhikr whose grade was not checked says so.
    val status = if (d.benefit == null) " — " + WaDates.textDigits(AzkarProvenance.pendingLabel(d.item.text, d.ayat.map { it.replace("-", "–") })) else ""
    WaHint("حصن المسلم، الذكر رقم " + WaDates.formatNumber(ref.toLong()) + status, Modifier.fillMaxWidth().padding(horizontal = 4.dp), textAlign = TextAlign.Center)
}

/** The bar below: the last tap taken back, the small counter, and the meaning. [meaning] is null when there is none. */
@Composable
private fun Counter(s: AzkarReadState, actions: AzkarReadActions, meaning: Boolean?, onMeaning: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).navigationBarsPadding().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        val left = "${WaDates.formatNumber(s.count.toLong())} من ${WaDates.formatNumber(s.target.toLong())}"
        Row(
            Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = actions.onTap).heightIn(min = 48.dp).testTag("dhikr_ring").semantics(mergeDescendants = true) {
                contentDescription = "عُدّ مرة. $left"
                role = Role.Button
                liveRegion = LiveRegionMode.Polite
                customActions = listOfNotNull(
                    CustomAccessibilityAction("الذكر التالي") { actions.onNext(); true },
                    if (s.index > 0) CustomAccessibilityAction("الذكر السابق") { actions.onPrevious(); true } else null,
                )
            },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WaRing(s.count.toFloat() / s.target, size = 34.dp, line = 4.dp)
            LimitedTextSize(1.4f) {
                Text(WaDates.formatNumber(s.count.toLong()), style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary, modifier = Modifier.testTag("dhikr_count"))
                Text("من " + WaDates.formatNumber(s.target.toLong()), style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
            }
        }
        if (s.lastTap != null) {
            IconButton(onClick = actions.onUndo, modifier = Modifier.align(Alignment.CenterStart).testTag("undo_tap")) {
                Icon(WaIcons.Undo, contentDescription = "تراجع عن آخر ضغطة", tint = WaTheme.colors.textSecondary)
            }
        }
        if (meaning != null) WaTextAction(if (meaning) "إخفاء" else "المعنى", onMeaning, Modifier.align(Alignment.CenterEnd).testTag("dhikr_meaning"))
    }
}

/** The end of the section: no score, only what may be read next. */
@Composable
private fun Finished(s: AzkarReadState, actions: AzkarReadActions, modifier: Modifier) {
    val all = s.done == s.dhikr.size
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(WaTheme.spacing.screenGutter).testTag("adhkar_finished"),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(WaIcons.CheckCircle, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(16.dp))
        Text(if (all) "أتممت ${s.title}" else "وصلت إلى آخر ${s.title}", style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center)
        WaHint(
            if (all) "تقبّل الله. يبدأ العدّ من جديد غدًا." else "قرأت ${WaDates.formatNumber(s.done.toLong())} من ${WaDates.formatNumber(s.dhikr.size.toLong())}. ترجع إلى الباقي متى شئت اليوم.",
            Modifier.padding(vertical = 10.dp),
        )
        val sleep = actions.onReadSurah
        if (sleep != null) {
            SectionHeader("قراءة قبل النوم", Modifier.padding(top = 12.dp, bottom = 8.dp))
            WaRows {
                WaLinkRow("سورة السجدة") { sleep(32) }
                WaLinkRow("سورة الملك") { sleep(67) }
            }
        }
        val open = actions.onOpenSection
        if (open != null && (s.previousChapter != null || s.nextChapter != null)) {
            WaRows(Modifier.padding(top = 12.dp)) {
                s.nextChapter?.let { c -> WaLinkRow("الباب التالي", about = c.title) { open(c.id) } }
                s.previousChapter?.let { c -> WaLinkRow("الباب السابق", about = c.title) { open(c.id) } }
            }
        }
        WaPrimaryButton("تم", onClick = actions.onClose, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).testTag("adhkar_close"))
        WaTextAction("ارجع إلى الأذكار", actions.onPrevious, Modifier.padding(top = 6.dp))
        if (s.lastTap != null) WaTextAction("تراجع عن آخر ضغطة", actions.onUndo)
    }
}
