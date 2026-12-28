@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.wadhakkir.feature.purpose.ui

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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaInlineMessage
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.core.ui.SaveState
import com.wadhakkir.feature.purpose.data.GoalPriority
import com.wadhakkir.feature.purpose.data.PurposeLevel

@Composable
fun GoalEditorScreen(viewModel: GoalEditorViewModel, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showParentPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    val saving = state.saveState is SaveState.Saving

    LaunchedEffect(state.saveState) { if (state.saveState is SaveState.Success) onDone() }

    WaScreen(
        title = when {
            state.isLife -> "غايتي في الحياة"
            state.isNew -> "هدف جديد"
            else -> "تعديل الهدف"
        },
        onBack = onDone, // cancel: nothing is written
    ) { padding ->
        when {
            state.loading -> WaLoading(Modifier.fillMaxSize().padding(padding))
            state.notFound -> WaEmptyState(
                title = "الهدف غير موجود", body = "ربما أُرشف أو نُقل.",
                actionLabel = "رجوع", onAction = onDone, modifier = Modifier.padding(padding),
            )
            else -> Column(
                Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
                    .padding(horizontal = WaTheme.spacing.screenGutter, vertical = WaTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
            ) {
                if (state.isLife) {
                    Text("لماذا أنا هنا؟ وما الذي أريد أن أتركه خلفي؟", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                    Text("اكتبها بكلماتك. تُحفظ على جهازك فقط، ويمكنك تعديلها متى شئت.", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                }

                OutlinedTextField(
                    value = state.text,
                    onValueChange = viewModel::setText,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !saving,
                    label = { Text(if (state.isLife) "غايتي" else "نص الهدف") },
                    placeholder = { Text(state.level.placeholderAr()) },
                    shape = MaterialTheme.shapes.medium,
                    minLines = if (state.isLife) 3 else 2,
                )

                if (!state.isLife) {
                    // Parent
                    Column {
                        SectionHeader("يخدم هدفًا أكبر")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                state.parentText ?: "بدون — هدف رئيسي",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.parentText == null) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { showParentPicker = true }, enabled = !saving) { Text("تغيير") }
                        }
                    }

                    // Level
                    Column {
                        SectionHeader("المستوى")
                        Spacer(Modifier.height(WaTheme.spacing.xs))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            state.allowedLevels.forEach { lvl ->
                                FilterChip(
                                    selected = state.level == lvl,
                                    onClick = { viewModel.setLevel(lvl) },
                                    label = { Text(lvl.labelAr()) },
                                    enabled = !saving,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = WaTheme.colors.surfaceSecondary,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                            }
                        }
                        if (state.level !in state.allowedLevels) {
                            WaInlineMessage("اختر مستوى أصغر من مستوى الهدف الأعلى.", isError = true)
                        }
                    }

                    // Priority
                    Column {
                        SectionHeader("الأولوية")
                        Spacer(Modifier.height(WaTheme.spacing.xs))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoalPriority.entries.forEach { p ->
                                FilterChip(
                                    selected = state.priority == p,
                                    onClick = { viewModel.setPriority(p) },
                                    label = { Text(p.labelAr()) },
                                    enabled = !saving,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = WaTheme.colors.surfaceSecondary,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                            }
                        }
                    }

                    // Target date
                    Column {
                        SectionHeader("الموعد المستهدف (اختياري)")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                state.targetDateMs?.let { WaDates.formatShortDate(it) } ?: "بدون موعد",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { showDatePicker = true }, enabled = !saving) { Text("اختيار") }
                            if (state.targetDateMs != null) {
                                TextButton(onClick = { viewModel.setTargetDate(null) }, enabled = !saving) { Text("إزالة") }
                            }
                        }
                    }

                    if (state.level == PurposeLevel.DAILY) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = state.makeTodaysGoal, onCheckedChange = viewModel::setMakeTodaysGoal, enabled = !saving)
                            Text("اجعله هدف اليوم الرئيسي", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                (state.saveState as? SaveState.Error)?.let { WaInlineMessage(it.messageAr, isError = true) }

                if (saving) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        Spacer(Modifier.size(WaTheme.spacing.sm))
                        Text("جارٍ الحفظ…", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                    }
                } else {
                    WaPrimaryButton(
                        text = "حفظ",
                        onClick = viewModel::save,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = state.isLife || state.level in state.allowedLevels,
                    )
                    WaSecondaryButton(text = "إلغاء", onClick = onDone, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(WaTheme.spacing.lg))
            }
        }
    }

    if (showParentPicker) {
        PurposePickerDialog(
            title = "يخدم أي هدف؟",
            candidates = state.parentCandidates,
            selectedId = state.parentId,
            onPick = { showParentPicker = false; viewModel.setParent(it) },
            onDismiss = { showParentPicker = false },
        )
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.targetDateMs?.let { WaDates.localStartToPickerUtcMs(it) },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { viewModel.setTargetDate(WaDates.pickerUtcToLocalStartMs(it)) }
                    showDatePicker = false
                }) { Text("تم") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("إلغاء") } },
        ) { DatePicker(state = pickerState) }
    }
}
