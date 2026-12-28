package com.wadhakkir.feature.purpose.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaInlineMessage
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.ui.SaveState
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.purpose.data.ReflectionQuestion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReflectionState(
    val loading: Boolean = true,
    val drafts: Map<String, String> = emptyMap(),
    val saveState: SaveState = SaveState.Idle,
)

/** Drafts are loaded once from the saved answers; only "save" writes. */
class ReflectionViewModel(private val repo: PurposeRepository) : ViewModel() {
    private val _state = MutableStateFlow(ReflectionState())
    val state: StateFlow<ReflectionState> = _state.asStateFlow()
    private var loaded: Map<String, String> = emptyMap()

    init {
        viewModelScope.launch {
            loaded = repo.observeReflections().first()
            _state.value = ReflectionState(loading = false, drafts = loaded)
        }
    }

    fun setAnswer(key: String, text: String) =
        _state.update { it.copy(drafts = it.drafts + (key to text), saveState = SaveState.Idle) }

    fun save() {
        val s = _state.value
        if (s.loading || s.saveState == SaveState.Saving) return
        // Only send answers that changed, so untouched answers are never rewritten.
        val changed = ReflectionQuestion.entries.map { it.key }
            .filter { (s.drafts[it] ?: "").trim() != (loaded[it] ?: "").trim() }
            .associateWith { s.drafts[it] ?: "" }
        _state.update { it.copy(saveState = SaveState.Saving) }
        viewModelScope.launch {
            try {
                if (changed.isNotEmpty()) repo.saveReflections(changed)
                loaded = s.drafts.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }
                _state.update { it.copy(saveState = SaveState.Success) }
            } catch (e: Exception) {
                _state.update { it.copy(saveState = SaveState.Error(purposeErrorAr(e))) }
            }
        }
    }
}

@Composable
fun ReflectionScreen(viewModel: ReflectionViewModel, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saveState) { if (state.saveState is SaveState.Success) onDone() }

    WaScreen(title = "لماذا أنا هنا؟", onBack = onDone) { padding ->
        if (state.loading) { WaLoading(Modifier.fillMaxSize().padding(padding)); return@WaScreen }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(WaTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            item(key = "intro") {
                Text(
                    "أسئلة اختيارية تساعدك على وضوح الوجهة. جملة واحدة تكفي، ويمكنك تخطي أي سؤال والعودة إليه لاحقًا. تُحفظ إجاباتك على جهازك فقط.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaTheme.colors.textSecondary,
                )
            }
            items(ReflectionQuestion.entries, key = { it.key }) { q ->
                WaCard {
                    Text(q.promptAr, style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    OutlinedTextField(
                        value = state.drafts[q.key] ?: "",
                        onValueChange = { viewModel.setAnswer(q.key, it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(q.hintAr) },
                        shape = MaterialTheme.shapes.medium,
                        enabled = state.saveState != SaveState.Saving,
                        minLines = 2,
                    )
                }
            }
            item(key = "save") {
                (state.saveState as? SaveState.Error)?.let { WaInlineMessage(it.messageAr, isError = true) }
                if (state.saveState == SaveState.Saving) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                    }
                } else {
                    WaPrimaryButton(text = "حفظ إجاباتي", onClick = viewModel::save, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(WaTheme.spacing.xl))
            }
        }
    }
}
