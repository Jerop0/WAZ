package com.wadhakkir.feature.adhkar.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.LimitedTextSize
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaRing
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaTabs
import com.wadhakkir.core.designsystem.component.waCard
import com.wadhakkir.core.designsystem.theme.WaNaskhStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.adhkar.data.DhikrEntity
import com.wadhakkir.feature.adhkar.data.DhikrRepository
import com.wadhakkir.feature.adhkar.data.TasbihStore
import com.wadhakkir.feature.adhkar.domain.Tasbih
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class TasbihState(val tasbih: Tasbih = Tasbih(), val names: List<String> = Tasbih.NAMES)

/** The counter. A dhikr that is also in «أذكاري الخاصة» is counted there too, for today. */
class TasbihViewModel(private val repository: DhikrRepository, private val store: TasbihStore) : ViewModel() {
    private val own: StateFlow<List<DhikrEntity>> = repository.observeActive(WaDates.todayEpochDay()).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** One after the other: two quick presses read the same number otherwise, and one of them was lost. */
    private val writing = Mutex()

    val state: StateFlow<TasbihState> = combine(store.state, own) { t, o -> stateOf(t, o) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), stateOf(store.state.value, emptyList()))

    private fun stateOf(t: Tasbih, own: List<DhikrEntity>) = TasbihState(t, Tasbih.names(own.map { it.name }, t.name))

    /** @return the counter after this press. */
    fun count(): Tasbih = change(1, store.state.value.counted())

    fun takeBack() {
        if (store.state.value.count > 0) change(-1, store.state.value.takenBack())
    }

    fun clear() = store.save(store.state.value.cleared())
    fun choose(name: String) = store.save(store.state.value.copy(name = name))
    fun aim(target: Int) = store.save(store.state.value.copy(target = target))

    private fun change(by: Int, next: Tasbih): Tasbih {
        store.save(next)
        own.value.firstOrNull { Tasbih.isSame(it.name, next.name) }?.let { d -> viewModelScope.launch { writing.withLock { repository.increment(d.id, by) } } }
        return next
    }
}

@Composable
fun TasbihScreen(viewModel: TasbihViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    TasbihPage(state, onBack, viewModel::count, viewModel::takeBack, viewModel::clear, viewModel::choose, viewModel::aim)
}

@Composable
fun TasbihPage(
    state: TasbihState, onBack: () -> Unit, onCount: () -> Tasbih, onTakeBack: () -> Unit, onClear: () -> Unit, onName: (String) -> Unit, onTarget: (Int) -> Unit,
) {
    val t = state.tasbih
    var asks by rememberSaveable { mutableStateOf(false) }
    WaScreen(title = "العدّاد", onBack = onBack) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            // A phone that lies, or very large letters: the page scrolls, and the counter keeps its size.
            val isTall = maxHeight >= 520.dp
            Column(
                Modifier.fillMaxSize().then(if (isTall) Modifier else Modifier.verticalScroll(rememberScrollState()))
                    .padding(horizontal = WaTheme.spacing.screenGutter).padding(top = 4.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
            ) {
                WaTabs(state.names, state.names.indexOf(t.name)) { onName(state.names[it]) }
                Counter(t, onCount, if (isTall) Modifier.weight(1f) else Modifier.height(320.dp))
                WaTabs(Tasbih.TARGETS.map { if (it == 0) "بلا هدف" else WaDates.formatNumber(it.toLong()) }, Tasbih.TARGETS.indexOf(t.target)) { onTarget(Tasbih.TARGETS[it]) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WaSecondaryButton("أنقص واحدة", onTakeBack, Modifier.weight(1f).testTag("tasbih_back"), enabled = t.count > 0)
                    WaSecondaryButton("صفّر العدّاد", { asks = true }, Modifier.weight(1f).testTag("tasbih_clear"), enabled = t.count > 0)
                }
            }
        }
    }
    if (asks) AlertDialog(
        onDismissRequest = { asks = false },
        title = { Text("تصفير العدّاد؟", style = MaterialTheme.typography.titleMedium) },
        text = { Text("«${t.name}»: العدد الآن ${WaDates.formatNumber(t.count.toLong())}، وسيرجع إلى صفر.") },
        confirmButton = { TextButton(onClick = { onClear(); asks = false }, modifier = Modifier.testTag("tasbih_clear_yes")) { Text("صفّر") } },
        dismissButton = { TextButton(onClick = { asks = false }) { Text("إلغاء") } },
        containerColor = WaTheme.colors.card,
    )
}

/** The whole card is the button: nobody has to look at the phone to count. */
@Composable
private fun Counter(t: Tasbih, onCount: () -> Tasbih, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier.fillMaxWidth().waCard().testTag("tasbih_count").clickable(role = Role.Button, onClickLabel = "عُدّ مرة") {
            // The end of a round is felt.
            haptics.performHapticFeedback(if (onCount().isRoundFull) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        }.padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        val ring = minOf(maxWidth * 0.72f, maxHeight * 0.5f, 270.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LimitedTextSize(1.3f) { Text(t.name, style = WaNaskhStyle, color = WaTheme.colors.textPrimary, textAlign = TextAlign.Center) }
            WaRing(if (t.target > 0) t.inRound.toFloat() / t.target else 0f, ring, 9.dp) {
                LimitedTextSize(1.2f) {
                    Text(
                        WaDates.formatNumber(t.count.toLong()), color = WaTheme.colors.textPrimary, maxLines = 1,
                        style = when {
                            t.count < 1_000 -> MaterialTheme.typography.displayLarge
                            t.count < 10_000 -> MaterialTheme.typography.displayMedium
                            else -> MaterialTheme.typography.headlineLarge
                        },
                    )
                }
            }
            WaHint(
                when {
                    t.count == 0 -> "اضغط في أي مكان هنا للعدّ"
                    t.target == 0 -> "العدد محفوظ حتى تصفّره"
                    t.isRoundFull -> "اكتملت الجولة ${WaDates.formatNumber(t.round.toLong())}"
                    else -> "الجولة ${WaDates.formatNumber(t.round.toLong())}: ${WaDates.formatNumber(t.inRound.toLong())} من ${WaDates.formatNumber(t.target.toLong())}"
                },
            )
        }
    }
}
