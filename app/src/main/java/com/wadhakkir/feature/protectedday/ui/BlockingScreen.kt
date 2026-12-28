package com.wadhakkir.feature.protectedday.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaConfirmDialog
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaStepsProgress
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.protectedday.domain.Commitment
import com.wadhakkir.feature.protectedday.domain.ProtectedDay
import com.wadhakkir.feature.protectedday.domain.ProtectedDayPlan
import com.wadhakkir.feature.protectedday.domain.Requirement

/**
 * Blocking gate shown when the user tries to open a restricted app.
 *
 * Arabic-first RTL. Lists the remaining required commitments, shows progress, and
 * offers a direct action to continue the next commitment or use emergency exit.
 */
@Composable
fun BlockingScreen(
    plan: ProtectedDayPlan?,
    whatsAppException: Boolean,
    onContinue: () -> Unit,
    onEmergencyExit: (minutes: Int) -> Unit,
) {
    var showEmergencyDialog by remember { mutableStateOf(false) }
    val remaining = plan?.let { ProtectedDay.requiredRemaining(it) } ?: emptyList()
    val requiredTotal = plan?.let { ProtectedDay.requiredTotal(it) } ?: 0
    val requiredDone = plan?.let { ProtectedDay.requiredDone(it) } ?: 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WaTheme.spacing.screenGutter, vertical = WaTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = WaTheme.spacing.lg),
        )

        Text(
            text = "يومك محمي",
            style = MaterialTheme.typography.headlineMedium,
            color = WaTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
        )

        Text(
            text = "أكمل التزاماتك المطلوبة لفتح التطبيقات المقيدة.",
            style = MaterialTheme.typography.bodyLarge,
            color = WaTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )

        if (remaining.isNotEmpty()) {
            WaCard {
                SectionHeader("التزاماتك المتبقية")
                Spacer(Modifier.height(WaTheme.spacing.sm))
                WaStepsProgress(done = requiredDone, total = requiredTotal)
                Spacer(Modifier.height(WaTheme.spacing.sm))
                remaining.forEachIndexed { index, commitment ->
                    if (index > 0) HorizontalDivider(color = WaTheme.colors.border)
                    CommitmentRow(commitment)
                }
            }
        }

        if (whatsAppException) {
            Text(
                text = "واتساب مستثنى من الحظر حسب إعداداتك.",
                style = MaterialTheme.typography.bodySmall,
                color = WaTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.weight(1f))

        WaPrimaryButton(
            text = "متابعة التزامي التالي",
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth(),
        )

        WaSecondaryButton(
            text = "خروج طوارئ (٣٠ دقيقة)",
            onClick = { showEmergencyDialog = true },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (showEmergencyDialog) {
        WaConfirmDialog(
            title = "خروج طوارئ",
            body = "سيُفتح التصفح لمدة ٣٠ دقيقة فقط. استخدمه فقط عند الضرورة، ثم عُد لإنجاز التزاماتك.",
            confirmLabel = "تأكيد الخروج",
            onConfirm = {
                showEmergencyDialog = false
                onEmergencyExit(30)
            },
            onDismiss = { showEmergencyDialog = false },
        )
    }
}

@Composable
private fun CommitmentRow(commitment: Commitment) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = WaTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = commitment.title,
                style = MaterialTheme.typography.bodyLarge,
                color = WaTheme.colors.textPrimary,
            )
            Text(
                text = when (commitment.requirement) {
                    Requirement.REQUIRED -> "مطلوب • ${progressText(commitment)}"
                    Requirement.OPTIONAL -> "اختياري • ${progressText(commitment)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = WaTheme.colors.textSecondary,
            )
        }
    }
}

private fun progressText(commitment: Commitment): String {
    val unit = when (commitment.unit) {
        com.wadhakkir.feature.protectedday.domain.CommitmentUnit.MINUTES -> "دقيقة"
        com.wadhakkir.feature.protectedday.domain.CommitmentUnit.PAGES -> "صفحة"
        com.wadhakkir.feature.protectedday.domain.CommitmentUnit.COUNT -> ""
    }
    val done = WaDates.formatNumber(commitment.progress.toLong())
    val total = WaDates.formatNumber(commitment.target.toLong())
    return if (unit.isEmpty()) "$done / $total" else "$done / $total $unit"
}
