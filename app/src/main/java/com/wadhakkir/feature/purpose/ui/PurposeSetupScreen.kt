package com.wadhakkir.feature.purpose.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme

/**
 * "Why am I here?" — set the life purpose and today's primary objective.
 *
 * Save UX (fix for issue #1): the save is idempotent (updates the canonical record,
 * no duplicates) and the screen WAITS for the write to succeed before navigating.
 * Duplicate taps are ignored while saving; on failure the draft text is kept and an
 * Arabic error is shown.
 */
@Composable
fun PurposeSetupScreen(
    viewModel: PurposeViewModel,
    onDone: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val saveState by viewModel.saveState.collectAsStateWithLifecycle()

    var life by rememberSaveable(state.lifePurpose?.id) { mutableStateOf(state.lifePurpose?.text ?: "") }
    var daily by rememberSaveable(state.dailyPurpose?.id) { mutableStateOf(state.dailyPurpose?.text ?: "") }

    val isSaving = saveState is SaveState.Saving

    // Navigate away ONLY after a successful save; then reset the state.
    LaunchedEffect(saveState) {
        if (saveState is SaveState.Success) {
            viewModel.clearSaveState()
            onDone()
        }
    }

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
            enabled = !isSaving,
            placeholder = { Text("مثال: أريد أن أكون إنساناً نافعاً") },
            shape = MaterialTheme.shapes.medium,
            minLines = 2,
        )

        SectionHeader("هدف اليوم")
        OutlinedTextField(
            value = daily,
            onValueChange = { daily = it },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isSaving,
            placeholder = { Text("مثال: لا يمر اليوم دون وردي من القرآن") },
            shape = MaterialTheme.shapes.medium,
            minLines = 2,
        )

        (saveState as? SaveState.Error)?.let { err ->
            Text(
                text = err.messageAr,
                style = MaterialTheme.typography.bodyMedium,
                color = WaTheme.colors.error,
            )
        }

        Spacer(Modifier.height(WaTheme.spacing.sm))

        if (isSaving) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                Spacer(Modifier.size(WaTheme.spacing.sm))
                Text("جارٍ الحفظ…", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
            }
        } else {
            WaPrimaryButton(
                text = "حفظ",
                modifier = Modifier.fillMaxWidth(),
                enabled = true,
                onClick = { viewModel.saveSetup(life, daily) },
            )
            WaSecondaryButton(
                text = "رجوع",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    viewModel.clearSaveState() // cancel: writes nothing
                    onDone()
                },
            )
        }
    }
}
