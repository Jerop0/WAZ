@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.wadhakkir.feature.tasks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaChoice
import com.wadhakkir.core.designsystem.component.WaChoiceDialog
import com.wadhakkir.core.designsystem.component.WaConfirmDialog
import com.wadhakkir.core.designsystem.component.WaDatePickerDialog
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaInlineMessage
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaTimePickerDialog
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.core.ui.SaveState
import com.wadhakkir.feature.purpose.data.GoalPriority
import com.wadhakkir.feature.purpose.ui.PurposePickerDialog
import com.wadhakkir.feature.purpose.ui.labelAr
import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskCategory
import com.wadhakkir.feature.tasks.domain.EditScope
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.tasks.domain.Weekdays

private enum class TimeField { START, END }

@Composable
fun TaskEditorScreen(viewModel: TaskEditorViewModel, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val closed by viewModel.closed.collectAsStateWithLifecycle()
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf<TimeField?>(null) }
    var showPurpose by remember { mutableStateOf(false) }
    var confirmArchive by remember { mutableStateOf(false) }
    var confirmSkip by remember { mutableStateOf(false) }
    val saving = state.saveState is SaveState.Saving
    val use24h = state.settings.use24hTime

    LaunchedEffect(state.saveState) { if (state.saveState is SaveState.Success) onDone() }
    LaunchedEffect(closed) { if (closed) onDone() }

    WaScreen(
        title = if (state.isNew) "مهمة جديدة" else "تعديل المهمة",
        onBack = onDone, // cancel: nothing is written
        actions = {
            if (!state.isNew && !state.loading && !state.notFound) {
                IconButton(onClick = { confirmArchive = true }) { Icon(Icons.Outlined.Archive, contentDescription = "أرشفة المهمة") }
            }
        },
    ) { padding ->
        when {
            state.loading -> WaLoading(Modifier.fillMaxSize().padding(padding))
            state.notFound -> WaEmptyState(
                title = "المهمة غير موجودة", body = "ربما أُرشفت.", actionLabel = "رجوع", onAction = onDone,
                modifier = Modifier.padding(padding),
            )
            else -> Column(
                Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
                    .padding(horizontal = WaTheme.spacing.screenGutter, vertical = WaTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
            ) {
                OutlinedTextField(
                    value = state.title, onValueChange = viewModel::setTitle, modifier = Modifier.fillMaxWidth(),
                    label = { Text("العنوان") }, placeholder = { Text("مثال: قراءة صفحتين من القرآن") },
                    singleLine = true, enabled = !saving, shape = MaterialTheme.shapes.medium,
                )
                OutlinedTextField(
                    value = state.notes, onValueChange = viewModel::setNotes, modifier = Modifier.fillMaxWidth(),
                    label = { Text("ملاحظات (اختياري)") }, minLines = 2, enabled = !saving, shape = MaterialTheme.shapes.medium,
                )

                // --- Recurring series context ---
                if (state.isSeriesEdit) {
                    WaCard {
                        Text("مهمة متكررة", style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
                        val day = state.occurrenceDay
                        if (day != null) {
                            Text(
                                "تعرض الآن موعد ${WaDates.formatDayFull(day)}. عند الحفظ ستختار: هذا الموعد فقط، أو هذا الموعد وما بعده، أو كل المواعيد.",
                                style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = viewModel::toggleOccurrenceDone, enabled = !saving) {
                                    Text(if (state.occurrenceDone) "إعادة فتح هذا الموعد" else "تم إنجاز هذا الموعد")
                                }
                                TextButton(onClick = { confirmSkip = true }, enabled = !saving) { Text("تخطّي هذا الموعد", color = WaTheme.colors.error) }
                            }
                        } else {
                            Text(
                                "التعديل هنا يشمل كل مواعيد السلسلة. لتعديل موعد واحد افتحه من يومه في «وقتي».",
                                style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                            )
                        }
                        if (state.skippedDays.isNotEmpty()) {
                            Text("مواعيد متخطاة", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary)
                            state.skippedDays.forEach { d ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(WaDates.formatDayFull(d), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { viewModel.restoreSkipped(d) }, enabled = !saving) { Text("استعادة") }
                                }
                            }
                        }
                    }
                }

                // --- Date ---
                Column {
                    SectionHeader("التاريخ")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            state.dateEpochDay?.let { "${WaDates.formatDayFull(it)} (${WaDates.relativeEpochDayLabel(it, state.todayEpochDay)})" }
                                ?: "بدون تاريخ — مهمة غير مجدولة",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.dateEpochDay == null) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { showDate = true }, enabled = !saving) { Text("اختيار") }
                        if (state.dateEpochDay != null) TextButton(onClick = { viewModel.setDate(null) }, enabled = !saving) { Text("إزالة") }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice("اليوم", state.dateEpochDay == state.todayEpochDay, !saving) { viewModel.setDate(state.todayEpochDay) }
                        Choice("غدًا", state.dateEpochDay == state.todayEpochDay + 1, !saving) { viewModel.setDate(state.todayEpochDay + 1) }
                    }
                }

                // --- Time ---
                if (state.dateEpochDay != null) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SectionHeader("الوقت", Modifier.weight(1f))
                            Text("طوال اليوم", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.size(WaTheme.spacing.sm))
                            Switch(checked = state.allDay, onCheckedChange = viewModel::setAllDay, enabled = !saving)
                        }
                        if (!state.allDay) {
                            TimeLine("البداية", state.startMinute, use24h, !saving, onPick = { showTime = TimeField.START }, onClear = { viewModel.setStart(null) })
                            TimeLine("النهاية", state.endMinute, use24h, !saving && state.startMinute != null,
                                onPick = { showTime = TimeField.END }, onClear = { viewModel.setEnd(null) })
                            if (state.startMinute != null) {
                                Text(
                                    "المدة: " + (state.durationMinutes?.let { TaskSchedule.formatDuration(it) } ?: "غير محددة"),
                                    style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(15, 30, 45, 60, 90).forEach { m ->
                                        Choice(TaskSchedule.formatDuration(m), state.durationMinutes == m, !saving) { viewModel.setDuration(m) }
                                    }
                                }
                            } else {
                                Text("بدون وقت محدد — تظهر ضمن مهام اليوم بلا توقيت.", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                            }
                        }
                    }

                    // --- Repeat ---
                    Column {
                        SectionHeader("التكرار")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Recurrence.entries.forEach { r -> Choice(r.labelAr(), state.recurrence == r, !saving) { viewModel.setRecurrence(r) } }
                        }
                        if (state.recurrence == Recurrence.WEEKLY) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Weekdays.ordered(state.settings.firstDayOfWeek).forEach { d ->
                                    Choice(WaDates.weekdayShortAr(d), Weekdays.contains(state.recurrenceDays, d), !saving) { viewModel.toggleWeekday(d) }
                                }
                            }
                        }
                    }
                }

                // --- Link to a goal ---
                Column {
                    SectionHeader("يخدم هدفًا (اختياري)")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            state.purposeText ?: "غير مرتبطة بهدف",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.purposeText == null) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { showPurpose = true }, enabled = !saving) { Text("اختيار") }
                    }
                }

                // --- Category & priority ---
                Column {
                    SectionHeader("التصنيف")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TaskCategory.entries.forEach { c -> Choice(c.labelAr(), state.category == c, !saving) { viewModel.setCategory(c) } }
                    }
                }
                Column {
                    SectionHeader("الأولوية")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoalPriority.entries.forEach { p -> Choice(p.labelAr(), state.priority == p, !saving) { viewModel.setPriority(p) } }
                    }
                }

                // --- Live validation & save ---
                state.problems.forEach { WaInlineMessage(it.messageAr(), isError = true) }
                (state.saveState as? SaveState.Error)?.let { if (state.problems.isEmpty()) WaInlineMessage(it.messageAr, isError = true) }

                if (saving) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        Spacer(Modifier.size(WaTheme.spacing.sm))
                        Text("جارٍ الحفظ…", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                    }
                } else {
                    WaPrimaryButton(text = "حفظ", onClick = viewModel::save, modifier = Modifier.fillMaxWidth())
                    if (!state.isNew && !state.isSeriesEdit && state.recurrence == Recurrence.NONE) {
                        WaSecondaryButton(
                            text = if (state.isCompleted) "إعادة فتح المهمة" else "تم الإنجاز",
                            onClick = viewModel::toggleCompleted, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    WaSecondaryButton(text = "إلغاء", onClick = onDone, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(WaTheme.spacing.lg))
            }
        }
    }

    if (showDate) {
        WaDatePickerDialog(
            initialEpochDay = state.dateEpochDay ?: state.todayEpochDay,
            onConfirm = { showDate = false; viewModel.setDate(it) },
            onDismiss = { showDate = false },
        )
    }
    showTime?.let { field ->
        val initial = when (field) {
            TimeField.START -> state.startMinute ?: 8 * 60
            TimeField.END -> state.endMinute ?: ((state.startMinute ?: 8 * 60) + 30).coerceAtMost(23 * 60 + 59)
        }
        WaTimePickerDialog(
            title = if (field == TimeField.START) "وقت البداية" else "وقت النهاية",
            initialMinute = initial,
            use24h = use24h,
            onConfirm = { m ->
                showTime = null
                if (field == TimeField.START) viewModel.setStart(m) else viewModel.setEnd(m)
            },
            onDismiss = { showTime = null },
        )
    }
    if (showPurpose) {
        PurposePickerDialog(
            title = "تخدم هذه المهمة أي هدف؟",
            candidates = state.purposeCandidates,
            selectedId = state.purposeId,
            onPick = { showPurpose = false; viewModel.setPurpose(it) },
            onDismiss = { showPurpose = false },
            noneLabel = "غير مرتبطة بهدف",
            emptyText = "لا توجد أهداف بعد. أضفها من «غايتي».",
        )
    }
    if (state.askScope) {
        WaChoiceDialog(
            title = "تطبيق التعديل على…",
            body = null,
            choices = listOf(
                WaChoice("هذا الموعد فقط", "باقي المواعيد تبقى كما هي.") { viewModel.confirmScope(EditScope.THIS) },
                WaChoice("هذا الموعد وما بعده", "المواعيد السابقة تبقى كما هي.") { viewModel.confirmScope(EditScope.THIS_AND_FOLLOWING) },
                WaChoice("كل مواعيد السلسلة") { viewModel.confirmScope(EditScope.ALL) },
            ),
            onDismiss = viewModel::dismissScope,
        )
    }
    if (confirmSkip) {
        WaConfirmDialog(
            title = "تخطّي هذا الموعد؟",
            body = "يُخفى هذا اليوم فقط من السلسلة، ويمكنك استعادته من «مواعيد متخطاة».",
            confirmLabel = "تخطّي",
            onConfirm = { confirmSkip = false; viewModel.skipOccurrence() },
            onDismiss = { confirmSkip = false },
            destructive = true,
        )
    }
    if (confirmArchive) {
        WaConfirmDialog(
            title = "أرشفة المهمة؟",
            body = "لن تُحذف، ويمكنك استعادتها من المهام المؤرشفة في «وقتي».",
            confirmLabel = "أرشفة",
            onConfirm = { confirmArchive = false; viewModel.archive() },
            onDismiss = { confirmArchive = false },
            destructive = true,
        )
    }
}

@Composable
private fun TimeLine(label: String, minute: Int?, use24h: Boolean, enabled: Boolean, onPick: () -> Unit, onClear: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            minute?.let { TaskSchedule.formatTime(it, use24h) } ?: "—",
            style = MaterialTheme.typography.titleMedium,
            color = if (minute == null) WaTheme.colors.textSecondary else MaterialTheme.colorScheme.primary,
        )
        TextButton(onClick = onPick, enabled = enabled) { Text(if (minute == null) "تحديد" else "تغيير") }
        if (minute != null) TextButton(onClick = onClear, enabled = enabled) { Text("إزالة") }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        enabled = enabled,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = WaTheme.colors.surfaceSecondary,
            selectedLabelColor = MaterialTheme.colorScheme.primary,
        ),
    )
}
