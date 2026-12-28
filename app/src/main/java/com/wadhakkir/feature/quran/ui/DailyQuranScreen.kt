package com.wadhakkir.feature.quran.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaStepsProgress
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import com.wadhakkir.feature.quran.data.DailyQuranRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "targets") {
                WaCard {
                    SectionHeader("الهدف اليومي")
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                        OutlinedTextField(
                            value = state.targetPagesInput,
                            onValueChange = { viewModel.setTargets(it, state.targetAyahsInput) },
                            label = { Text("صفحات") },
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = state.targetAyahsInput,
                            onValueChange = { viewModel.setTargets(state.targetPagesInput, it) },
                            label = { Text("آيات") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            item(key = "pages") {
                WaCard {
                    SectionHeader("الصفحات")
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.addPages(-1) }) { Icon(Icons.Outlined.Remove, contentDescription = "إنقاص") }
                        Text(
                            WaDates.formatNumber((quran?.pagesRead ?: 0).toLong()),
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        IconButton(onClick = { viewModel.addPages(1) }) { Icon(Icons.Outlined.Add, contentDescription = "إضافة") }
                    }
                    if (quran?.targetPages != null && quran.targetPages > 0) {
                        Spacer(Modifier.height(WaTheme.spacing.sm))
                        WaStepsProgress(quran.pagesRead, quran.targetPages, Modifier.fillMaxWidth())
                    }
                }
            }

            item(key = "ayahs") {
                WaCard {
                    SectionHeader("الآيات")
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.addAyahs(-1) }) { Icon(Icons.Outlined.Remove, contentDescription = "إنقاص") }
                        Text(
                            WaDates.formatNumber((quran?.ayahsRead ?: 0).toLong()),
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        IconButton(onClick = { viewModel.addAyahs(1) }) { Icon(Icons.Outlined.Add, contentDescription = "إضافة") }
                    }
                    if (quran?.targetAyahs != null && quran.targetAyahs > 0) {
                        Spacer(Modifier.height(WaTheme.spacing.sm))
                        WaStepsProgress(quran.ayahsRead, quran.targetAyahs, Modifier.fillMaxWidth())
                    }
                }
            }

            item(key = "review") {
                WaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Book, contentDescription = null, tint = WaTheme.colors.accent)
                        Spacer(Modifier.size(WaTheme.spacing.sm))
                        SectionHeader("مراجعة يومية", Modifier.weight(1f))
                        IconButton(onClick = { viewModel.setReviewDone(quran?.reviewDone != true) }) {
                            Icon(
                                if (quran?.reviewDone == true) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                contentDescription = if (quran?.reviewDone == true) "تمت المراجعة" else "تسجيل المراجعة",
                                tint = if (quran?.reviewDone == true) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(
                        if (quran?.reviewDone == true) "تمّت مراجعة اليوم." else "اضغط الدائرة عند إتمام المراجعة اليومية.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WaTheme.colors.textSecondary,
                    )
                }
            }
        }
    }
}
