package com.wadhakkir.feature.today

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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaStepsProgress
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.adhkar.data.DhikrEntity
import com.wadhakkir.feature.adhkar.data.DhikrPeriod
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.ui.LevelBadge
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import com.wadhakkir.feature.tasks.ui.TaskRow

/**
 * The daily ayah — a permanent, prominent part of اليوم (not hidden behind a setting).
 * Real Qur'anic text with its exact reference and source; "اقرأ في السياق" opens the
 * verified verse with tafsir on quran.com; the bookmark saves it locally.
 */
@Composable
private fun AyahCard(ayah: com.wadhakkir.feature.content.data.Ayah, saved: Boolean, onToggleSave: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("آية اليوم", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent, modifier = Modifier.weight(1f))
            IconButton(onClick = onToggleSave) {
                Icon(
                    if (saved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (saved) "محفوظة — اضغط للإزالة" else "حفظ الآية",
                    tint = if (saved) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            ayah.textAr,
            style = MaterialTheme.typography.headlineSmall,
            color = WaTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = WaTheme.spacing.xs),
        )
        Text(ayah.referenceAr, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text("المصدر: ${ayah.source}", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        TextButton(
            onClick = {
                runCatching {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(ayah.contextUrl)))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(" اقرأ في السياق")
        }
    }
}

/**
 * اليوم — built only from the user's real, persisted goals plus the mandatory daily
 * ayah and akhirah reminder. A new user sees what to do first, never invented statistics.
 */
@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onOpenGoal: (Long) -> Unit,
    onWriteLifePurpose: () -> Unit,
    onAddTodaysGoal: () -> Unit,
    onAddStep: () -> Unit,
    onOpenPurpose: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProtectedDay: () -> Unit,
    onOpenPrayer: () -> Unit,
    onOpenQuran: () -> Unit,
    onOpenWird: () -> Unit,
    onOpenHijriCalendar: () -> Unit,
    onNewTask: (day: Long) -> Unit,
    onOpenTask: (taskId: Long, occurrenceDay: Long?) -> Unit,
    onOpenMyTime: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    WaScreen(
        title = "اليوم",
        snackbarHostState = snackbar,
        actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "الإعدادات") } },
    ) { padding ->
        if (state.loading) { WaLoading(Modifier.fillMaxSize().padding(padding)); return@WaScreen }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "date") {
                val hijri = remember(state.nowMs, state.hijriAdjustment) {
                    com.wadhakkir.core.time.HijriDates.from(
                        com.wadhakkir.core.time.WaDates.localDate(state.nowMs),
                        state.hijriAdjustment,
                    )
                }
                Column {
                    Text("السلام عليكم", style = MaterialTheme.typography.headlineMedium, color = WaTheme.colors.textPrimary)
                    Text(WaDates.formatFullDate(state.nowMs), style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(onClick = onOpenHijriCalendar).padding(vertical = 2.dp),
                    ) {
                        Icon(
                            Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            tint = WaTheme.colors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.size(WaTheme.spacing.xs))
                        Text(
                            hijri.formattedAr,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            state.ayah?.let { ayah ->
                item(key = "ayah") { AyahCard(ayah = ayah, saved = state.ayahSaved, onToggleSave = viewModel::toggleSaveAyah) }
            }
            state.reflection?.let { r ->
                item(key = "reflection") {
                    WaCard {
                        Text("تذكّر الآخرة", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
                        Spacer(Modifier.height(WaTheme.spacing.xs))
                        Text(r.textAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                        Text("تذكير", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                    }
                }
            }

            item(key = "life") {
                WaCard {
                    Text("تذكّر لماذا بدأت", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    if (state.life == null) {
                        Text("لم تكتب غايتك بعد.", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                        Text("ابدأ بسؤال: لماذا أنا هنا؟ تُحفظ على جهازك فقط.", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                        Spacer(Modifier.height(WaTheme.spacing.sm))
                        WaPrimaryButton(text = "اكتب غايتي", onClick = onWriteLifePurpose)
                    } else {
                        Text(state.life!!.text, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
                        TextButton(onClick = onOpenPurpose) { Text("عرض غايتي وأهدافي") }
                    }
                }
            }

            item(key = "protected_day") {
                ProtectedDayCard(
                    status = state.protectedDayStatus,
                    remaining = state.protectedDayStatus.remaining,
                    onOpen = onOpenProtectedDay,
                )
            }

            item(key = "daily_progress") {
                DailyProgressCard(
                    prayerDone = state.prayerDone,
                    quran = state.dailyQuran,
                    adhkar = state.adhkar,
                    onOpenPrayer = onOpenPrayer,
                    onOpenQuran = onOpenQuran,
                    onOpenWird = onOpenWird,
                    onIncrementAdhkar = viewModel::incrementAdhkar,
                )
            }

            item(key = "main") {
                WaCard {
                    SectionHeader("هدف اليوم")
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    val main = state.mainGoal
                    if (main == null) {
                        Text("ما أهم شيء تريد إنجازه اليوم؟", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textSecondary)
                        Spacer(Modifier.height(WaTheme.spacing.sm))
                        WaPrimaryButton(text = "حدّد هدف اليوم", onClick = onAddTodaysGoal)
                    } else {
                        StepLine(
                            text = main.text,
                            done = main.isCompleted,
                            onToggle = { viewModel.setCompleted(main.id, !main.isCompleted) },
                            onOpen = { onOpenGoal(main.id) },
                        )
                        if (state.mainGoalWhy.isNotEmpty()) {
                            Spacer(Modifier.height(WaTheme.spacing.xs))
                            Text("لماذا يهم:", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary)
                            state.mainGoalWhy.forEach { a ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(vertical = 2.dp)) {
                                    Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = null, tint = WaTheme.colors.accent, modifier = Modifier.size(16.dp))
                                    LevelBadge(a.level)
                                    Text(a.text, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textPrimary)
                                }
                            }
                        }
                    }
                    if (state.todayTotal > 0) {
                        Spacer(Modifier.height(WaTheme.spacing.sm))
                        WaStepsProgress(state.todayDone, state.todayTotal, Modifier.fillMaxWidth())
                    }
                }
            }

            item(key = "schedule") {
                WaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionHeader("جدول اليوم", Modifier.weight(1f))
                        TextButton(onClick = onOpenMyTime) { Text("الأسبوع") }
                    }
                    if (state.schedule.isEmpty()) {
                        Text(
                            "لا شيء مجدول اليوم. أضف مهمة بوقت محدد أو بدون وقت.",
                            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                        )
                    } else {
                        state.schedule.forEachIndexed { i, occ ->
                            if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
                            TaskRow(
                                task = occ.task, done = occ.done, use24h = state.use24h,
                                onToggle = { viewModel.toggleTask(occ) },
                                onOpen = { onOpenTask(occ.task.id, occ.epochDay) },
                                servesText = occ.task.purposeId?.let { state.goalText[it] },
                                conflict = occ.task.id in state.conflicts,
                            )
                        }
                    }
                    TextButton(onClick = { onNewTask(state.today) }) { Icon(Icons.Outlined.Add, contentDescription = null); Text(" مهمة جديدة") }
                }
            }

            item(key = "nextHeader") { SectionHeader("الخطوات التالية") }
            if (state.nextSteps.isEmpty()) {
                item(key = "nextEmpty") {
                    WaCard {
                        Text(
                            if (state.hasAnyGoal) "لا توجد خطوات مفتوحة الآن. أضف هدفًا يوميًا أو نشاطًا مرتبطًا بأهدافك."
                            else "حين تضيف أهدافًا وتقسّمها إلى خطوات، ستظهر هنا خطوتك التالية.",
                            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                        )
                        TextButton(onClick = onAddStep) { Icon(Icons.Outlined.Add, contentDescription = null); Text(" إضافة خطوة") }
                    }
                }
            } else {
                item(key = "nextList") {
                    WaCard {
                        state.nextSteps.forEachIndexed { i, s ->
                            if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
                            StepLine(
                                text = s.goal.text,
                                done = s.goal.isCompleted,
                                serves = s.servesText,
                                dateLabel = s.goal.targetDateMs?.let { WaDates.relativeDayLabel(it, state.nowMs) },
                                onToggle = { viewModel.setCompleted(s.goal.id, !s.goal.isCompleted) },
                                onOpen = { onOpenGoal(s.goal.id) },
                            )
                        }
                        TextButton(onClick = onAddStep) { Icon(Icons.Outlined.Add, contentDescription = null); Text(" إضافة خطوة") }
                    }
                }
            }

            if (state.needsNextStepCount > 0) {
                item(key = "needs") {
                    WaCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = WaTheme.colors.warning)
                            Spacer(Modifier.size(WaTheme.spacing.sm))
                            Text(
                                "${WaDates.formatNumber(state.needsNextStepCount.toLong())} من أهدافك تحتاج خطوة تالية",
                                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onOpenPurpose) { Text("مراجعة") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProtectedDayCard(
    status: com.wadhakkir.feature.protectedday.domain.ProtectedStatus,
    remaining: List<com.wadhakkir.feature.protectedday.domain.Commitment>,
    onOpen: () -> Unit,
) {
    WaCard(modifier = Modifier.clickable(onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.Shield,
                contentDescription = null,
                tint = if (status.restricting) MaterialTheme.colorScheme.primary else WaTheme.colors.textSecondary,
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.size(WaTheme.spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        status.released -> "يومك أصبح في أمان"
                        status.restricting -> "التطبيقات المشتتة محجوبة"
                        status.active -> "الحماية مفعّلة لاحقًا"
                        else -> "يومي في أمان"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = WaTheme.colors.textPrimary,
                )
                val subtitle = when {
                    status.released -> "أُنجزت كل الالتزامات الإلزامية. استمتع بوقتك."
                    remaining.isEmpty() -> "فعّل الحماية لحماية يومك من التشتيت."
                    else -> "بقي ${remaining.size} التزام إلزامي: ${remaining.joinToString(", ") { it.title }}"
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }
            TextButton(onClick = onOpen) { Text("إدارة") }
        }
    }
}

@Composable
private fun DailyProgressCard(
    prayerDone: Int,
    quran: DailyQuranEntity?,
    adhkar: List<DhikrEntity>,
    onOpenPrayer: () -> Unit,
    onOpenQuran: () -> Unit,
    onOpenWird: () -> Unit,
    onIncrementAdhkar: (Long) -> Unit,
) {
    WaCard {
        SectionHeader("تقدّمك اليومي")
        Spacer(Modifier.height(WaTheme.spacing.sm))

        // Prayer
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPrayer).padding(vertical = WaTheme.spacing.xs),
        ) {
            Icon(Icons.Outlined.Mosque, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.size(WaTheme.spacing.md))
            Column(Modifier.weight(1f)) {
                Text("الصلاة", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                Text("${prayerDone} من 5 صلوات", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }
            LinearProgressIndicator(
                progress = { (prayerDone / 5f).coerceIn(0f, 1f) },
                modifier = Modifier.size(48.dp, 6.dp).clip(MaterialTheme.shapes.small),
                color = MaterialTheme.colorScheme.primary,
                trackColor = WaTheme.colors.surfaceSecondary,
            )
        }

        HorizontalDivider(color = WaTheme.colors.border, modifier = Modifier.padding(vertical = WaTheme.spacing.sm))

        // Quran
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenQuran).padding(vertical = WaTheme.spacing.xs),
        ) {
            Icon(Icons.Outlined.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.size(WaTheme.spacing.md))
            Column(Modifier.weight(1f)) {
                Text("القرآن", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                val quranText = when {
                    quran == null -> "لم تبدأ بعد"
                    quran.hasTarget -> "${quran.pagesRead} / ${quran.targetPages} صفحة • ${quran.ayahsRead} / ${quran.targetAyahs} آية"
                    else -> "${quran.pagesRead} صفحة • ${quran.ayahsRead} آية"
                }
                Text(quranText, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }
            TextButton(onClick = onOpenQuran) { Text("تحديث") }
        }

        HorizontalDivider(color = WaTheme.colors.border, modifier = Modifier.padding(vertical = WaTheme.spacing.sm))

        // Adhkar
        if (adhkar.isEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenWird).padding(vertical = WaTheme.spacing.xs),
            ) {
                Icon(Icons.Outlined.School, contentDescription = null, tint = WaTheme.colors.textSecondary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.size(WaTheme.spacing.md))
                Column(Modifier.weight(1f)) {
                    Text("وردي", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                    Text("لا يوجد أذكار بعد. أضف وردًا يوميًا.", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                }
            }
        } else {
            val next = adhkar.firstOrNull { !it.isComplete }
            val active = next ?: adhkar.first()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenWird).padding(vertical = WaTheme.spacing.xs),
            ) {
                Icon(Icons.Outlined.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.size(WaTheme.spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(active.name, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                    Text(
                        "${active.progress} / ${active.target} ${periodLabel(active.period)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = WaTheme.colors.textSecondary,
                    )
                    if (active.target > 1) {
                        Spacer(Modifier.height(WaTheme.spacing.xs))
                        LinearProgressIndicator(
                            progress = { (active.progress.toFloat() / active.target.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = WaTheme.colors.surfaceSecondary,
                        )
                    }
                }
                TextButton(onClick = { onIncrementAdhkar(active.id) }) { Text("+1") }
            }
        }
    }
}

@Composable
private fun periodLabel(periodName: String): String {
    return try {
        when (DhikrPeriod.valueOf(periodName)) {
            DhikrPeriod.MORNING -> "صباحًا"
            DhikrPeriod.EVENING -> "مساءً"
            DhikrPeriod.ANY -> ""
        }
    } catch (_: IllegalArgumentException) {
        ""
    }
}

@Composable
private fun StepLine(
    text: String,
    done: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    serves: String? = null,
    dateLabel: String? = null,
) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onToggle) {
            if (done) Icon(Icons.Outlined.CheckCircle, contentDescription = "تم — اضغط لإعادة الفتح", tint = WaTheme.colors.accent)
            else Icon(Icons.Outlined.RadioButtonUnchecked, contentDescription = "اضغط عند الإنجاز", tint = WaTheme.colors.textSecondary)
        }
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = if (done) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary)
            val meta = listOfNotNull(serves?.let { "يخدم: $it" }, dateLabel).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, maxLines = 1)
        }
    }
}

/** Level used when "add a step" is tapped from Today. */
val TODAY_STEP_LEVEL = PurposeLevel.DAILY
