package com.wadhakkir.feature.adhkar.ui.dhikrtap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme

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
                start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = WaTheme.spacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "intro") {
                WaCard {
                    Text("اختر ذكرًا تحبه، وضع هدفك إن أردت. العدّاد يسجّل الضغطات؛ الذِّكر في القلب واللسان.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WaTheme.colors.textSecondary)
                }
            }

            item(key = "dhikr_header") { SectionHeader("الذكر") }
            items(state.adhkar.size, key = { state.adhkar[it].id }) { index ->
                val d = state.adhkar[index]
                val selected = selectedId == d.id
                WaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(d.name, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                            Text("اليوم: ${d.progress}",
                                style = MaterialTheme.typography.labelMedium,
                                color = WaTheme.colors.textSecondary)
                        }
                        FilterChip(selected = selected, onClick = { selectedIdRaw = d.id },
                            label = { Text(if (selected) "محدَّد" else "اختَر") })
                    }
                }
            }

            item(key = "mode_header") { SectionHeader("الوضع") }
            item(key = "mode_chips") {
                Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                    listOf(
                        "free" to "حُر",
                        "t33" to "٣٣",
                        "t100" to "١٠٠",
                        "t500" to "٥٠٠",
                        "custom" to "مخصّص",
                    ).forEach { (key, label) ->
                        FilterChip(selected = modeKey == key, onClick = { modeKey = key }, label = { Text(label) })
                    }
                }
            }
            if (modeKey == "custom") {
                item(key = "custom_target") {
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { customText = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("هدفي") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "start") {
                Spacer(Modifier.height(WaTheme.spacing.sm))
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
                TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("إلغاء") }
            }
        }
    }
}
