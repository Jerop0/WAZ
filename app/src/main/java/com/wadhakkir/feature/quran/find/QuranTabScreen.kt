package com.wadhakkir.feature.quran.find

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.Flow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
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
import com.wadhakkir.core.designsystem.component.LimitedTextSize
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaScreen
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
import com.wadhakkir.feature.quran.data.QuranSurahEntity
import com.wadhakkir.feature.quran.data.QuranTextRepository
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.quran.khatma.KhatmaRepository
import com.wadhakkir.feature.quran.khatma.KhatmaState
import com.wadhakkir.feature.quran.ui.JUZ_STARTS
import com.wadhakkir.feature.quran.ui.QuranTextSizeDialog
import com.wadhakkir.feature.quran.ui.ayatCount
import com.wadhakkir.feature.today.localDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Browse(val labelAr: String) { SURAHS("السور"), JUZ("الأجزاء"), PAGES("الصفحات") }

data class QuranTabState(
    val ready: Boolean = false,
    val surahs: List<QuranSurahEntity> = emptyList(),
    val lastSurah: Int = 0,
    val lastAyah: Int = 0,
    val textSize: Int = QURAN_TEXT_DEFAULT,
    val sample: String = "",
    val khatma: KhatmaState = KhatmaState(),
    val today: DailyQuranEntity? = null,
    val quarters: List<Quarter> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class QuranTabViewModel(
    repo: QuranTextRepository,
    daily: DailyQuranRepository,
    private val khatma: KhatmaRepository,
    private val prefs: AppPrefs,
    private val index: () -> MadinahPageIndex,
    quran: suspend () -> List<List<String>>,
) : ViewModel() {
    private val quarters: Flow<List<Quarter>> = flow { emit(emptyList()); emit(withContext(Dispatchers.Default) { QuranQuarters.of(quran()) }) }
    private val first = repo.byRef(listOf("1:1")).map { it.firstOrNull()?.textAr.orEmpty() }
    private val day = localDay()

    val state: StateFlow<QuranTabState> = combine(
        combine(repo.surahs(), repo.isReady(), first, ::Triple), prefs.settings, khatma.state, day.flatMapLatest(daily::observeToday), quarters,
    ) { (surahs, ready, sample), s, plan, today, q ->
        QuranTabState(ready && surahs.isNotEmpty(), surahs, s.lastQuranSurah, s.lastQuranAyah, s.quranTextSize, sample, plan, today, q)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuranTabState())

    var pageIndex: MadinahPageIndex? by mutableStateOf(null)
        private set

    init {
        viewModelScope.launch { pageIndex = withContext(Dispatchers.Default) { index() } }
        viewModelScope.launch { day.collect { khatma.startDay(it) } }
    }

    fun setTextSize(size: Int) { viewModelScope.launch { prefs.setQuranTextSize(size) } }
}

data class QuranTabActions(
    /** Opens the Mushaf at the page of this ayah. */
    val onOpenAt: (surah: Int, ayah: Int) -> Unit = { _, _ -> },
    val onOpenPage: (Int) -> Unit = {},
    val onKhatma: () -> Unit = {},
    /** «ورد القرآن»: the daily target, and what was read today. */
    val onWird: () -> Unit = {},
    val onMemorise: () -> Unit = {},
    val onMarks: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onSettings: () -> Unit = {},
    /** Null until the voices are there: then neither the tile nor the round buttons are drawn. */
    val onListen: (() -> Unit)? = null,
    val onListenSurah: ((Int) -> Unit)? = null,
)

@Composable
fun QuranTabScreen(viewModel: QuranTabViewModel, actions: QuranTabActions, onBack: (() -> Unit)? = null) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    QuranTabContent(state, viewModel.pageIndex, actions, viewModel::setTextSize, onBack)
}

/** «القرآن»: today's reading, the four doors, and the index with its أحزاب and أرباع (picture 9). */
@Composable
fun QuranTabContent(state: QuranTabState, index: MadinahPageIndex?, actions: QuranTabActions = QuranTabActions(), onTextSize: (Int) -> Unit = {}, onBack: (() -> Unit)? = null) {
    var mode by rememberSaveable { mutableStateOf(Browse.SURAHS) }
    var openJuz by rememberSaveable { mutableStateOf(0) }
    var sizing by rememberSaveable { mutableStateOf(false) }
    if (sizing) QuranTextSizeDialog(state.textSize, state.sample, onTextSize) { sizing = false }
    WaScreen(
        title = "القرآن", onBack = onBack,
        actions = {
            WaTopAction(WaIcons.Search, "ابحث في القرآن", Modifier.testTag("quran_search"), onClick = actions.onSearch)
            WaTopAction(WaIcons.TextSize, "حجم الخط", Modifier.testTag("quran_text_size")) { sizing = true }
            WaTopAction(WaIcons.Gear, "الإعدادات", Modifier.testTag("open_settings"), onClick = actions.onSettings)
        },
    ) { padding ->
        if (!state.ready) {
            WaEmptyState(
                icon = WaIcons.Quran, title = "جارٍ تجهيز نص المصحف", modifier = Modifier.padding(padding),
                body = "يُجهَّز النص الكامل من ملفات التطبيق عند أول تشغيل، ثم يعمل دون إنترنت.",
            )
            return@WaScreen
        }
        fun name(surah: Int) = state.surahs.firstOrNull { it.number == surah }?.nameAr.orEmpty()
        fun number(n: Int) = WaDates.formatNumber(n.toLong())
        val gutter = Modifier.padding(horizontal = WaTheme.spacing.screenGutter)
        LazyColumn(Modifier.fillMaxSize().padding(padding).testTag("quran_home"), contentPadding = PaddingValues(top = 2.dp, bottom = WaTheme.spacing.lg)) {
            item(key = "continue") { Continue(state, index, ::name, actions, gutter) }
            item(key = "tiles") {
                Row(gutter.fillMaxWidth().padding(top = WaTheme.spacing.cards).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    val tile = Modifier.weight(1f).fillMaxHeight()
                    LimitedTextSize(1.3f) {
                        WaSmallTile("الورد", WaIcons.CheckCircle, tile.testTag("quran_wird"), actions.onWird)
                        WaSmallTile("الختمة", WaIcons.Clock, tile.testTag("quran_khatma"), actions.onKhatma)
                        actions.onListen?.let { WaSmallTile("الاستماع", WaIcons.Sound, tile.testTag("quran_listen"), it) }
                        WaSmallTile("الحفظ", WaIcons.Heart, tile.testTag("quran_memorise"), actions.onMemorise)
                        WaSmallTile("علاماتي", WaIcons.Bookmark, tile.testTag("quran_bookmarks"), actions.onMarks)
                    }
                }
            }
            item(key = "mode") {
                val modes = Browse.entries.filter { it != Browse.PAGES || index != null }
                WaTabs(modes.map { it.labelAr }, modes.indexOf(mode).coerceAtLeast(0), gutter.padding(top = 10.dp, bottom = 8.dp)) { mode = modes[it] }
            }
            when (mode) {
                Browse.SURAHS -> itemsIndexed(state.surahs, key = { _, s -> "s${s.number}" }) { i, s ->
                    Line(
                        i == 0, i == state.surahs.lastIndex, s.number, s.nameAr,
                        listOfNotNull(s.revelationPlaceAr, ayatCount(s.ayahCount), index?.let { "الصفحة ${number(it.pageForSura(s.number))}" }).joinToString(" · "),
                        gutter.testTag("surah_${s.number}"), listen = actions.onListenSurah?.let { play -> { play(s.number) } }, listenTo = "سورة ${s.nameAr}",
                    ) { actions.onOpenAt(s.number, 1) }
                }
                Browse.JUZ -> JUZ_STARTS.forEachIndexed { i, (surah, ayah) ->
                    val open = openJuz == i + 1
                    item(key = "j$i") {
                        Line(
                            i == 0, i == JUZ_STARTS.lastIndex && !open, i + 1, "الجزء ${number(i + 1)}", "يبدأ من سورة ${name(surah)}، الآية ${number(ayah)}", gutter,
                            onClickLabel = if (open) "إخفاء الأحزاب" else "عرض الأحزاب والأرباع",
                        ) { openJuz = if (open) 0 else i + 1 }
                    }
                    if (open) {
                        val quarters = state.quarters.filter { it.juz == i + 1 }
                        items(quarters, key = { "q${it.number}" }) { q ->
                            Line(
                                false, i == JUZ_STARTS.lastIndex && q == quarters.last(), null,
                                if (q.part == 0) "الحزب ${number(q.hizb)}" else q.labelAr,
                                listOfNotNull("سورة ${name(q.surah)}، الآية ${number(q.ayah)}", index?.pageForAyah(q.surah, q.ayah)?.let { "الصفحة ${number(it)}" }).joinToString(" · "),
                                gutter, inset = true,
                            ) { actions.onOpenAt(q.surah, q.ayah) }
                        }
                    }
                }
                Browse.PAGES -> if (index != null) items(index.pageCount, key = { "p$it" }) { i ->
                    val (surah, ayah) = index.firstAyahOf(i + 1)
                    Line(
                        i == 0, i == index.pageCount - 1, null, "الصفحة ${number(i + 1)}",
                        "سورة ${name(surah)}، من الآية ${number(ayah)} · الجزء ${number(index.juzForPage(i + 1))}", gutter,
                    ) { actions.onOpenPage(i + 1) }
                }
            }
        }
    }
}

@Composable
private fun Continue(state: QuranTabState, index: MadinahPageIndex?, name: (Int) -> String, actions: QuranTabActions, modifier: Modifier) {
    val plan = state.khatma
    val today = state.today
    val pages = (today?.targetPages ?: 0) > 0
    val target = (if (pages) today?.targetPages else today?.targetAyahs) ?: 0
    val read = (if (pages) today?.pagesRead else today?.ayahsRead) ?: 0
    // A plan goes on from its own next page; free reading, from where the user stopped.
    val (surah, ayah) = if (plan.planned && index != null) index.firstAyahOf(plan.nextPage) else state.lastSurah.coerceAtLeast(1) to state.lastAyah.coerceAtLeast(1)
    WaCard(
        modifier.testTag("quran_continue"), label = if (state.lastSurah == 0 && plan.reached == 0) "ابدأ القراءة" else "تابع القراءة",
        aside = if (target == 0) null else if (read == 0) NOT_BEGUN else WaDates.formatNumber(read.toLong()) + " من " + if (pages) pagesCount(target) else ayatCount(target),
    ) {
        if (target > 0) WaProgressLine(read.toFloat() / target, Modifier.fillMaxWidth().padding(top = 10.dp))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("سورة ${name(surah)}", style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
                Text(
                    listOfNotNull("الآية ${WaDates.formatNumber(ayah.toLong())}", index?.pageForAyah(surah, ayah)?.let { "الصفحة ${WaDates.formatNumber(it.toLong())}" }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                )
            }
            WaPrimaryButton("اقرأ", modifier = Modifier.testTag("quran_read"), onClick = { if (plan.planned) actions.onOpenPage(plan.nextPage) else actions.onOpenAt(surah, ayah) })
        }
        if (plan.partDone) WaHint("أتممت ورد اليوم.", Modifier.padding(top = 4.dp))
    }
}

/** In place of «٠ من ٤»: nothing was read or counted yet. */
internal const val NOT_BEGUN = "لم تبدأ بعد"

/** «صفحة واحدة», «صفحتين», «٤ صفحات», «٢٠ صفحة», as they stand after «من» and after a verb. */
internal fun pagesCount(n: Int): String = when {
    n == 1 -> "صفحة واحدة"
    n == 2 -> "صفحتين"
    else -> WaDates.formatNumber(n.toLong()) + if (n % 100 in 3..10) " صفحات" else " صفحة"
}

@Composable
private fun Line(
    first: Boolean, last: Boolean, number: Int?, title: String, about: String, modifier: Modifier, inset: Boolean = false,
    listen: (() -> Unit)? = null, listenTo: String = "", onClickLabel: String? = null, onClick: () -> Unit,
) {
    Row(modifier.fillMaxWidth().waCardPart(first, last), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = onClickLabel, onClick = onClick).heightIn(min = 58.dp).padding(start = if (inset) 47.dp else 0.dp),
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
        if (listen != null) {
            IconButton(onClick = listen) {
                Box(Modifier.size(40.dp).background(WaTheme.colors.soft, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(WaIcons.Play, contentDescription = "استمع إلى $listenTo", tint = WaTheme.colors.accent, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
