package com.wadhakkir.feature.quran.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaCheckRow
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.theme.FieldShape
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import com.wadhakkir.feature.quran.data.DailyQuranRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DailyQuranState(
    val today: Long = WaDates.todayEpochDay(),
    val quran: DailyQuranEntity? = null,
    val targetPagesInput: String = "",
    val targetAyahsInput: String = "",
)

class DailyQuranViewModel(
    private val repository: DailyQuranRepository,
) : ViewModel() {

    private val edits = MutableStateFlow(Pair("", ""))

    val state: StateFlow<DailyQuranState> = combine(
        repository.observeToday(WaDates.todayEpochDay()),
        edits,
    ) { quran, (pages, ayahs) ->
        DailyQuranState(
            today = WaDates.todayEpochDay(),
            quran = quran,
            targetPagesInput = pages.ifEmpty { quran?.targetPages?.toString() ?: "" },
            targetAyahsInput = ayahs.ifEmpty { quran?.targetAyahs?.toString() ?: "" },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DailyQuranState())

    fun addPages(pages: Int) {
        viewModelScope.launch { repository.addPages(state.value.today, pages) }
    }

    fun addAyahs(ayahs: Int) {
        viewModelScope.launch { repository.addAyahs(state.value.today, ayahs) }
    }

    fun setReviewDone(done: Boolean) {
        viewModelScope.launch { repository.setReviewDone(state.value.today, done) }
    }

    fun setTargets(pages: String, ayahs: String) {
        edits.value = Pair(pages, ayahs)
        val p = pages.toIntOrNull() ?: 0
        val a = ayahs.toIntOrNull() ?: 0
        viewModelScope.launch { repository.setTargets(state.value.today, p, a) }
    }
}

@Composable
fun DailyQuranScreen(
    viewModel: DailyQuranViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val quran = state.quran

    WaScreen(
        title = "ورد القرآن",
        onBack = onBack,
    ) { padding ->
        WaCards(padding) {
            WaCard(label = "الهدف اليومي") {
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val number = KeyboardOptions(keyboardType = KeyboardType.Number)
                    OutlinedTextField(
                        value = state.targetPagesInput, onValueChange = { viewModel.setTargets(it, state.targetAyahsInput) }, label = { Text("صفحات") },
                        singleLine = true, shape = FieldShape, keyboardOptions = number, modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = state.targetAyahsInput, onValueChange = { viewModel.setTargets(state.targetPagesInput, it) }, label = { Text("آيات") },
                        singleLine = true, shape = FieldShape, keyboardOptions = number, modifier = Modifier.weight(1f),
                    )
                }
            }
            Count("الصفحات", quran?.pagesRead ?: 0, quran?.targetPages ?: 0, viewModel::addPages)
            Count("الآيات", quran?.ayahsRead ?: 0, quran?.targetAyahs ?: 0, viewModel::addAyahs)
            WaRows {
                val done = quran?.reviewDone == true
                WaCheckRow(
                    "مراجعة يومية", done, about = if (done) "تمّت مراجعة اليوم." else "اضغط عند إتمام المراجعة اليومية.",
                ) { viewModel.setReviewDone(it) }
            }
        }
    }
}

/** What was read today, with a button on each side to correct it. */
@Composable
private fun Count(label: String, read: Int, target: Int, onAdd: (Int) -> Unit) {
    WaCard(label = label, aside = if (target > 0) "${WaDates.formatNumber(read.toLong())} من ${WaDates.formatNumber(target.toLong())}" else null) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            WaSecondaryButton("إنقاص", onClick = { onAdd(-1) }, enabled = read > 0)
            Text(
                WaDates.formatNumber(read.toLong()), style = MaterialTheme.typography.displaySmall, color = WaTheme.colors.textPrimary,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            WaSecondaryButton("إضافة", onClick = { onAdd(1) })
        }
        if (target > 0) WaProgressLine(read.toFloat() / target, Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp))
    }
}
