@file:OptIn(ExperimentalLayoutApi::class)

package com.wadhakkir.feature.availability.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaConfirmDialog
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.availability.data.AvailabilityRepository
import com.wadhakkir.feature.availability.domain.WeeklyAvailability
import com.wadhakkir.feature.tasks.domain.Weekdays
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek

data class AvailabilityUiState(
    val loading: Boolean = true,
    val availability: WeeklyAvailability = WeeklyAvailability(),
    val settings: AppSettings = AppSettings(),
)

class AvailabilityViewModel(
    private val repo: AvailabilityRepository,
    settings: Flow<AppSettings>,
) : ViewModel() {
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    val state: StateFlow<AvailabilityUiState> = combine(repo.observe(), settings) { a, s ->
        AvailabilityUiState(false, a, s)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AvailabilityUiState())

    fun toggle(day: DayOfWeek, hour: Int) = viewModelScope.launch { runCatching { repo.toggle(day.value, hour) } }
    fun clearDay(day: DayOfWeek) = viewModelScope.launch { runCatching { repo.clearDay(day.value) }.onSuccess { _message.value = "أُفرغ اليوم" } }
    fun clearAll() = viewModelScope.launch { runCatching { repo.clearAll() }.onSuccess { _message.value = "أُفرغت كل الأوقات" } }
}

private fun hourLabel(h: Int) = WaDates.digits("%02d".format(h))

@Composable
fun AvailabilityScreen(viewModel: AvailabilityViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmClearAll by remember { mutableStateOf(false) }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    val days = Weekdays.ordered(state.settings.firstDayOfWeek)
    val use24 = state.settings.use24hTime
    fun fmtHour(h: Int) = if (use24) WaDates.digits("%02d:00".format(h % 24)) else {
        val hh = if (h % 12 == 0) 12 else h % 12; "${WaDates.formatNumber(hh.toLong())} ${if (h < 12 || h == 24) "ص" else "م"}"
    }

    WaScreen(
        title = "أوقات فراغي",
        onBack = onBack,
        snackbarHostState = snackbar,
        actions = { IconButton(onClick = { confirmClearAll = true }) { Icon(Icons.Outlined.DeleteSweep, contentDescription = "إفراغ الكل") } },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(WaTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "intro") {
                Text(
                    "حدّد الساعات التي تكون فيها عادةً متفرغًا خلال الأسبوع. اضغط على الساعة لتحديدها، واضغط مرة أخرى لإزالتها. ما لا تحدّده لا يُعتبر وقت فراغ.",
                    style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                )
            }
            items(days, key = { it.value }) { day ->
                WaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionHeader(WaDates.weekdayFullAr(day), Modifier.weight(1f))
                        if (state.availability.hoursOf(day).isNotEmpty()) {
                            TextButton(onClick = { viewModel.clearDay(day) }) { Text("إفراغ اليوم") }
                        }
                    }
                    val ranges = state.availability.rangesOf(day)
                    Text(
                        if (ranges.isEmpty()) "لا ساعات محددة"
                        else ranges.joinToString("، ") { WeeklyAvailability.formatRange(it, ::fmtHour) },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (ranges.isEmpty()) WaTheme.colors.textSecondary else MaterialTheme.colorScheme.primary,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = WaTheme.spacing.xs)) {
                        for (h in 0..23) {
                            val on = state.availability.isAvailable(day, h)
                            Box(
                                Modifier.size(44.dp).clip(MaterialTheme.shapes.small)
                                    .background(if (on) WaTheme.colors.accent else WaTheme.colors.surfaceSecondary)
                                    .clickable { viewModel.toggle(day, h) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    hourLabel(h),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (on) MaterialTheme.colorScheme.onPrimary else WaTheme.colors.textSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClearAll) {
        WaConfirmDialog(
            title = "إفراغ كل أوقات الفراغ؟",
            body = "سيُزال كل ما حددته في الأسبوع. لن تتأثر مهامك المجدولة.",
            confirmLabel = "إفراغ",
            onConfirm = { confirmClearAll = false; viewModel.clearAll() },
            onDismiss = { confirmClearAll = false },
            destructive = true,
        )
    }
}
