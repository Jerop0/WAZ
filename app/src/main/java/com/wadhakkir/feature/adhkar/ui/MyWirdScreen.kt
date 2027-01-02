package com.wadhakkir.feature.adhkar.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.LimitedTextSize
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaRing
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaTabs
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.theme.FieldShape
import com.wadhakkir.core.designsystem.theme.WaNaskhStyle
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
    onOpenTasbih: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }

    WaScreen(
        title = "أذكاري الخاصة",
        onBack = onBack,
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            item(key = "summary") {
                val total = state.adhkar.count { it.target > 0 }
                val done = state.adhkar.count { DhikrCounter.isComplete(it.progress, it.target) }
                WaCard(label = "وردي اليوم", aside = "${WaDates.formatNumber(done.toLong())} من ${WaDates.formatNumber(total.toLong())}") {
                    WaProgressLine(done.toFloat() / total.coerceAtLeast(1), Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WaPrimaryButton(text = "ذكر جديد", onClick = { showAdd = true }, modifier = Modifier.weight(1f))
                        WaSecondaryButton(text = "إعادة ضبط", onClick = { viewModel.resetAll() }, modifier = Modifier.weight(1f))
                    }
                }
            }
            item(key = "tasbih") {
                WaRows { WaLinkRow("العدّاد", Modifier.testTag("open_tasbih"), about = "سبّح وعُدّ بضغطة، والعدد محفوظ", onClick = onOpenTasbih) }
            }

            if (state.adhkar.isEmpty()) {
                item(key = "empty") {
                    WaHint("لم تضف أذكارًا بعد. ابدأ بذكر واحد تحب أن تختم به يومك.")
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
    val complete = DhikrCounter.isComplete(dhikr.progress, dhikr.target)
    WaCard(label = periodLabel(dhikr.period), padding = CardPaddingWithActions) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(dhikr.name, style = WaNaskhStyle, color = WaTheme.colors.textPrimary)
                if (dhikr.target > 0) WaHint(if (complete) "اكتمل اليوم" else "الهدف ${WaDates.formatNumber(dhikr.target.toLong())}")
            }
            // One tap on the ring counts one.
            WaRing(
                if (dhikr.target > 0) dhikr.progress.toFloat() / dhikr.target else 0f, 76.dp, 5.dp, filled = true,
                modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "عُدّ مرة", onClick = onIncrement),
            ) {
                LimitedTextSize(1.2f) {
                    Text(WaDates.formatNumber(dhikr.progress.toLong()), style = MaterialTheme.typography.titleLarge, color = if (complete) WaTheme.colors.accent else WaTheme.colors.textPrimary)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            WaTextAction("+١", onIncrement)
            WaTextAction("إعادة", onReset)
            WaTextAction("حذف", onDelete)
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
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الذكر") }, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("الهدف") }, shape = FieldShape, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                WaTabs(DhikrPeriod.entries.map { periodLabel(it.name) }, period.ordinal) { period = DhikrPeriod.entries[it] }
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
        containerColor = WaTheme.colors.card,
    )
}

private fun periodLabel(periodName: String): String = when (periodName) {
    DhikrPeriod.MORNING.name -> "صباح"
    DhikrPeriod.EVENING.name -> "مساء"
    else -> "عام"
}
