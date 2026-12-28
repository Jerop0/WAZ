package com.wadhakkir.feature.ramadan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaCheckRow
import com.wadhakkir.core.designsystem.component.WaChip
import com.wadhakkir.core.designsystem.component.WaConfirmDialog
import com.wadhakkir.core.designsystem.component.WaDatePickerDialog
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLines
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.component.WaTopAction
import com.wadhakkir.core.designsystem.theme.CardShape
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.UnifiedFeed
import com.wadhakkir.feature.fasting.data.FastingGuide
import com.wadhakkir.feature.library.ui.ContentItemCard
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.ramadan.data.RamadanPlanEntity
import com.wadhakkir.feature.ramadan.data.RamadanPrepItemEntity
import com.wadhakkir.feature.ramadan.data.RamadanRepository
import com.wadhakkir.feature.ramadan.domain.RamadanCalendar
import com.wadhakkir.feature.ramadan.domain.RamadanDates
import com.wadhakkir.feature.ramadan.domain.RamadanDay
import com.wadhakkir.feature.ramadan.domain.RamadanDeed
import com.wadhakkir.feature.ramadan.domain.RamadanPhase
import com.wadhakkir.feature.ramadan.domain.RamadanRegion
import com.wadhakkir.feature.ramadan.domain.RamadanSeason
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.today.IntentionPrompt
import com.wadhakkir.feature.today.intentionOf
import com.wadhakkir.feature.today.minuteClock
import com.wadhakkir.feature.today.timesOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RamadanHubState(
    val dates: RamadanDates = RamadanDates(null, emptyList()),
    val region: RamadanRegion? = null,
    val phase: RamadanPhase = RamadanPhase.Unknown,
    val items: List<RamadanPrepItemEntity> = emptyList(),
    val plan: RamadanPlanEntity? = null,
    /** The local day, for the marks of «يومي». */
    val today: Long = 0,
    val deeds: Map<Long, Set<RamadanDeed>> = emptyMap(),
    /** The month that ended a short while ago. */
    val ended: RamadanSeason? = null,
    val nowMinute: Int = 0,
    val times: Map<PrayerName, Int> = emptyMap(),
    val tomorrow: Map<PrayerName, Int> = emptyMap(),
    val use24h: Boolean = false,
    val intention: IntentionPrompt? = null,
    val secrets: Int = 0,
    val rules: Int = 0,
    val loading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
class RamadanHubViewModel(
    private val repo: RamadanRepository,
    content: ContentLibraryRepository,
    prayers: PrayerRepository,
    location: Flow<PrayerLocation>,
    settings: Flow<AppSettings>,
    guide: () -> FastingGuide,
) : ViewModel() {
    private data class Day(val epochDay: Long, val minute: Int)
    private data class Dates(val dates: RamadanDates, val region: RamadanRegion?, val phase: RamadanPhase, val ended: RamadanSeason?)
    private data class Times(val today: Map<PrayerName, Int>, val tomorrow: Map<PrayerName, Int>, val use24h: Boolean)

    private val clock = minuteClock()

    private val season = combine(repo.dates, repo.regionId, clock) { dates, regionId, t ->
        val region = dates.region(regionId)
        val today = region?.let { RamadanCalendar.today(it, t) } ?: LocalDate.now()
        Dates(dates, region, RamadanCalendar.phase(region, today), RamadanCalendar.justEnded(region, today))
    }.distinctUntilChanged()

    private val own = season.flatMapLatest { d ->
        val year = RamadanCalendar.planYear(d.phase)
        if (year == null) flowOf(d to (emptyList<RamadanPrepItemEntity>() to null))
        else combine(repo.items(year), repo.plan(year)) { items, plan -> d to (items to plan) }
    }

    private val localDay: Flow<Long> = com.wadhakkir.feature.today.localDay()

    private val times = localDay.flatMapLatest { d ->
        combine(location, prayers.observeToday(d), prayers.observeToday(d + 1), settings) { l, today, tomorrow, s ->
            if (l.isConfigured) Times(timesOf(today), timesOf(tomorrow), s.use24hTime) else Times(emptyMap(), emptyMap(), s.use24hTime)
        }
    }

    private val intention = localDay.flatMapLatest { intentionOf(content, it) }

    val state: StateFlow<RamadanHubState> = combine(own, times, intention, repo.deeds, clock) { (d, mine), t, i, deeds, now ->
        val local = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        val lessons = guide()
        RamadanHubState(
            dates = d.dates, region = d.region, phase = d.phase, items = mine.first, plan = mine.second, ended = d.ended,
            today = local.toLocalDate().toEpochDay(), nowMinute = local.hour * 60 + local.minute, deeds = deeds,
            times = t.today, tomorrow = t.tomorrow, use24h = t.use24h, intention = i,
            secrets = lessons.secrets.size, rules = lessons.rules.size, loading = false,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RamadanHubState())

    private fun year(): Int? = RamadanCalendar.planYear(state.value.phase)

    fun setRegion(id: String) = repo.setRegion(id)
    fun setDeed(deed: RamadanDeed, done: Boolean) = repo.setDeed(state.value.today, deed, done)
    fun add(title: String, details: String?, target: Long?) { val y = year() ?: return; viewModelScope.launch { repo.addItem(y, title, details, target) } }
    fun update(item: RamadanPrepItemEntity) { viewModelScope.launch { repo.updateItem(item) } }
    fun setDone(item: RamadanPrepItemEntity, done: Boolean) { viewModelScope.launch { repo.setDone(item, done) } }
    fun delete(item: RamadanPrepItemEntity) { viewModelScope.launch { repo.delete(item.id) } }
    fun move(item: RamadanPrepItemEntity, dir: Int) { viewModelScope.launch { repo.move(item.hijriYear, item.id, dir) } }
    fun savePlan(intention: String, notes: String) { val y = year() ?: return; viewModelScope.launch { repo.savePlan(y, intention, notes) } }
}

data class RamadanActions(
    val onSecrets: () -> Unit = {},
    val onRules: () -> Unit = {},
    val onPosts: () -> Unit = {},
    val onMore: () -> Unit = {},
    val onCity: () -> Unit = {},
    val onIntention: (Long) -> Unit = {},
    val onRegion: (String) -> Unit = {},
    val onDeed: (RamadanDeed, Boolean) -> Unit = { _, _ -> },
    val onDone: (RamadanPrepItemEntity, Boolean) -> Unit = { _, _ -> },
    val onAdd: (String, String?, Long?) -> Unit = { _, _, _ -> },
    val onUpdate: (RamadanPrepItemEntity) -> Unit = {},
    val onDelete: (RamadanPrepItemEntity) -> Unit = {},
    val onMove: (RamadanPrepItemEntity, Int) -> Unit = { _, _ -> },
    val onSavePlan: (String, String) -> Unit = { _, _ -> },
)

@Composable
fun RamadanHubScreen(viewModel: RamadanHubViewModel, actions: RamadanActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RamadanHubContent(
        state,
        actions.copy(
            onRegion = viewModel::setRegion, onDeed = viewModel::setDeed, onDone = viewModel::setDone, onAdd = viewModel::add, onUpdate = viewModel::update,
            onDelete = viewModel::delete, onMove = viewModel::move, onSavePlan = viewModel::savePlan,
        ),
    )
}

/**
 * «رمضان»: the days left and the plan before the month, the day and its marks during it, a short closing after it. The plan
 * and the marks are the user's own and stay on the phone; nothing here is a score.
 */
@Composable
fun RamadanHubContent(state: RamadanHubState, actions: RamadanActions = RamadanActions()) {
    val phase = state.phase
    val title = if (phase is RamadanPhase.Active) "اليوم ${WaDates.formatNumber(phase.day.toLong())} من رمضان" else RamadanCalendar.title(phase)
    WaScreen(title = title, actions = { WaTopAction(WaIcons.Menu, "المزيد والإعدادات", Modifier.testTag("open_more"), onClick = actions.onMore) }) { padding ->
        if (state.loading) return@WaScreen
        WaCards(padding, Modifier.testTag("ramadan")) {
            when (phase) {
                is RamadanPhase.Active -> {
                    During(phase, state, actions)
                    Plan(state, actions)
                }
                is RamadanPhase.Preparing -> {
                    state.ended?.let { Closing(it, state) }
                    Before(phase)
                    Plan(state, actions)
                }
                is RamadanPhase.After -> {
                    Closing(phase.season, state)
                    WaHint("يبدأ العدّ لرمضان القادم حين يُنشر موعده. خطتك وملاحظاتك محفوظة هنا.")
                    Plan(state, actions)
                }
                RamadanPhase.Unknown -> WaHint("لا يوجد موعد لرمضان لهذه المنطقة بعد.")
            }
            SectionHeader("تعلّم قبل أن تصوم")
            WaRows {
                WaLinkRow("أسرار الصيام", value = countOf(state.secrets), onClick = actions.onSecrets)
                WaLinkRow("قواعد الصيام", value = countOf(state.rules), onClick = actions.onRules)
                WaLinkRow("منشورات رمضان", onClick = actions.onPosts)
            }
            Place(state, actions)
        }
    }
}

private fun countOf(n: Int): String? = if (n > 0) WaDates.formatNumber(n.toLong()) else null

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Before(phase: RamadanPhase.Preparing) {
    val (number, words) = RamadanDay.left(phase.daysLeft)
    WaCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}.testTag("ramadan_left")) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(number, style = MaterialTheme.typography.displayMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.alignByBaseline())
                    Text(words, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.alignByBaseline())
                }
                Text(
                    WaDates.formatShortDate(phase.season.start.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()) + " · " +
                        if (phase.season.confirmed) "أُعلن رسميًا" else RamadanCalendar.LABEL_EXPECTED,
                    style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                )
            }
            Icon(WaIcons.Crescent, contentDescription = null, tint = WaTheme.colors.sun, modifier = Modifier.size(58.dp))
        }
    }
}

@Composable
private fun During(phase: RamadanPhase.Active, state: RamadanHubState, actions: RamadanActions) {
    val length = phase.season.end?.let { (it.toEpochDay() - phase.season.start.toEpochDay()).toInt() + 1 } ?: 30
    val count = RamadanDay.count(state.nowMinute, state.times, state.tomorrow, lastDay = phase.day >= length)
    WaCard {
        MonthLine(phase.day, length)
        RamadanDay.lastTen(phase.day, RamadanDay.night(phase.day, state.nowMinute, state.times))?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.accent, modifier = Modifier.padding(top = 10.dp).semantics { heading() }.testTag("last_ten"))
        }
        if (state.times.isEmpty()) {
            WaHint("حدّد مدينتك لترى وقت السحور والإفطار.", Modifier.padding(top = 10.dp))
            WaTextAction("حدّد مدينتك", actions.onCity)
        } else {
            if (count != null) {
                Column(Modifier.padding(top = 10.dp).semantics(mergeDescendants = true) {}.testTag("ramadan_count")) {
                    Text(count.labelAr, style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textSecondary)
                    Text(count.words, style = MaterialTheme.typography.headlineLarge, color = if (count.toIftar) WaTheme.colors.accent else WaTheme.colors.textPrimary)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // After Maghrib the suhur that is still ahead is tomorrow's.
                val past = state.nowMinute >= (state.times[PrayerName.MAGHRIB] ?: Int.MAX_VALUE)
                val suhur = if (past) state.tomorrow[PrayerName.FAJR] ?: state.times[PrayerName.FAJR] else state.times[PrayerName.FAJR]
                Time("السحور حتى", suhur, state.use24h, WaTheme.colors.textPrimary, Modifier.weight(1f))
                Time("الإفطار", state.times[PrayerName.MAGHRIB], state.use24h, WaTheme.colors.accent, Modifier.weight(1f))
                Time("العشاء والتراويح", state.times[PrayerName.ISHA], state.use24h, WaTheme.colors.textPrimary, Modifier.weight(1f))
            }
        }
    }
    val marks = state.deeds[state.today].orEmpty()
    WaCard(label = "يومي", aside = ofAll(marks.size, RamadanDeed.entries.size), padding = ListPadding) {
        WaLines {
            RamadanDeed.entries.forEach { d ->
                WaCheckRow(RamadanDay.labelOf(d, phase.day), d in marks, Modifier.testTag("deed_${d.name}")) { actions.onDeed(d, it) }
            }
        }
    }
    state.intention?.let { i ->
        val open = i.itemId
        WaCard(Modifier.clip(CardShape).then(if (open == null) Modifier else Modifier.clickable(onClickLabel = "قراءة المنشور") { actions.onIntention(open) }), label = "نيتك اليوم") {
            Text(i.textAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 4.dp))
            WaHint("تذكير تحريري، ليس قرآنًا ولا حديثًا.", Modifier.padding(top = 4.dp))
        }
    }
}

private val ListPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 4.dp)

private fun ofAll(done: Int, total: Int): String? =
    if (total == 0) null else "${WaDates.formatNumber(done.toLong())} من ${WaDates.formatNumber(total.toLong())}"

/** The days of the month from right to left: the past ones, today, and what is left. */
@Composable
private fun MonthLine(day: Int, length: Int) {
    val past = WaTheme.colors.accent
    val left = WaTheme.colors.border
    val today = WaTheme.colors.sun
    val words = "اليوم ${WaDates.formatNumber(day.toLong())} من ${WaDates.formatNumber(length.toLong())}"
    Canvas(Modifier.fillMaxWidth().height(20.dp).semantics { contentDescription = words }) {
        val step = size.width / length
        for (i in 1..length) {
            val at = Offset(size.width - step * (i - 0.5f), size.height / 2)
            drawCircle(if (i < day) past else if (i == day) today else left, (if (i == day) 6.5f else 3.6f).dp.toPx(), at)
        }
    }
}

@Composable
private fun Time(label: String, minute: Int?, use24h: Boolean, color: Color, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        Text(minute?.let { TaskSchedule.formatClock(it, use24h) } ?: "—", style = MaterialTheme.typography.titleLarge, color = color)
    }
}

/** What the user marked in the month that ended, said as plain facts, and only the lines that were marked at all. */
@Composable
private fun Closing(season: RamadanSeason, state: RamadanHubState) {
    val days = season.start.toEpochDay()..season.lastDay.toEpochDay()
    val done = RamadanDeed.entries.map { d -> d to state.deeds.count { (day, set) -> day in days && d in set } }.filter { it.second > 0 }
    WaCard(Modifier.testTag("ramadan_closing")) {
        Text("انتهى رمضان ${WaDates.formatYear(season.hijriYear)}. تقبّل الله منا ومنك.", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
        if (done.isNotEmpty()) WaHint("ما علّمته في أيامه:", Modifier.padding(top = 8.dp))
        done.forEach { (d, n) -> Text(RamadanDay.closingOf(d) + " " + RamadanDay.inDays(n), style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary) }
    }
}

/** «خطتي»: the steps of this season, its suggestions, and the user's own intention and notes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Plan(state: RamadanHubState, actions: RamadanActions) {
    var editing by remember { mutableStateOf<RamadanPrepItemEntity?>(null) }
    var deleting by remember { mutableStateOf<RamadanPrepItemEntity?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var suggesting by rememberSaveable { mutableStateOf(false) }
    var notes by rememberSaveable { mutableStateOf(false) }

    WaCard(label = "خطتي", aside = ofAll(state.items.count { it.done }, state.items.size), padding = ListPadding) {
        if (state.items.isEmpty()) WaHint("خطوات تكتبها لنفسك، وتبقى على هاتفك وحده.", Modifier.padding(vertical = 6.dp))
        WaLines {
            state.items.forEachIndexed { i, item ->
                val about = listOfNotNull(item.details, item.targetEpochDay?.let { "الموعد: " + WaDates.formatDayShort(it) }).joinToString(" · ").ifEmpty { null }
                WaCheckRow(item.title, item.done, about = about, trailing = { StepMenu(item, i > 0, i < state.items.lastIndex, actions, { editing = item }, { deleting = item }) }) {
                    actions.onDone(item, it)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                WaTextAction("أضف خطوة", { adding = true }, Modifier.testTag("add_step"))
                WaTextAction("اقتراحات", { suggesting = true })
                WaTextAction("نيتي وملاحظاتي", { notes = !notes }, Modifier.testTag("ramadan_notes"))
            }
        }
        if (notes) Notes(state.plan, actions.onSavePlan)
    }

    val now = editing
    if (adding || now != null) {
        StepDialog(now, onDismiss = { adding = false; editing = null }) { title, details, target ->
            if (now != null) actions.onUpdate(now.copy(title = title, details = details, targetEpochDay = target)) else actions.onAdd(title, details, target)
            adding = false
            editing = null
        }
    }
    if (suggesting) {
        val existing = state.items.map { it.title }.toSet()
        SuggestionsDialog(RamadanCalendar.SUGGESTIONS.filter { it !in existing }, onDismiss = { suggesting = false }) { picked ->
            picked.forEach { actions.onAdd(it, null, null) }
            suggesting = false
        }
    }
    deleting?.let { item ->
        WaConfirmDialog(
            "حذف الخطوة", "حذف «${item.title}» من خطتك؟", "حذف", destructive = true,
            onConfirm = { actions.onDelete(item); deleting = null }, onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun StepMenu(item: RamadanPrepItemEntity, canRise: Boolean, canFall: Boolean, actions: RamadanActions, onEdit: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(WaIcons.More, contentDescription = "خيارات: ${item.title}", tint = WaTheme.colors.textSecondary) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun choice(label: String, onClick: () -> Unit) =
                DropdownMenuItem(text = { Text(label, style = MaterialTheme.typography.bodyMedium) }, onClick = { open = false; onClick() })
            choice("تعديل", onEdit)
            if (canRise) choice("إلى أعلى") { actions.onMove(item, -1) }
            if (canFall) choice("إلى أسفل") { actions.onMove(item, 1) }
            choice("حذف", onDelete)
        }
    }
}

@Composable
private fun Notes(plan: RamadanPlanEntity?, onSave: (String, String) -> Unit) {
    var intention by rememberSaveable(plan) { mutableStateOf(plan?.intention.orEmpty()) }
    var notes by rememberSaveable(plan) { mutableStateOf(plan?.notes.orEmpty()) }
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = intention, onValueChange = { intention = it }, label = { Text("نيتي") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظاتي") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        WaSecondaryButton("حفظ", onClick = { onSave(intention.trim(), notes.trim()) })
    }
}

/** Whose announcement the dates follow, and the choice between the regions. */
@Composable
private fun Place(state: RamadanHubState, actions: RamadanActions) {
    val region = state.region ?: return
    val confirmed = when (val p = state.phase) {
        is RamadanPhase.Preparing -> p.season.confirmed
        is RamadanPhase.Active -> p.season.confirmed
        else -> return
    }
    WaHint(
        if (confirmed) "أُعلن الموعد رسميًا من ${region.authorityAr}."
        else "الموعد متوقع، وقد يتغير بحسب إعلان رؤية الهلال الرسمي من ${region.authorityAr}. الحساب الفلكي وحده لا يُثبت بداية الشهر.",
    )
    if (state.dates.regions.size > 1) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.dates.regions.forEach { r -> WaChip(r.nameAr, r.id == region.id) { actions.onRegion(r.id) } }
        }
    }
}

@Composable
private fun StepDialog(initial: RamadanPrepItemEntity?, onDismiss: () -> Unit, onSave: (String, String?, Long?) -> Unit) {
    var title by rememberSaveable { mutableStateOf(initial?.title.orEmpty()) }
    var details by rememberSaveable { mutableStateOf(initial?.details.orEmpty()) }
    var target by rememberSaveable { mutableStateOf(initial?.targetEpochDay) }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        containerColor = WaTheme.colors.card,
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "خطوة جديدة" else "تعديل الخطوة", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("الخطوة") }, singleLine = true)
                OutlinedTextField(value = details, onValueChange = { details = it }, label = { Text("تفاصيل (اختياري)") })
                TextButton(onClick = { picking = true }) { Text(target?.let { "الموعد: " + WaDates.formatDayShort(it) } ?: "حدّد موعدًا (اختياري)") }
                if (target != null) TextButton(onClick = { target = null }) { Text("إزالة الموعد") }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title, details.ifBlank { null }, target) }, enabled = title.isNotBlank()) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
    if (picking) WaDatePickerDialog(initialEpochDay = target, onConfirm = { target = it; picking = false }, onDismiss = { picking = false })
}

@Composable
private fun SuggestionsDialog(options: List<String>, onDismiss: () -> Unit, onAdd: (List<String>) -> Unit) {
    val picked = remember { mutableStateListOf<String>() }
    AlertDialog(
        containerColor = WaTheme.colors.card,
        onDismissRequest = onDismiss,
        title = { Text("اقتراحات للاستعداد", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                WaHint(if (options.isEmpty()) "أضفت كل الاقتراحات." else "أفكار للتخطيط، وليست شروطًا لصحة الصيام.")
                WaLines { options.forEach { o -> WaCheckRow(o, o in picked) { if (it) picked.add(o) else picked.remove(o) } } }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(picked.toList()) }, enabled = picked.isNotEmpty()) { Text("إضافة") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}

/** «منشورات رمضان»: every published post about fasting and Ramadan; they are not among the other posts. */
class RamadanPostsViewModel(content: ContentLibraryRepository) : ViewModel() {
    /** Null until the posts have been read. */
    val posts: StateFlow<List<ContentItemEntity>?> =
        content.itemsByTopicIn(UnifiedFeed.POSTS_FEED, UnifiedFeed.RAMADAN_TOPIC).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun RamadanPostsScreen(viewModel: RamadanPostsViewModel, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val posts by viewModel.posts.collectAsStateWithLifecycle()
    WaScreen(title = "منشورات رمضان", onBack = onBack) { padding ->
        val list = posts ?: return@WaScreen
        LazyColumn(
            Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            if (list.isEmpty()) item(key = "none") { WaHint("لا منشورات عن رمضان الآن.", Modifier.padding(vertical = 16.dp)) }
            items(list, key = { it.id }) { post -> ContentItemCard(post, onClick = { onOpen(post.id) }) }
        }
    }
}
