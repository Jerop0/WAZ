package com.wadhakkir.feature.azkar.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Brightness3
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaTimePickerDialog
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.azkar.data.AdhkarProgressPrefs
import com.wadhakkir.feature.azkar.data.AdhkarReminderPrefs
import com.wadhakkir.feature.azkar.data.AdhkarReminderScheduler
import com.wadhakkir.feature.azkar.data.AdhkarReminderSettings
import com.wadhakkir.feature.azkar.data.AzkarItem
import com.wadhakkir.feature.azkar.data.AzkarProvenance
import com.wadhakkir.feature.azkar.data.AzkarRepository
import com.wadhakkir.feature.azkar.data.AzkarSection
import com.wadhakkir.feature.azkar.domain.AdhkarBenefit
import com.wadhakkir.feature.azkar.domain.AdhkarReminderContent
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private fun sectionIcon(id: String): ImageVector = when (id) {
    "morning" -> Icons.Outlined.WbSunny
    "evening" -> Icons.Outlined.WbTwilight
    "sleep" -> Icons.Outlined.NightsStay
    "mosque_enter", "mosque_exit" -> Icons.Outlined.Mosque
    else -> Icons.Outlined.Brightness3
}

class AzkarRemindersViewModel(
    private val prefs: AdhkarReminderPrefs,
    private val scheduler: AdhkarReminderScheduler,
) : ViewModel() {
    val settings: StateFlow<AdhkarReminderSettings> =
        prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdhkarReminderSettings())

    private fun reschedule() = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { scheduler.scheduleNext() }
    fun setMorning(v: Boolean) { viewModelScope.launch { prefs.setMorning(v); reschedule() } }
    fun setEvening(v: Boolean) { viewModelScope.launch { prefs.setEvening(v); reschedule() } }
    fun setSleep(v: Boolean) { viewModelScope.launch { prefs.setSleep(v); reschedule() } }
    fun setSleepMinute(m: Int) { viewModelScope.launch { prefs.setSleepMinute(m); reschedule() } }
}

/** Holds today's persisted per-item counts for one adhkar section and the count/reset actions. */
class AzkarSectionViewModel(
    private val progress: AdhkarProgressPrefs,
    private val sectionId: String,
) : ViewModel() {
    val counts: StateFlow<Map<Int, Int>> =
        progress.sectionProgress(sectionId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun increment(index: Int, max: Int) = viewModelScope.launch { progress.increment(sectionId, index, max) }
    fun resetItem(index: Int) = viewModelScope.launch { progress.resetItem(sectionId, index) }
    fun resetAll() = viewModelScope.launch { progress.resetSection(sectionId) }
}

private fun hhmm(minute: Int) = String.format(java.util.Locale("ar"), "%02d:%02d", minute / 60, minute % 60)

@Composable
private fun RemindersCard(vm: AzkarRemindersViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    var sleepPicker by remember { mutableStateOf(false) }
    WaCard {
        SectionHeader("تذكير الأذكار")
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            "تذكير أذكار الصباح بعد الفجر، والمساء بعد العصر، والنوم في وقت تختاره — بحسب مدينتك المحفوظة في شاشة الصلاة.",
            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(WaTheme.spacing.sm))
        ToggleRow("أذكار الصباح (بعد الفجر)", s.morningEnabled, vm::setMorning)
        ToggleRow("أذكار المساء (بعد العصر)", s.eveningEnabled, vm::setEvening)
        ToggleRow("أذكار النوم", s.sleepEnabled, vm::setSleep)
        if (s.sleepEnabled) {
            Spacer(Modifier.height(WaTheme.spacing.xs))
            OutlinedButton(onClick = { sleepPicker = true }) { Text("وقت تذكير النوم: ${hhmm(s.sleepMinute)}") }
        }
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Text(
            "الوقت المفضَّل للصباح من بعد الفجر إلى الشروق، وللمساء من بعد العصر إلى الغروب؛ ومن فاته شيء قرأه لاحقًا. (قد تختلف أقوال العلماء في الحدود.)",
            style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
        )
    }
    if (sleepPicker) {
        WaTimePickerDialog(
            title = "وقت تذكير النوم",
            initialMinute = s.sleepMinute,
            use24h = true,
            onConfirm = { vm.setSleepMinute(it); sleepPicker = false },
            onDismiss = { sleepPicker = false },
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun AzkarListScreen(
    repository: AzkarRepository,
    remindersViewModel: AzkarRemindersViewModel,
    onBack: () -> Unit,
    onOpenSection: (String) -> Unit,
    favorites: com.wadhakkir.feature.azkar.data.AdhkarFavorites? = null,
) {
    val favRefs by (favorites?.refs ?: kotlinx.coroutines.flow.MutableStateFlow(emptySet<Int>())).collectAsStateWithLifecycle()
    val sections = remember { repository.sections() }
    val chapters = remember { repository.fullChapters() }
    var query by remember { mutableStateOf("") }
    val shown = remember(query, chapters) { AzkarSearch.filter(chapters, query) }
    WaScreen(title = "الأذكار", onBack = onBack) { padding ->
        if (sections.isEmpty()) {
            WaEmptyState(title = "تعذّر تحميل الأذكار", body = "لم يُعثر على ملف الأذكار المرفق.", modifier = Modifier.padding(padding))
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            item(key = "reminders") { RemindersCard(remindersViewModel) }
            if (favRefs.isNotEmpty()) {
                item(key = "favorites") {
                    WaCard(modifier = Modifier.clickable { onOpenSection(com.wadhakkir.feature.azkar.data.AzkarProvenance.FAVORITES_ID) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.size(WaTheme.spacing.md))
                            Column(Modifier.weight(1f)) {
                                Text("المفضلة", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                                Text("${WaDates.formatNumber(favRefs.size.toLong())} ذكر", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                            }
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = null, tint = WaTheme.colors.textSecondary)
                        }
                    }
                }
            }
            items(sections, key = { it.id }) { s ->
                WaCard(modifier = Modifier.clickable { onOpenSection(s.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(sectionIcon(s.id), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.size(WaTheme.spacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                            Text("${WaDates.formatNumber(s.items.size.toLong())} ذكر", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = null, tint = WaTheme.colors.textSecondary)
                    }
                }
            }
            if (chapters.isNotEmpty()) {
                item(key = "full-header") {
                    Column(Modifier.padding(top = WaTheme.spacing.md)) {
                        SectionHeader("حصن المسلم كاملًا")
                        Text(
                            "${WaDates.formatNumber(chapters.size.toLong())} بابًا و${WaDates.formatNumber(chapters.sumOf { it.items.size }.toLong())} ذكرًا بنصّها وعدد تكرارها من المصدر.",
                            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                        )
                        Spacer(Modifier.height(WaTheme.spacing.sm))
                        OutlinedTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            label = { Text("ابحث في الأبواب والأذكار") }, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                items(shown, key = { it.id }, contentType = { "chapter" }) { c ->
                    WaCard(modifier = Modifier.clickable { onOpenSection(c.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.title, style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
                                Text("${WaDates.formatNumber(c.items.size.toLong())} ذكر", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                            }
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = null, tint = WaTheme.colors.textSecondary)
                        }
                    }
                }
                if (shown.isEmpty()) {
                    item(key = "no-match") {
                        Text("لا نتائج مطابقة.", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                    }
                }
            }
            item(key = "source") {
                Text(
                    "المصدر: حصن المسلم.",
                    style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                    modifier = Modifier.fillMaxWidth().padding(top = WaTheme.spacing.sm), textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun AzkarSectionScreen(
    repository: AzkarRepository,
    viewModel: AzkarSectionViewModel,
    sectionId: String,
    onBack: () -> Unit,
    favorites: com.wadhakkir.feature.azkar.data.AdhkarFavorites? = null,
    onOpenSection: ((String) -> Unit)? = null,
    onReadSurah: ((Int) -> Unit)? = null,
) {
    val favRefs by (favorites?.refs ?: kotlinx.coroutines.flow.MutableStateFlow(emptySet<Int>())).collectAsStateWithLifecycle()
    // «المفضلة» is built once on entry, so un-starring keeps the item (and its counter index) in place.
    val section = remember(sectionId) {
        if (sectionId == com.wadhakkir.feature.azkar.data.AzkarProvenance.FAVORITES_ID) repository.favoritesSection(favRefs)
        else repository.section(sectionId)
    }
    val neighbours = remember(section) { section?.let { repository.neighbours(it) } ?: (null to null) }
    val benefits = remember { repository.benefitsByRef() }
    val guide = remember(section) { section?.let { repository.guideFor(it) } }
    val counts by viewModel.counts.collectAsStateWithLifecycle()
    var confirmResetAll by remember { mutableStateOf(false) }
    WaScreen(
        title = section?.title ?: "الأذكار",
        onBack = onBack,
        actions = {
            if (section != null) {
                IconButton(onClick = { confirmResetAll = true }) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = "تصفير تقدّم اليوم")
                }
            }
        },
    ) { padding ->
        if (section == null) {
            WaEmptyState(title = "غير متوفر", body = "لم يُعثر على هذا القسم.", modifier = Modifier.padding(padding))
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            if (sectionId == "sleep" && onReadSurah != null) {
                item(key = "night-reading") {
                    WaCard {
                        Text("قراءة قبل النوم", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = { onReadSurah(32) }, modifier = Modifier.fillMaxWidth()) { Text("سورة السجدة") }
                        OutlinedButton(onClick = { onReadSurah(67) }, modifier = Modifier.fillMaxWidth()) { Text("سورة الملك") }
                    }
                }
            }
            guide?.meaning?.let { meaning ->
                item(key = "guide") { ChapterGuideCard(guide?.occasion, meaning, guide?.meaningSource) }
            }
            items(section.items.size, key = { it }) { i ->
                AzkarItemCard(
                    favorite = section.items[i].ref?.let { it in favRefs } == true,
                    onToggleFavorite = section.items[i].ref?.takeIf { favorites != null }?.let { ref -> { favorites?.toggle(ref); Unit } },
                    item = section.items[i],
                    benefit = section.items[i].ref?.let { benefits[it] },
                    meaning = section.items[i].ref?.let { repository.meaningsByRef[it] },
                    ayat = section.items[i].ref?.let { repository.quranRefs[it] }.orEmpty(),
                    done = counts[i] ?: 0,
                    onIncrement = { viewModel.increment(i, section.items[i].count) },
                    onReset = { viewModel.resetItem(i) },
                )
            }
            if (onOpenSection != null && (neighbours.first != null || neighbours.second != null)) {
                item(key = "nav") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        neighbours.first?.let { prev ->
                            TextButton(onClick = { onOpenSection(prev.id) }, modifier = Modifier.weight(1f)) {
                                Text("‹ الباب السابق: ${prev.title}", maxLines = 2, style = MaterialTheme.typography.labelMedium)
                            }
                        } ?: Spacer(Modifier.weight(1f))
                        neighbours.second?.let { next ->
                            TextButton(onClick = { onOpenSection(next.id) }, modifier = Modifier.weight(1f)) {
                                Text("الباب التالي: ${next.title} ›", maxLines = 2, style = MaterialTheme.typography.labelMedium)
                            }
                        } ?: Spacer(Modifier.weight(1f))
                    }
                }
            }
            item(key = "src") {
                Text("المصدر: ${section.source} — سعيد بن علي بن وهف القحطاني. " + com.wadhakkir.feature.azkar.data.AzkarProvenance.EDITION_NOTE +
                    (if (section.items.any { it.ref != null && repository.meaningsByRef.containsKey(it.ref) }) "\n" + AzkarProvenance.MEANING_NOTE else ""), style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        }
    }
    if (confirmResetAll) {
        AlertDialog(
            onDismissRequest = { confirmResetAll = false },
            title = { Text("تصفير تقدّم اليوم") },
            text = { Text("سيُعاد ضبط عدّادات هذا القسم لليوم إلى الصفر. لا يؤثّر ذلك على نص الأذكار أو تكراراتها المعتمدة.") },
            confirmButton = {
                TextButton(onClick = { viewModel.resetAll(); confirmResetAll = false }) { Text("تصفير") }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetAll = false }) { Text("إلغاء") }
            },
        )
    }
}

/**
 * One supplication. The long text is NOT clickable; counting happens only through the explicit
 * counter button, and an individual reset sits beside it. Progress is persisted per day by the
 * ViewModel and never passes the source-stated repeat count.
 */
@Composable
private fun AzkarItemCard(
    item: AzkarItem,
    benefit: AdhkarBenefit?,
    meaning: String?,
    ayat: List<String>,
    done: Int,
    onIncrement: () -> Unit,
    onReset: () -> Unit,
    favorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
) {
    val complete = done >= item.count
    WaCard {
        Text(
            item.text,
            style = com.wadhakkir.core.designsystem.theme.WaReadingStyle,
            color = if (complete) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onToggleFavorite != null) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (favorite) "إزالة من المفضلة" else "إضافة إلى المفضلة",
                        tint = if (favorite) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                    )
                }
            }
            IconButton(onClick = onReset, enabled = done > 0) {
                Icon(
                    Icons.Outlined.Refresh,
                    contentDescription = "تصفير هذا الذكر",
                    tint = if (done > 0) WaTheme.colors.textSecondary else WaTheme.colors.textSecondary.copy(alpha = 0.35f),
                )
            }
            Text(
                if (item.count > 1) "التكرار: ${WaDates.formatNumber(item.count.toLong())}" else "مرة واحدة",
                style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent,
                modifier = Modifier.weight(1f).padding(start = WaTheme.spacing.xs),
            )
            FilledTonalButton(onClick = onIncrement, enabled = !complete) {
                Icon(
                    if (complete) Icons.Outlined.Check else Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(WaTheme.spacing.xs))
                Text(
                    if (complete) "تم" else "${WaDates.formatNumber(done.toLong())} / ${WaDates.formatNumber(item.count.toLong())}",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        item.countNote?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        }
        AzkarExplanation(item, benefit, meaning, ayat)
    }
}

/**
 * «المعنى والفائدة» of the chapter: occasion and meaning from the owner's research guide, labelled as
 * explanation so it is never read as text of the book, as hadith, or as a promised reward.
 */
@Composable
private fun ChapterGuideCard(occasion: String?, meaning: String, source: String?) {
    WaCard {
        Text("المعنى والفائدة", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        occasion?.let {
            Text("المناسبة: $it", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        }
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(meaning, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            "شرح تربوي للباب، وليس من نص الكتاب ولا حديثًا" + (source?.let { " — $it" } ?: ""),
            style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
        )
    }
}

/**
 * The explanation block under every dhikr. Three kinds of text that are never mixed: an editorial
 * «المعنى» marked as not yet reviewed; a virtue quoted verbatim, only when verified against its hadith
 * (collection, number, grade); and one source line that says when the grade is not verified.
 */
@Composable
fun AzkarExplanation(item: AzkarItem, benefit: AdhkarBenefit?, meaning: String?, ayat: List<String>) {
    val ref = item.ref ?: return
    if (meaning != null) {
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(AzkarProvenance.MEANING_LABEL, style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary)
        Text(meaning, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary)
    }
    Spacer(Modifier.height(WaTheme.spacing.xs))
    if (benefit != null) {
        Text(AdhkarReminderContent.LABEL_VERIFIED, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text("«${benefit.benefitAr}»", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary)
        Text(
            buildString {
                append(benefit.collectionAr).append(" (").append(benefit.hadithNumber).append(")")
                benefit.narratorAr?.let { append("، عن ").append(it) }
                append(" — ").append(benefit.gradingAr).append("، ").append(benefit.graderAr)
            },
            style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
        )
    }
    val status = if (benefit == null) " — ${AzkarProvenance.pendingLabel(item.text, ayat)}" else ""
    Text(
        "حصن المسلم، الذكر رقم ${WaDates.formatNumber(ref.toLong())}$status",
        style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
    )
}

/** Diacritic-insensitive search over chapter titles and adhkar text. Pure, JVM-tested. */
object AzkarSearch {
    private val DIACRITICS = Regex("[\\u064B-\\u0652\\u0670\\u0640]")

    // NFKC first: some chapter titles and texts carry Arabic presentation forms (e.g. «اﻟﻤﺠلس»).
    fun normalize(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKC).replace(DIACRITICS, "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي').trim()

    fun filter(chapters: List<AzkarSection>, query: String): List<AzkarSection> {
        val q = normalize(query)
        if (q.isEmpty()) return chapters
        return chapters.filter { c -> normalize(c.title).contains(q) || c.items.any { normalize(it.text).contains(q) } }
    }
}
