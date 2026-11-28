package com.wadhakkir.feature.purpose.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme

/**
 * "Why am I here?" — set the life purpose and today's primary objective.
 * This is the onboarding/setup entry to the MY PURPOSE system. The full purpose
 * hierarchy editor (annual/monthly/weekly) is a follow-on task (EPIC-E04).
 */
@Composable
fun PurposeSetupScreen(
    viewModel: PurposeViewModel,
    onDone: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var life by rememberSaveable(state.lifePurpose?.id) { mutableStateOf(state.lifePurpose?.text ?: "") }
    var daily by rememberSaveable(state.dailyPurpose?.id) { mutableStateOf(state.dailyPurpose?.text ?: "") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(WaTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
    ) {
        Text("لماذا أنا هنا؟", style = MaterialTheme.typography.headlineMedium, color = WaTheme.colors.textPrimary)
        Text(
            "اكتب جملة واحدة تكفي. يمكنك تعديلها في أي وقت.",
            style = MaterialTheme.typography.bodyMedium,
            color = WaTheme.colors.textSecondary,
        )

        Spacer(Modifier.height(WaTheme.spacing.xs))

        SectionHeader("هدفي في الحياة")
        OutlinedTextField(
            value = life,
            onValueChange = { life = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("مثال: أريد أن أكون إنساناً نافعاً") },
            shape = MaterialTheme.shapes.medium,
            minLines = 2,
        )

        SectionHeader("هدف اليوم")
        OutlinedTextField(
            value = daily,
            onValueChange = { daily = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("مثال: لا يمر اليوم دون وردي من القرآن") },
            shape = MaterialTheme.shapes.medium,
            minLines = 2,
        )

        Spacer(Modifier.height(WaTheme.spacing.sm))

        WaPrimaryButton(
            text = "حفظ",
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (life.isNotBlank()) viewModel.setLifePurpose(life)
                if (daily.isNotBlank()) viewModel.setDailyPurpose(daily)
                onDone()
            },
        )
        WaSecondaryButton(text = "رجوع", modifier = Modifier.fillMaxWidth(), onClick = onDone)
    }
}
