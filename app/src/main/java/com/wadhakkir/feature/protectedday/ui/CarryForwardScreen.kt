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
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.protectedday.domain.Commitment
import com.wadhakkir.feature.protectedday.domain.CommitmentUnit

@Composable
fun CarryForwardScreen(viewModel: CarryForwardViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    WaScreen(
        title = "نقل الالتزامات",
        onBack = onBack,
        snackbarHostState = snackbar,
    ) { padding ->
        if (state.loading) { WaLoading(Modifier.fillMaxSize().padding(padding)); return@WaScreen }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            item(key = "intro") {
                Text(
                    "اختر الالتزامات الإلزامية التي لم تُنجز يوم ${viewModel.dayLabel(state.fromDay)} لتنتقل إلى يوم ${viewModel.dayLabel(state.toDay)}. ما لم تختره لن يُنقل تلقائيًا.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaTheme.colors.textSecondary,
                )
            }

            if (state.items.isEmpty()) {
                item(key = "empty") {
                    WaCard {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(WaTheme.spacing.lg)) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = WaTheme.colors.success,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(Modifier.height(WaTheme.spacing.sm))
                            Text("لا يوجد شيء للنقل", style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                            Text("كل الالتزامات الإلزامية السابقة مكتملة أو لم يكن هناك التزامات.", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary, textAlign = TextAlign.Center)
                        }
                    }
                }
            } else {
                item(key = "header") { SectionHeader("الالتزامات المتبقية") }
                items(state.items, key = { it.commitment.id }) { item ->
                    CarryRow(
                        item = item,
                        onToggle = { viewModel.toggle(item.commitment.id) },
                    )
                }

                item(key = "action") {
                    WaPrimaryButton(
                        text = "نقل المختار إلى اليوم",
                        onClick = { viewModel.carryForward(onBack) },
                        enabled = state.items.any { it.selected },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CarryRow(item: CarryItem, onToggle: () -> Unit) {
    val commitment = item.commitment
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Checkbox(checked = item.selected, onCheckedChange = { onToggle() })
            Column(Modifier.weight(1f)) {
                Text(
                    commitment.title.ifBlank { "التزام بدون عنوان" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = WaTheme.colors.textPrimary,
                )
                Text(
                    carryMeta(commitment),
                    style = MaterialTheme.typography.labelSmall,
                    color = WaTheme.colors.textSecondary,
                )
            }
            if (commitment.progress > 0) {
                Icon(
                    Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = WaTheme.colors.warning,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (commitment.target > 1) {
            Spacer(Modifier.height(WaTheme.spacing.sm))
            HorizontalDivider(color = WaTheme.colors.border)
            Spacer(Modifier.height(WaTheme.spacing.sm))
            Text(
                "التقدم الحالي: ${WaDates.formatNumber(commitment.progress.toLong())} من ${WaDates.formatNumber(commitment.target.toLong())} ${unitLabel(commitment.unit)}",
                style = MaterialTheme.typography.bodySmall,
                color = WaTheme.colors.textSecondary,
            )
        }
    }
}

private fun carryMeta(commitment: Commitment): String {
    val kind = when (commitment.kind) {
        com.wadhakkir.feature.protectedday.domain.CommitmentKind.PRAYER -> "صلاة"
        com.wadhakkir.feature.protectedday.domain.CommitmentKind.QURAN -> "قرآن"
        com.wadhakkir.feature.protectedday.domain.CommitmentKind.ADHKAR -> "أذكار"
        com.wadhakkir.feature.protectedday.domain.CommitmentKind.LEARNING -> "تعلم"
        com.wadhakkir.feature.protectedday.domain.CommitmentKind.READING -> "قراءة"
        com.wadhakkir.feature.protectedday.domain.CommitmentKind.TASK -> "مهمة"
        com.wadhakkir.feature.protectedday.domain.CommitmentKind.GOAL -> "هدف"
        com.wadhakkir.feature.protectedday.domain.CommitmentKind.REVIEW -> "مراجعة"
        com.wadhakkir.feature.protectedday.domain.CommitmentKind.CUSTOM -> "مخصص"
    }
    return "$kind · الهدف: ${WaDates.formatNumber(commitment.target.toLong())} ${unitLabel(commitment.unit)}"
}

private fun unitLabel(unit: CommitmentUnit): String = when (unit) {
    CommitmentUnit.COUNT -> "مرة"
    CommitmentUnit.MINUTES -> "دقيقة"
    CommitmentUnit.PAGES -> "صفحة"
}
