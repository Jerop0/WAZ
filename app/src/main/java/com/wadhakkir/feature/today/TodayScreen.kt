package com.wadhakkir.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.purpose.ui.PurposeViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * TODAY dashboard (Phase 1 slice). Shows the daily purpose card driven by real
 * persisted data. Worship checklist, next-activity, and focus status cards are
 * stubbed as follow-on tasks (TASK-008 extensions) and intentionally not faked.
 */
@Composable
fun TodayScreen(
    viewModel: PurposeViewModel,
    onEditPurpose: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dateLabel = remember_dateLabel()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(WaTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
    ) {
        Text(
            text = "السلام عليكم",
            style = MaterialTheme.typography.headlineMedium,
            color = WaTheme.colors.textPrimary,
        )
        Text(
            text = dateLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = WaTheme.colors.textSecondary,
        )

        Spacer(Modifier.height(WaTheme.spacing.xs))

        // Daily purpose card — the heart of the Today screen.
        WaCard {
            Text(
                text = "تذكّر لماذا بدأت",
                style = MaterialTheme.typography.titleMedium,
                color = WaTheme.colors.accent,
            )
            Spacer(Modifier.height(WaTheme.spacing.sm))
            val daily = state.dailyPurpose?.text
            val life = state.lifePurpose?.text
            if (daily == null && life == null) {
                Text(
                    text = "لم تحدّد هدفك بعد. ابدأ بتحديد سبب رحلتك.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = WaTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(WaTheme.spacing.md))
                WaPrimaryButton(text = "حدّد هدفي", onClick = onEditPurpose)
            } else {
                if (life != null) {
                    Text("هدفي في الحياة", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary)
                    Text(life, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                }
                if (daily != null) {
                    Text("هدف اليوم", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary)
                    Text(daily, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                    Spacer(Modifier.height(WaTheme.spacing.md))
                }
                WaPrimaryButton(text = "تعديل الهدف", onClick = onEditPurpose)
            }
        }

        // Honest placeholder cards for Phase-1-adjacent content not yet built.
        StubCard(title = "النشاط التالي", body = "سيظهر هنا نشاطك القادم بعد بناء محرّك الأنشطة (EPIC-E07).")
        StubCard(title = "عباداتي اليوم", body = "قائمة العبادات اليومية قيد الإنشاء (EPIC-E13/E14).")
        StubCard(title = "التركيز", body = "حالة جلسة التركيز ستظهر هنا (TASK-010..014).")
    }
}

@Composable
private fun StubCard(title: String, body: String) {
    WaCard {
        Text(title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = WaTheme.colors.textSecondary,
            textAlign = TextAlign.Start,
        )
    }
}

@Composable
private fun remember_dateLabel(): String {
    val fmt = SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar"))
    return fmt.format(Date())
}
