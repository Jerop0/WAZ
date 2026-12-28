package com.wadhakkir.feature.adhkar.ui.dhikrtap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaRadioRow
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaTabs
import com.wadhakkir.core.designsystem.theme.FieldShape
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates

/** Picks a dhikr and a mode, then hands them to the game screen. */
@Composable
fun DhikrTapEntryScreen(
    viewModel: DhikrTapEntryViewModel,
    onStart: (dhikrId: Long, modeKey: String, customTarget: Int?) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Preserve the user's last-chosen dhikr, mode and custom target across process death
    // and configuration change. Long? uses -1 as a sentinel so it is Bundle-safe.
    var selectedIdRaw by rememberSaveable { mutableStateOf(-1L) }
    val selectedId: Long? = selectedIdRaw.takeIf { it > 0L }
    var modeKey by rememberSaveable { mutableStateOf("free") } // free | t33 | t100 | t500 | custom
    var customText by rememberSaveable { mutableStateOf("") }

    WaScreen(title = "لعبة الذكر", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(
                start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = 4.dp, bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            item(key = "intro") { WaHint("اختر ذكرًا تحبه، وضع هدفك إن أردت. العدّاد يسجّل الضغطات؛ الذِّكر في القلب واللسان.") }

            item(key = "dhikr_header") { SectionHeader("الذكر") }
            item(key = "dhikr") {
                if (state.adhkar.isNotEmpty()) WaRows(Modifier.selectableGroup()) {
                    state.adhkar.forEach { d ->
                        WaRadioRow(d.name, selectedId == d.id, about = "اليوم: ${WaDates.formatNumber(d.progress.toLong())}") { selectedIdRaw = d.id }
                    }
                }
            }

            item(key = "mode_header") { SectionHeader("الوضع") }
            item(key = "mode_chips") {
                val modes = listOf("free" to "حُر", "t33" to "٣٣", "t100" to "١٠٠", "t500" to "٥٠٠", "custom" to "مخصّص")
                WaTabs(modes.map { it.second }, modes.indexOfFirst { it.first == modeKey }) { modeKey = modes[it].first }
            }
            if (modeKey == "custom") {
                item(key = "custom_target") {
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { customText = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("هدفي") },
                        shape = FieldShape, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "start") {
                val customTarget = customText.toIntOrNull()?.takeIf { it > 0 }
                val canStart = selectedId != null && (modeKey != "custom" || customTarget != null)
                WaPrimaryButton(
                    text = "ابدأ",
                    enabled = canStart,
                    onClick = {
                        val id = selectedId ?: return@WaPrimaryButton
                        onStart(id, modeKey, if (modeKey == "custom") customTarget else null)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                WaSecondaryButton("إلغاء", onClick = onBack, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            }
        }
    }
}
