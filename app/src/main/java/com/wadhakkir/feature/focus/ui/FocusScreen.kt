@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.wadhakkir.feature.focus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaConfirmDialog
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.focus.data.FocusSessionEntity
import com.wadhakkir.feature.focus.domain.FocusSessionMath
import com.wadhakkir.feature.purpose.ui.PurposePickerDialog

private val arInt = java.text.NumberFormat.getIntegerInstance(java.util.Locale("ar"))
private val arTwo = java.text.NumberFormat.getIntegerInstance(java.util.Locale("ar")).apply { minimumIntegerDigits = 2 }
private fun mmss(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "${arInt.format(total / 60)}:${arTwo.format(total % 60)}"
}

/** Remaining ms for display: frozen while paused, derived from stored timestamps otherwise. */
private fun remainingMs(e: FocusSessionEntity, wallNow: Long): Long {
    val now = e.pauseStartedMs ?: wallNow
    return FocusSessionMath.progress(e.toDomain(), now).remainingMs
}

@Composable
fun FocusScreen(viewModel: FocusViewModel, onOpenSettings: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    WaScreen(
        title = "التركيز",
        snackbarHostState = snackbar,
        actions = {
            androidx.compose.material3.IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "الإعدادات")
            }
        },
    ) { padding ->
        if (state.loading) { WaLoading(Modifier.fillMaxSize().padding(padding)); return@WaScreen }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            val current = state.current
            if (current != null) {
                item(key = "active") { ActiveSessionCard(current, state.currentLinkText, state.paused, viewModel) }
            } else {
                item(key = "config") { ConfigCard(state, viewModel) }
            }
            item(key = "restriction") {
                RestrictionCard(state.restriction)
            }
            if (state.history.isNotEmpty()) {
                item(key = "historyHeader") {
                    SectionHeader("الجلسات السابقة (${WaDates.formatNumber(state.completedCount.toLong())} مكتملة)")
                }
                items(state.history, key = { it.startEpochMs }) { h ->
                    WaCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (h.completed) Icons.Outlined.CheckCircle else Icons.Outlined.Flag,
                                contentDescription = null,
                                tint = if (h.completed) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                            )
                            Spacer(Modifier.width(WaTheme.spacing.sm))
                            Column(Modifier.weight(1f)) {
                                Text(h.title, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, maxLines = 1)
                                Text(
                                    listOfNotNull("${WaDates.formatNumber(h.minutes.toLong())} د", h.linkText?.let { "يخدم: $it" }, if (h.completed) "مكتملة" else "غير مكتملة").joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveSessionCard(e: FocusSessionEntity, linkText: String?, paused: Boolean, viewModel: FocusViewModel) {
    var confirmExit by remember { mutableStateOf(false) }
    val remaining by produceState(initialValue = remainingMs(e, System.currentTimeMillis()), e, paused) {
        while (true) {
            value = remainingMs(e, System.currentTimeMillis())
            kotlinx.coroutines.delay(500)
        }
    }
    val fraction = if (e.plannedDurationMs <= 0) 1f else 1f - (remaining.toFloat() / e.plannedDurationMs.toFloat())

    WaCard {
        Text(if (paused) "متوقّفة مؤقتًا" else "جلسة تركيز", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Text(mmss(remaining), style = MaterialTheme.typography.displayLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(e.title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        if (linkText != null) Text("يخدم: $linkText", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Spacer(Modifier.height(WaTheme.spacing.md))
        LinearProgressIndicator(progress = { fraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp), color = WaTheme.colors.accent, trackColor = WaTheme.colors.surfaceSecondary)
        Spacer(Modifier.height(WaTheme.spacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
            if (paused) {
                WaPrimaryButton(text = "استئناف", onClick = viewModel::resume, modifier = Modifier.weight(1f))
            } else {
                WaSecondaryButton(text = "إيقاف مؤقت", onClick = viewModel::pause, modifier = Modifier.weight(1f))
            }
            WaPrimaryButton(text = "إنهاء", onClick = viewModel::complete, modifier = Modifier.weight(1f))
        }
        TextButton(onClick = { confirmExit = true }, modifier = Modifier.fillMaxWidth()) {
            Text("خروج طارئ", color = WaTheme.colors.error)
        }
    }
    if (confirmExit) {
        WaConfirmDialog(
            title = "إنهاء الجلسة الآن؟",
            body = "ستُسجَّل كجلسة غير مكتملة. يمكنك البدء من جديد في أي وقت.",
            confirmLabel = "خروج",
            onConfirm = { confirmExit = false; viewModel.emergencyExit() },
            onDismiss = { confirmExit = false },
            destructive = true,
        )
    }
}

@Composable
private fun ConfigCard(state: FocusUiState, viewModel: FocusViewModel) {
    var title by rememberSaveable { mutableStateOf("") }
    var minutes by rememberSaveable { mutableIntStateOf(25) }
    var customMinutes by rememberSaveable { mutableStateOf("") }
    var purposeId by rememberSaveable { mutableStateOf<Long?>(null) }
    var taskId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showGoalPicker by remember { mutableStateOf(false) }
    var showTaskPicker by remember { mutableStateOf(false) }
    val purposeText = state.targets.firstOrNull { it.goal.id == purposeId }?.goal?.text
    val taskText = state.tasks.firstOrNull { it.id == taskId }?.title

    WaCard {
        Text("وقت التركيز", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
        Text("احمِ وقتك لتنجز ما يهم.", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)

        // Link to a goal (optional)
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Text("اربطها بهدف (اختياري)", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(purposeText ?: "بدون هدف", style = MaterialTheme.typography.bodyMedium, color = if (purposeText == null) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            TextButton(onClick = { showGoalPicker = true }) { Text(if (purposeId == null) "اختر هدفًا" else "تغيير") }
        }

        // Link to a task (optional)
        Text("أو اربطها بمهمة (اختياري)", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(taskText ?: "بدون مهمة", style = MaterialTheme.typography.bodyMedium, color = if (taskText == null) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            TextButton(onClick = { showTaskPicker = true }, enabled = state.tasks.isNotEmpty()) { Text(if (taskId == null) "اختر مهمة" else "تغيير") }
        }

        OutlinedTextField(
            value = title, onValueChange = { title = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("عنوان (اختياري)") }, singleLine = true, shape = MaterialTheme.shapes.medium,
        )
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Text("المدة", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 25, 45, 60).forEach { m ->
                FilterChip(
                    selected = minutes == m && customMinutes.isBlank(),
                    onClick = { minutes = m; customMinutes = "" },
                    label = { Text("${WaDates.formatNumber(m.toLong())} دقيقة") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = WaTheme.colors.surfaceSecondary, selectedLabelColor = MaterialTheme.colorScheme.primary),
                )
            }
        }
        OutlinedTextField(
            value = customMinutes,
            onValueChange = { customMinutes = it.filter { c -> c.isDigit() }.take(3) },
            label = { Text("مدة مخصّصة (دقائق)") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(WaTheme.spacing.md))
        val effectiveMinutes = customMinutes.toIntOrNull()?.takeIf { it > 0 } ?: minutes
        WaPrimaryButton(
            text = "ابدأ التركيز",
            onClick = { viewModel.start(title, effectiveMinutes, purposeId, taskId) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (showGoalPicker) {
        PurposePickerDialog(
            title = "اربط الجلسة بهدف",
            candidates = state.targets,
            selectedId = purposeId,
            onPick = { showGoalPicker = false; purposeId = it; if (it != null) taskId = null },
            onDismiss = { showGoalPicker = false },
            noneLabel = "بدون هدف",
            emptyText = "لا توجد أهداف بعد. أضفها من «غايتي».",
        )
    }
    if (showTaskPicker) {
        TaskPickerDialog(
            tasks = state.tasks,
            selectedId = taskId,
            onPick = { showTaskPicker = false; taskId = it; if (it != null) purposeId = null },
            onDismiss = { showTaskPicker = false },
        )
    }
}

@Composable
private fun TaskPickerDialog(
    tasks: List<com.wadhakkir.feature.tasks.data.TaskEntity>,
    selectedId: Long?,
    onPick: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اربط الجلسة بمهمة") },
        text = {
            Column {
                TextButton(onClick = { onPick(null) }) { Text("بدون مهمة") }
                tasks.take(50).forEach { t ->
                    TextButton(onClick = { onPick(t.id) }) {
                        Text(
                            t.title,
                            color = if (t.id == selectedId) MaterialTheme.colorScheme.primary else WaTheme.colors.textPrimary,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Composable
private fun RestrictionCard(restriction: FocusRestrictionState) {
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.Lock,
                contentDescription = null,
                tint = if (restriction.protecting && !restriction.released) MaterialTheme.colorScheme.primary else WaTheme.colors.textSecondary,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(WaTheme.spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        restriction.released -> "يومك في أمان"
                        restriction.protecting && restriction.remaining.isNotEmpty() -> "التطبيقات المشتتة محجوبة"
                        restriction.protecting -> "الحماية مفعّلة"
                        else -> "حماية يومك"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = WaTheme.colors.textPrimary,
                )
                val subtitle = when {
                    restriction.released -> "أُنجزت كل الالتزامات الإلزامية. استمتع بوقتك."
                    restriction.remaining.isEmpty() -> "أضف التزامات إلزامية من «يومي في أمان» لحجب التطبيقات المشتتة."
                    else -> "${restriction.requiredDone} من ${restriction.requiredTotal} مكتمل. المتبقي: ${restriction.remaining.joinToString(", ") { it.title }}"
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }
        }
    }
}
