package com.wadhakkir.feature.ramadan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaDatePickerDialog
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.ramadan.data.RamadanPlanEntity
import com.wadhakkir.feature.ramadan.data.RamadanPrepItemEntity
import com.wadhakkir.feature.ramadan.data.RamadanRepository
import com.wadhakkir.feature.ramadan.domain.RamadanCalendar
import com.wadhakkir.feature.ramadan.domain.RamadanDates
import com.wadhakkir.feature.ramadan.domain.RamadanPhase
import com.wadhakkir.feature.ramadan.domain.RamadanRegion
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.UnifiedFeed
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RamadanHubState(
    val dates: RamadanDates = RamadanDates(null, emptyList()),
    val region: RamadanRegion? = null,
    val phase: RamadanPhase = RamadanPhase.Unknown,
    val items: List<RamadanPrepItemEntity> = emptyList(),
    val plan: RamadanPlanEntity? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class RamadanHubViewModel(private val repo: RamadanRepository, content: com.wadhakkir.feature.content.data.ContentLibraryRepository) : ViewModel() {
    /** Every fasting and Ramadan post lives here, and not among the other posts. */
    val posts: StateFlow<List<ContentItemEntity>> =
        content.itemsByTopicIn(UnifiedFeed.POSTS_FEED, UnifiedFeed.RAMADAN_TOPIC)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Ticks every minute and on resume, so the day count turns over at local midnight. */
    private val now = MutableStateFlow(System.currentTimeMillis())

    init {
        viewModelScope.launch {
            while (true) {
                delay(60_000)
                now.value = System.currentTimeMillis()
            }
        }
    }

    fun onResume() { now.value = System.currentTimeMillis() }

    val state: StateFlow<RamadanHubState> = combine(repo.dates, repo.regionId, now) { dates, regionId, t ->
        val region = dates.region(regionId)
        Triple(dates, region, RamadanCalendar.phase(region, region?.let { RamadanCalendar.today(it, t) } ?: java.time.LocalDate.now()))
    }.flatMapLatest { (dates, region, phase) ->
        val year = RamadanCalendar.planYear(phase)
        if (year == null) flowOf(RamadanHubState(dates, region, phase))
        else combine(repo.items(year), repo.plan(year)) { items, plan -> RamadanHubState(dates, region, phase, items, plan) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RamadanHubState())

    private fun year(): Int? = RamadanCalendar.planYear(state.value.phase)

    fun setRegion(id: String) = repo.setRegion(id)
    fun add(title: String, details: String?, target: Long?) { val y = year() ?: return; viewModelScope.launch { repo.addItem(y, title, details, target) } }
    fun update(item: RamadanPrepItemEntity) { viewModelScope.launch { repo.updateItem(item) } }
    fun setDone(item: RamadanPrepItemEntity, done: Boolean) { viewModelScope.launch { repo.setDone(item, done) } }
    fun delete(item: RamadanPrepItemEntity) { viewModelScope.launch { repo.delete(item.id) } }
    fun move(item: RamadanPrepItemEntity, dir: Int) { viewModelScope.launch { repo.move(item.hijriYear, item.id, dir) } }
    fun savePlan(intention: String, notes: String) { val y = year() ?: return; viewModelScope.launch { repo.savePlan(y, intention, notes) } }
}

/** «2 يومان», «5 أيام», «62 يومًا» with Arabic digits. */
fun daysLabel(n: Int): String = when {
    n == 1 -> "يوم واحد"
    n == 2 -> "يومان"
    n in 3..10 -> WaDates.formatNumber(n.toLong()) + " أيام"
    else -> WaDates.formatNumber(n.toLong()) + " يومًا"
}

/**
 * The seasonal hub: «الاستعداد لرمضان» before the month (countdown + «ماذا أعددت لرمضان؟»), «رمضان»
 * during it (today's day and the user's own plan). The plan is private, kept on the device, and is a
 * personal plan — never a score of anyone's worship.
 */
@Composable
fun RamadanHubScreen(
    viewModel: RamadanHubViewModel,
    onOpenQuran: () -> Unit,
    onOpenAdhkar: () -> Unit,
    onOpenPrayer: () -> Unit,
    onOpenPosts: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenPost: (Long) -> Unit,
    onOpenFasting: () -> Unit,
) {
    val posts by viewModel.posts.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    var editing by remember { mutableStateOf<RamadanPrepItemEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    var suggesting by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<RamadanPrepItemEntity?>(null) }
    val phase = state.phase

    WaScreen(
        title = RamadanCalendar.title(phase),
        actions = { IconButton(onClick = onOpenMore) { Icon(Icons.Outlined.GridView, contentDescription = "المزيد") } },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            if (state.dates.regions.size > 1) {
                item(key = "regions") {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
                        state.dates.regions.forEach { r ->
                            FilterChip(selected = r.id == state.region?.id, onClick = { viewModel.setRegion(r.id) }, label = { Text(r.nameAr) })
                        }
                    }
                }
            }
            item(key = "status") {
                when (phase) {
                    is RamadanPhase.Preparing -> CountdownCard(phase, state.region)
                    is RamadanPhase.Active -> ActiveCard(phase, state.items, onOpenQuran, onOpenAdhkar, onOpenPrayer, onOpenPosts, state.region)
                    is RamadanPhase.After -> WaCard {
                        Text("انتهى رمضان ${WaDates.formatNumber(phase.season.hijriYear.toLong())}هـ.", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "سيظهر العدّ التنازلي لرمضان القادم عند نشر موعده المتوقع. ما أعددته محفوظ أدناه.",
                            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                        )
                    }
                    RamadanPhase.Unknown -> WaCard {
                        Text("لا يوجد موعد لرمضان لهذه المنطقة بعد.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item(key = "guide") {
                WaCard {
                    Text("تعلّم قبل أن تصوم", style = MaterialTheme.typography.titleLarge)
                    Text("معاني الصيام التي تعيشها، وما تحتاج أن تعرفه من أحكامه مع الدليل.",
                        style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                        WaPrimaryButton(text = "أسرار الصيام", onClick = onOpenFasting)
                        WaSecondaryButton(text = "قواعد الصيام", onClick = onOpenFasting)
                    }
                }
            }
            if (posts.isNotEmpty()) {
                item(key = "posts_title") { Text("منشورات الاستعداد لرمضان", style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary) }
                items(posts, key = { "post-" + it.id }) { post ->
                    com.wadhakkir.feature.library.ui.ContentItemCard(post, onClick = { onOpenPost(post.id) })
                }
            }
            if (phase is RamadanPhase.Preparing) {
                item(key = "fasting") {
                    WaCard {
                        Text("تدرّب على الصيام", style = MaterialTheme.typography.titleLarge)
                        Text("اختر ما يناسبك من الاثنين والخميس أو الأيام البيض (١٣ و١٤ و١٥ هجريًا)، وتحقّق من تقويم بلدك. تجنّب العيدين وأيام التشريق.", style = MaterialTheme.typography.bodyLarge)
                        Text("الصوم وقاية. جرّب أن تترك الكذب والخصام كما تترك الطعام والشراب، وإذا استفزّك أحد فتذكّر أنك صائم.", style = MaterialTheme.typography.bodyLarge)
                        Text("البخاري ١٩٠٣ و١٩٠٤ · الترمذي ٧٤٥ و٧٦١", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (RamadanCalendar.planYear(phase) != null) {
                item(key = "prep_header") {
                    Column {
                        Text("ماذا أعددت لرمضان؟", style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
                        val done = state.items.count { it.done }
                        if (state.items.isNotEmpty()) {
                            Text(
                                "${WaDates.formatNumber(done.toLong())} من ${WaDates.formatNumber(state.items.size.toLong())} خطوات أعددتها",
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            "خطة شخصية اختيارية تُحفظ على جهازك فقط. الاقتراحات أفكار للتخطيط، وليست شروطًا لصحة الصيام.",
                            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                        )
                        Spacer(Modifier.height(WaTheme.spacing.sm))
                        Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                            WaPrimaryButton(text = "إضافة خطوة", onClick = { adding = true })
                            WaSecondaryButton(text = "اقتراحات", onClick = { suggesting = true })
                        }
                    }
                }
                items(state.items, key = { it.id }) { item ->
                    PrepItemRow(
                        item = item,
                        first = item == state.items.first(), last = item == state.items.last(),
                        onDone = { viewModel.setDone(item, it) },
                        onEdit = { editing = item },
                        onDelete = { deleting = item },
                        onMove = { viewModel.move(item, it) },
                    )
                }
                item(key = "plan") { PlanCard(state.plan, viewModel::savePlan) }
            }
        }
    }

    if (adding || editing != null) {
        ItemDialog(
            initial = editing,
            onDismiss = { adding = false; editing = null },
            onSave = { title, details, target ->
                val e = editing
                if (e != null) viewModel.update(e.copy(title = title, details = details, targetEpochDay = target)) else viewModel.add(title, details, target)
                adding = false; editing = null
            },
        )
    }
    if (suggesting) {
        val existing = state.items.map { it.title }.toSet()
        SuggestionsDialog(
            options = RamadanCalendar.SUGGESTIONS.filter { it !in existing },
            onDismiss = { suggesting = false },
            onAdd = { picked -> picked.forEach { viewModel.add(it, null, null) }; suggesting = false },
        )
    }
    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("حذف الخطوة") },
            text = { Text("حذف «${item.title}» من خطتك؟") },
            confirmButton = { TextButton(onClick = { viewModel.delete(item); deleting = null }) { Text("حذف") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("إلغاء") } },
        )
    }
}

@Composable
private fun AuthorityNote(region: RamadanRegion?, confirmed: Boolean) {
    val authority = region?.authorityAr ?: "الجهة الرسمية في بلدك"
    Text(
        if (confirmed) "أُعلن الموعد رسميًا من $authority."
        else "الموعد متوقع، وقد يتغير بحسب إعلان رؤية الهلال الرسمي من $authority. الحساب الفلكي وحده لا يُثبت بداية الشهر.",
        style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
    )
}

@Composable
private fun CountdownCard(phase: RamadanPhase.Preparing, region: RamadanRegion?) {
    WaCard {
        AssistChip(onClick = {}, label = { Text(if (phase.season.confirmed) RamadanCalendar.LABEL_CONFIRMED else RamadanCalendar.LABEL_EXPECTED) })
        Text(
            "باقٍ " + daysLabel(phase.daysLeft),
            style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "على أول أيام رمضان ${WaDates.formatNumber(phase.season.hijriYear.toLong())}هـ: " + WaDates.formatDayFull(phase.season.start.toEpochDay()),
            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "١ رمضان ${WaDates.formatNumber(phase.season.hijriYear.toLong())}هـ" + (region?.let { " · ${it.nameAr}" } ?: ""),
            style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(WaTheme.spacing.sm))
        AuthorityNote(region, phase.season.confirmed)
    }
}

@Composable
private fun ActiveCard(
    phase: RamadanPhase.Active,
    items: List<RamadanPrepItemEntity>,
    onOpenQuran: () -> Unit,
    onOpenAdhkar: () -> Unit,
    onOpenPrayer: () -> Unit,
    onOpenPosts: () -> Unit,
    region: RamadanRegion?,
) {
    WaCard {
        Text(
            "اليوم ${WaDates.formatNumber(phase.day.toLong())} من رمضان ${WaDates.formatNumber(phase.season.hijriYear.toLong())}هـ",
            style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary,
        )
        Text(WaDates.formatDayFull(phase.season.start.plusDays((phase.day - 1).toLong()).toEpochDay()), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
            AssistChip(onClick = onOpenQuran, label = { Text("القرآن") })
            AssistChip(onClick = onOpenAdhkar, label = { Text("الأذكار") })
            AssistChip(onClick = onOpenPrayer, label = { Text("الصلاة") })
            AssistChip(onClick = onOpenPosts, label = { Text("المنشورات") })
        }
        val open = items.filter { !it.done }.take(5)
        if (open.isNotEmpty()) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            Text("خطتي اليوم", style = MaterialTheme.typography.titleSmall)
            open.forEach { Text("• ${it.title}", style = MaterialTheme.typography.bodyMedium) }
        }
        Spacer(Modifier.height(WaTheme.spacing.sm))
        AuthorityNote(region, phase.season.confirmed)
    }
}

@Composable
private fun PrepItemRow(
    item: RamadanPrepItemEntity,
    first: Boolean,
    last: Boolean,
    onDone: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
) {
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = item.done, onCheckedChange = onDone)
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.bodyLarge, color = if (item.done) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary)
                item.details?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary) }
                item.targetEpochDay?.let { Text("الموعد: " + WaDates.formatDayShort(it), style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.accent) }
            }
            IconButton(onClick = { onMove(-1) }, enabled = !first) { Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "تحريك لأعلى") }
            IconButton(onClick = { onMove(1) }, enabled = !last) { Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "تحريك لأسفل") }
            IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = "تعديل") }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = "حذف") }
        }
    }
}

@Composable
private fun PlanCard(plan: RamadanPlanEntity?, onSave: (String, String) -> Unit) {
    var intention by remember(plan) { mutableStateOf(plan?.intention.orEmpty()) }
    var notes by remember(plan) { mutableStateOf(plan?.notes.orEmpty()) }
    WaCard {
        Text("نيتي وخطتي لرمضان", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(value = intention, onValueChange = { intention = it }, label = { Text("نيتي") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظاتي") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(WaTheme.spacing.xs))
        WaSecondaryButton(text = "حفظ", onClick = { onSave(intention.trim(), notes.trim()) })
    }
}

@Composable
private fun ItemDialog(initial: RamadanPrepItemEntity?, onDismiss: () -> Unit, onSave: (String, String?, Long?) -> Unit) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var details by remember { mutableStateOf(initial?.details.orEmpty()) }
    var target by remember { mutableStateOf(initial?.targetEpochDay) }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "خطوة جديدة" else "تعديل الخطوة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("الخطوة") }, singleLine = true)
                OutlinedTextField(value = details, onValueChange = { details = it }, label = { Text("تفاصيل (اختياري)") })
                TextButton(onClick = { picking = true }) {
                    Text(target?.let { "الموعد: " + WaDates.formatDayShort(it) } ?: "تحديد موعد (اختياري)")
                }
                if (target != null) TextButton(onClick = { target = null }) { Text("إزالة الموعد") }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title, details.ifBlank { null }, target) }, enabled = title.isNotBlank()) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
    if (picking) {
        WaDatePickerDialog(initialEpochDay = target, onConfirm = { target = it; picking = false }, onDismiss = { picking = false })
    }
}

@Composable
private fun SuggestionsDialog(options: List<String>, onDismiss: () -> Unit, onAdd: (List<String>) -> Unit) {
    val picked = remember { mutableStateListOf<String>() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اقتراحات للاستعداد") },
        text = {
            Column {
                if (options.isEmpty()) Text("أضفت كل الاقتراحات.")
                options.forEach { o ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                        if (o in picked) picked.remove(o) else picked.add(o)
                    }) {
                        Checkbox(checked = o in picked, onCheckedChange = { if (it) picked.add(o) else picked.remove(o) })
                        Text(o, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(picked.toList()) }, enabled = picked.isNotEmpty()) { Text("إضافة") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}
