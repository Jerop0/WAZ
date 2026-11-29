package com.wadhakkir.feature.protectedday.ui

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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import com.wadhakkir.core.designsystem.component.WaConfirmDialog
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaStepsProgress
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.protectedday.domain.Commitment
import com.wadhakkir.feature.protectedday.domain.CommitmentKind
import com.wadhakkir.feature.protectedday.domain.Commitment
import com.wadhakkir.feature.protectedday.domain.CommitmentKindUnit
import com.wadhakkir.feature.protectedday.domain.ProtectedStatus
import com.wadhakkir.feature.protectedday.domain.Requirement

@Composable
fun TodayCommitmentsScreen(
    viewModel: TodayCommitmentsViewModel,
    onOpenSettings: () -> Unit,
    onEditTemplate: () -> Unit,
    onCarryForward: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    WaScreen(
        title = "يومي في أمان",
        snackbarHostState = snackbar,
        actions = {
            IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "الإعدادات") }
        },
    ) { padding ->
        if (state.loading) { WaLoading(Modifier.fillMaxSize().padding(padding)); return@WaScreen }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "status") { StatusCard(state.status, state.nowMinute, viewModel::setActive, viewModel::emergencyExit) }

            if (state.status.requiredTotal > 0) {
                item(key = "progress") {
                    WaCard {
                        WaStepsProgress(
                            done = state.status.requiredDone,
                            total = state.status.requiredTotal,
                            Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (state.status.remaining.isNotEmpty()) {
                item(key = "requiredHeader") { SectionHeader("الالتزامات الإلزامية") }
                items(state.status.remaining, key = { it.id }) { commitment ->
                    CommitmentRow(
                        commitment = commitment,
                        onAddProgress = { viewModel.addProgress(commitment.id, it) },
                        onToggleDone = { viewModel.setDone(commitment.id, it) },
                    )
                }
            }

            if (state.status.optionalRemaining.isNotEmpty()) {
                item(key = "optionalHeader") { SectionHeader("الالتزامات الاختيارية") }
                items(state.status.optionalRemaining, key = { it.id }) { commitment ->
                    CommitmentRow(
                        commitment = commitment,
                        onAddProgress = { viewModel.addProgress(commitment.id, it) },
                        onToggleDone = { viewModel.setDone(commitment.id, it) },
                    )
                }
            }

            if (state.status.remaining.isEmpty() && state.status.optionalRemaining.isEmpty()) {
                item(key = "allDone") {
                    WaCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = WaTheme.colors.success,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.size(WaTheme.spacing.md))
                            Column {
                                Text("أحسنت، أنجزت كل الالتزامات", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                                Text("يومك في أمان مكتمل. يمكنك تعديل القالب متى أردت.", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                            }
                        }
                    }
                }
            }

            item(key = "links") {
                WaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionHeader("القالب", Modifier.weight(1f))
                        TextButton(onClick = onEditTemplate) { Icon(Icons.Outlined.Edit, contentDescription = null); Text(" تعديل") }
                    }
                    HorizontalDivider(color = WaTheme.colors.border)
                    TextButton(onClick = onCarryForward, modifier = Modifier.fillMaxWidth()) {
                        Text("مراجعة ما تبقّى من الأمس")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(
    status: ProtectedStatus,
    nowMinute: Int,
    onToggleActive: (Boolean) -> Unit,
    onEmergencyExit: () -> Unit,
) {
    var confirmExit by remember { androidx.compose.runtime.mutableStateOf(false) }

    WaCard {
        Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = if (status.active) MaterialTheme.colorScheme.primary else WaTheme.colors.textSecondary,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(Modifier.size(WaTheme.spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            status.released -> "يومك أصبح في أمان"
                            status.restricting -> "التطبيقات المشتتة محجوبة"
                            status.active -> "الحماية مفعّلة لاحقًا"
                            else -> "الحماية متوقفة"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = WaTheme.colors.textPrimary,
                    )
                    Text(
                        when {
                            status.released -> "أُنجزت كل الالتزامات الإلزامية. استمتع بوقتك."
                            status.restricting -> "أنجز الالتزامات الإلزامة لإطلاق الجهاز."
                            status.active -> "ستبدأ الحماية تلقائيًا عند موعد البدء."
                            else -> "فعّل الحماية لحماية يومك من التشتيت."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = WaTheme.colors.textSecondary,
                    )
                }
                Switch(checked = status.active, onCheckedChange = onToggleActive)
            }

            if (!status.released) {
                HorizontalDivider(color = WaTheme.colors.border)
                OutlinedButton(
                    onClick = { confirmExit = true },
                    modifier = Modifier.fillMaxWidth(),
                    border = androidx.compose.foundation.BorderStroke(1.dp, WaTheme.colors.error),
                ) {
                    Text("خروج طارئ (10 دقائق)", color = WaTheme.colors.error)
                }
            }
        }
    }
    if (confirmExit) {
        WaConfirmDialog(
            title = "خروج طارئ؟",
            body = "سيُطلق الجهاز لمدة 10 دقائق فقط. استخدمه في الحالات الضرورية.",
            confirmLabel = "إطلاق مؤقت",
            onConfirm = { confirmExit = false; onEmergencyExit() },
            onDismiss = { confirmExit = false },
            destructive = true,
        )
    }
}

@Composable
private fun CommitmentRow(
    commitment: Commitment,
    onAddProgress: (Int) -> Unit,
    onToggleDone: (Boolean) -> Unit,
) {
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { onToggleDone(!commitment.isComplete) }) {
                Icon(
                    if (commitment.isComplete) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = if (commitment.isComplete) "تم" else "تحديد الإنجاز",
                    tint = if (commitment.isComplete) WaTheme.colors.success else WaTheme.colors.textSecondary,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    commitment.title.ifBlank { "التزام بدون عنوان" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (commitment.isComplete) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary,
                )
                Text(
                    "${progressLabel(commitment)} ${kindLabel(commitment.kind)} · ${requirementLabel(commitment.requirement)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = WaTheme.colors.textSecondary,
                )
            }
            when (commitment.unit) {
                CommitmentUnit.COUNT, CommitmentUnit.PAGES -> {
                    IconButton(onClick = { onAddProgress(1) }, enabled = !commitment.isComplete) {
                        Text("+1", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
                CommitmentUnit.MINUTES -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(5, 15, 30).forEach { minutes ->
                            TextButton(
                                onClick = { onAddProgress(minutes) },
                                enabled = !commitment.isComplete,
                            ) {
                                Text("+${WaDates.formatNumber(minutes.toLong())}")
                            }
                        }
                    }
                }
            }
        }
        if (commitment.target > 1) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            LinearProgressIndicator(
                progress = { (commitment.progress.toFloat() / commitment.target.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small),
                color = if (commitment.isComplete) WaTheme.colors.success else MaterialTheme.colorScheme.primary,
                trackColor = WaTheme.colors.surfaceSecondary,
            )
        }
    }
}

private fun progressLabel(commitment: Commitment): String {
    val unit = unitLabel(commitment.unit)
    return "${WaDates.formatNumber(commitment.progress.toLong())} / ${WaDates.formatNumber(commitment.target.toLong())} $unit"
}

private fun requirementLabel(requirement: Requirement): String = when (requirement) {
    Requirement.REQUIRED -> "إلزامي"
    Requirement.OPTIONAL -> "اختياري"
}

private fun kindLabel(kind: CommitmentKind): String = when (kind) {
    CommitmentKind.PRAYER -> "صلاة"
    CommitmentKind.QURAN -> "قرآن"
    CommitmentKind.ADHKAR -> "أذكار"
    CommitmentKind.LEARNING -> "تعلم"
    CommitmentKind.READING -> "قراءة"
    CommitmentKind.TASK -> "مهمة"
    CommitmentKind.GOAL -> "هدف"
    CommitmentKind.REVIEW -> "مراجعة"
    CommitmentKind.CUSTOM -> "مخصص"
}

private fun unitLabel(unit: CommitmentUnit): String = when (unit) {
    CommitmentUnit.COUNT -> "مرة"
    CommitmentUnit.MINUTES -> "دقيقة"
    CommitmentUnit.PAGES -> "صفحة"
}
