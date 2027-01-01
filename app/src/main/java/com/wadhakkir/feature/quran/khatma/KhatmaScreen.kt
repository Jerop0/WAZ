package com.wadhakkir.feature.quran.khatma

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaRadioRow
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaSegments
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.component.WaTimePickerDialog
import com.wadhakkir.core.designsystem.component.WaValueRow
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.data.DailyQuranRepository
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import com.wadhakkir.feature.quran.find.NOT_BEGUN
import com.wadhakkir.feature.quran.find.QuranFinder
import com.wadhakkir.feature.quran.find.pagesCount
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.today.localDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class KhatmaScreenState(val plan: KhatmaState = KhatmaState(), val deeds: QuranDeeds = QuranDeeds(), val pagesToday: Int = 0, val lastPage: Int = 1, val use24h: Boolean = false,
    /** Where the khatma goes on, and what was read last anywhere; empty before the first reading. */
    val nextSurah: String = "", val lastSurah: String = "",
)

@OptIn(ExperimentalCoroutinesApi::class)
class KhatmaViewModel(private val khatma: KhatmaRepository, daily: DailyQuranRepository, prefs: AppPrefs, names: Flow<Map<Int, String>>, index: () -> MadinahPageIndex) : ViewModel() {
    private val day = localDay()
    val state: StateFlow<KhatmaScreenState> = combine(khatma.state, khatma.deeds, day.flatMapLatest(daily::observeToday), prefs.settings, names) { plan, deeds, row, s, surahs ->
        KhatmaScreenState(
            plan, deeds, row?.pagesRead ?: 0, index().pageForAyah(s.lastQuranSurah.coerceAtLeast(1), s.lastQuranAyah.coerceAtLeast(1)) ?: 1, s.use24hTime,
            nextSurah = surahs[index().firstAyahOf(plan.nextPage).first].orEmpty(), lastSurah = if (s.lastQuranSurah > 0) surahs[s.lastQuranSurah].orEmpty() else "",
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), KhatmaScreenState())

    init { viewModelScope.launch { day.collect { khatma.startDay(it) } } }

    fun choose(kind: KhatmaKind, days: Int, sittings: Int, fromPage: Int) { viewModelScope.launch { khatma.choose(kind, days, sittings, fromPage, WaDates.todayEpochDay()) } }
    fun goOn() { viewModelScope.launch { khatma.goOn(WaDates.todayEpochDay()) } }
    fun remind(minute: Int?) { viewModelScope.launch { khatma.setReminder(minute) } }
}

private fun n(i: Int) = WaDates.formatNumber(i.toLong())

/** «الختمة»: the part of today, the plan, the one reminder, and what was read. [onDaily] is the page of the user's own daily target. */
@Composable
fun KhatmaScreen(viewModel: KhatmaViewModel, onBack: () -> Unit, /** [inKhatma]: what is read there moves the khatma. */ onRead: (page: Int, inKhatma: Boolean) -> Unit, onDaily: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    KhatmaContent(state, onBack, onRead, onDaily, viewModel::choose, viewModel::goOn, viewModel::remind)
}

@Composable
fun KhatmaContent(
    state: KhatmaScreenState,
    onBack: () -> Unit = {},
    onRead: (Int, Boolean) -> Unit = { _, _ -> },
    onDaily: () -> Unit = {},
    onChoose: (KhatmaKind, Int, Int, Int) -> Unit = { _, _, _, _ -> },
    onGoOn: () -> Unit = {},
    onRemind: (Int?) -> Unit = {},
) {
    val plan = state.plan
    var choosing by rememberSaveable { mutableStateOf(false) }
    var timing by rememberSaveable { mutableStateOf(false) }
    if (choosing) PlanDialog(state, { kind, days, sittings, from -> onChoose(kind, days, sittings, from); choosing = false }) { choosing = false }
    if (timing) WaTimePickerDialog("متى نذكّرك؟", plan.reminderMinute ?: DEFAULT_REMINDER, state.use24h, { onRemind(it); timing = false }) { timing = false }
    WaScreen(title = "الختمة", onBack = onBack) { padding ->
        WaCards(padding, Modifier.testTag("khatma")) {
            val done = (plan.reached - plan.partFrom + 1).coerceIn(0, plan.partPages)
            if (!plan.planned) {
                val begun = plan.reached in 1 until KhatmaPlan.PAGES
                WaCard(label = KhatmaPlan.nameAr(plan.finished), aside = "صفحة ${n(plan.nextPage)} من ${n(KhatmaPlan.PAGES)}") {
                    WaProgressLine(if (begun) plan.reached.toFloat() / KhatmaPlan.PAGES else 0f, Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp))
                    PlaceRow("سورة ${state.nextSurah}", if (begun) "الصفحة ${n(plan.nextPage)}" else "من أول المصحف") {
                        WaPrimaryButton(if (begun) "تابع الختمة" else "ابدأ الختمة", { onRead(plan.nextPage, true) }, Modifier.testTag("khatma_read"))
                    }
                }
                WaHint("الختمة تمشي معك وحدها. لو قرأت سورة أخرى في أي وقت، يبقى مكانك هنا كما هو.")
            } else WaCard(label = "ورد اليوم", aside = if (done == 0) NOT_BEGUN else "${n(done)} من ${pagesCount(plan.partPages)}") {
                    WaProgressLine((plan.reached - plan.partFrom + 1).toFloat() / plan.partPages.coerceAtLeast(1), Modifier.fillMaxWidth().padding(top = 10.dp))
                    Text(
                        if (plan.partDone) "أتممت ورد اليوم" else "من الصفحة ${n(plan.partFrom)} إلى الصفحة ${n(plan.partTo)}",
                        style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 8.dp).testTag("khatma_part"),
                    )
                    val sittings = remember(plan) { KhatmaPlan.sittings(plan) }
                    if (sittings.size > 1) sittings.forEachIndexed { i, r ->
                        WaHint("الجلسة ${n(i + 1)}: " + (if (r.first == r.last) "الصفحة ${n(r.first)}" else "الصفحات ${n(r.first)}–${n(r.last)}") + if (plan.reached >= r.last) " · تمت" else "")
                    }
                    if (plan.partDone) WaSecondaryButton("أكمل", { onGoOn(); onRead(plan.nextPage, true) }, Modifier.padding(top = 10.dp).testTag("khatma_go_on"))
                    else WaPrimaryButton("اقرأ", { onRead(plan.nextPage, true) }, Modifier.padding(top = 10.dp).testTag("khatma_read"))
            }
            if (state.lastSurah.isNotEmpty()) WaCard(label = "آخر ما قرأت", aside = if (state.lastPage == plan.reached || state.lastPage == plan.nextPage) null else "ليس من الختمة") {
                PlaceRow("سورة ${state.lastSurah}", "الصفحة ${n(state.lastPage)}") { WaSecondaryButton("تابع", { onRead(state.lastPage, false) }, Modifier.testTag("khatma_last")) }
            }
            WaRows {
                WaValueRow("الخطة", if (plan.kind == KhatmaKind.DAYS) "في ${WaDates.daysPhrase(plan.days.toLong())}" else plan.kind.labelAr, Modifier.testTag("khatma_plan")) { choosing = true }
                WaSwitchRow("تذكير واحد في اليوم", plan.reminderMinute != null, Modifier.testTag("khatma_reminder"), about = "لا يأتيك إن أتممت وردك.") { on -> if (on) timing = true else onRemind(null) }
                plan.reminderMinute?.let { WaValueRow("وقت التذكير", TaskSchedule.formatTime(it, state.use24h)) { timing = true } }
                WaLinkRow("هدفك اليومي وما سجّلته", onClick = onDaily)
            }
            SectionHeader("إنجازي")
            WaRows {
                Deed("صفحات قرأتها", state.deeds.pages)
                // Someone on the way to the first one has begun.
                Deed("ختمات أتممتها", state.deeds.khatmas, begun = plan.reached > 0)
                Deed("صفحات تحفظها", state.deeds.memorised)
            }
        }
    }
}

@Composable
private fun PlaceRow(title: String, about: String, button: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
            Text(about, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
        }
        button()
    }
}

private const val DEFAULT_REMINDER = 20 * 60

@Composable
private fun Deed(title: String, count: Int, begun: Boolean = count > 0) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        if (count == 0 && !begun) Text(NOT_BEGUN, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        else Text(n(count), style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
    }
}

@Composable
private fun PlanDialog(state: KhatmaScreenState, onChoose: (KhatmaKind, Int, Int, Int) -> Unit, onDismiss: () -> Unit) {
    var kind by rememberSaveable { mutableStateOf(state.plan.kind) }
    var days by rememberSaveable { mutableStateOf(state.plan.days.toString()) }
    var sittings by rememberSaveable { mutableStateOf(state.plan.sittings) }
    var here by rememberSaveable { mutableStateOf(false) }
    val count = QuranFinder.westernDigits(days).toIntOrNull()
    val valid = kind != KhatmaKind.DAYS || count != null && count in KhatmaPlan.DAYS_ALLOWED
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = WaTheme.colors.card,
        title = { Text("خطة القراءة", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KhatmaKind.entries.forEach { k -> WaRadioRow(k.labelAr, k == kind, Modifier.testTag("plan_${k.name}"), about = k.aboutAr) { kind = k } }
                if (kind == KhatmaKind.DAYS) OutlinedTextField(
                    days, { days = it.take(3) }, label = { Text("عدد الأيام، من ٢ إلى ٣٦٥") }, singleLine = true, isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth().testTag("plan_days"),
                )
                if (kind != KhatmaKind.FREE) {
                    WaHint("في كم جلسة تقرأ وردك؟")
                    WaSegments(KhatmaPlan.SITTINGS_ALLOWED.map { WaDates.formatNumber(it.toLong()) }, sittings - 1) { sittings = it + 1 }
                    WaHint("من أين تبدأ؟")
                    WaSegments(listOf("أول المصحف", "الصفحة ${n(state.lastPage)}"), if (here) 1 else 0) { here = it == 1 }
                }
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onChoose(kind, count ?: state.plan.days, sittings, if (here) state.lastPage else 1) }) { Text("ابدأ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}

/** On the page, when the last page of today's part was read: said once and quietly. */
@Composable
fun PartDoneDialog(khatma: Boolean, onGoOn: () -> Unit, onEnough: () -> Unit) {
    AlertDialog(
        onDismissRequest = onEnough, containerColor = WaTheme.colors.card,
        title = { Text(if (khatma) "أتممت الختمة" else "أتممت ورد اليوم", style = MaterialTheme.typography.titleMedium) },
        text = { Text("تقبّل الله منك. مكانك محفوظ.", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary) },
        confirmButton = { TextButton(onClick = onGoOn) { Text("أكمل") } },
        dismissButton = { TextButton(onClick = onEnough) { Text("يكفي اليوم") } },
    )
}
