package com.wadhakkir.feature.adhkar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaStepsProgress
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.adhkar.data.DhikrEntity
import com.wadhakkir.feature.adhkar.data.DhikrPeriod
import com.wadhakkir.feature.adhkar.data.DhikrRepository
import com.wadhakkir.feature.adhkar.domain.DhikrCounter
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MyWirdState(
    val adhkar: List<DhikrEntity> = emptyList(),
    val today: Long = WaDates.todayEpochDay(),
)

class MyWirdViewModel(
    private val repository: DhikrRepository,
) : ViewModel() {

    val state: StateFlow<MyWirdState> = repository.observeActive(WaDates.todayEpochDay())
        .map { MyWirdState(adhkar = it, today = WaDates.todayEpochDay()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MyWirdState())

    fun increment(id: Long, delta: Int = 1) {
        viewModelScope.launch { repository.increment(id, delta, state.value.today) }
    }

    fun reset(id: Long) {
        viewModelScope.launch { repository.reset(id, state.value.today) }
    }

    fun resetAll() {
        viewModelScope.launch { repository.resetAll(state.value.today) }
    }

    fun addDhikr(name: String, target: Int, period: DhikrPeriod) {
        viewModelScope.launch { repository.add(name, target, period) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }
}

@Composable
fun MyWirdScreen(
    viewModel: MyWirdViewModel,
    onBack: () -> Unit,
    onOpenDhikrTap: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }

    WaScreen(
        title = "وردي",
        onBack = onBack,
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "summary") {
                WaCard {
                    val total = state.adhkar.count { it.target > 0 }
                    val done = state.adhkar.count { DhikrCounter.isComplete(it.progress, it.target) }
                    Text("أُنجز ${WaDates.formatNumber(done.toLong())} من ${WaDates.formatNumber(total.toLong())} أذكار", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    WaStepsProgress(done, total, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                        WaPrimaryButton(text = "ذكر جديد", onClick = { showAdd = true }, modifier = Modifier.weight(1f))
                        WaSecondaryButton(text = "إعادة ضبط", onClick = { viewModel.resetAll() }, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    WaSecondaryButton(text = "لعبة الذكر", onClick = onOpenDhikrTap, modifier = Modifier.fillMaxWidth())
                }
            }

            if (state.adhkar.isEmpty()) {
                item(key = "empty") {
                    WaCard {
                        Text(
                            "لم تضف أذكارًا بعد. ابدأ بذكر واحد تحب أن تختم به يومك.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WaTheme.colors.textSecondary,
                        )
                    }
                }
            }

            items(state.adhkar.size, key = { state.adhkar[it].id }) { index ->
                val dhikr = state.adhkar[index]
                DhikrCounterCard(
                    dhikr = dhikr,
                    onIncrement = { viewModel.increment(dhikr.id) },
                    onReset = { viewModel.reset(dhikr.id) },
                    onDelete = { viewModel.delete(dhikr.id) },
                )
            }
        }
    }

    if (showAdd) {
        AddDhikrDialog(
            onConfirm = { name, target, period ->
                viewModel.addDhikr(name, target, period)
                showAdd = false
            },
            onDismiss = { showAdd = false },
        )
    }
}

@Composable
private fun DhikrCounterCard(
    dhikr: DhikrEntity,
    onIncrement: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
) {
    WaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(dhikr.name, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                Text(
                    periodLabel(dhikr.period),
                    style = MaterialTheme.typography.labelMedium,
                    color = WaTheme.colors.textSecondary,
                )
                if (dhikr.target > 0) {
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    WaStepsProgress(dhikr.progress, dhikr.target, Modifier.fillMaxWidth())
                }
            }
            Spacer(Modifier.size(WaTheme.spacing.sm))
            Box(
                Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(if (DhikrCounter.isComplete(dhikr.progress, dhikr.target)) WaTheme.colors.accent else WaTheme.colors.surfaceSecondary)
                    .clickable { onIncrement() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    WaDates.formatNumber(dhikr.progress.toLong()),
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (DhikrCounter.isComplete(dhikr.progress, dhikr.target)) WaTheme.colors.onAccent else WaTheme.colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
            TextButton(onClick = onIncrement) { Text("+١") }
            TextButton(onClick = onReset) { Text("إعادة") }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Close, contentDescription = "حذف") }
        }
    }
}

@Composable
private fun AddDhikrDialog(
    onConfirm: (String, Int, DhikrPeriod) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("100") }
    var period by remember { mutableStateOf(DhikrPeriod.ANY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ذكر جديد", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الذكر") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("الهدف") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                    DhikrPeriod.entries.forEach { p ->
                        val selected = period == p
                        TextButton(onClick = { period = p }) {
                            Text(
                                periodLabel(p.name),
                                color = if (selected) MaterialTheme.colorScheme.primary else WaTheme.colors.textSecondary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val t = target.toIntOrNull() ?: 100
                    if (name.isNotBlank()) onConfirm(name, t.coerceAtLeast(1), period)
                },
            ) { Text("إضافة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

private fun periodLabel(periodName: String): String = when (periodName) {
    DhikrPeriod.MORNING.name -> "صباح"
    DhikrPeriod.EVENING.name -> "مساء"
    else -> "عام"
}
