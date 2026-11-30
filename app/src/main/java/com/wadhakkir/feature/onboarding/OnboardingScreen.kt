package com.wadhakkir.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.designsystem.component.WaBrandLockup
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaInlineMessage
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.purpose.data.GoalInput
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.purpose.domain.PurposeLogic
import com.wadhakkir.feature.purpose.ui.purposeErrorAr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OnboardingState(
    val step: Int = 0, // 0 welcome, 1 purpose
    val lifeText: String = "",
    val goalText: String = "",
    val saving: Boolean = false,
    val error: String? = null,
    val finished: Boolean = false,
)

/** Short, skippable first-run flow. Writes only what the user typed; then marks it done. */
class OnboardingViewModel(
    private val repo: PurposeRepository,
    private val prefs: AppPrefs,
    replay: Boolean,
) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingState())
    val state: StateFlow<OnboardingState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val active = repo.getAllActive()
            // Existing users (data already present) are not sent through the intro again.
            if (!replay && active.isNotEmpty()) { finish(skipSave = true); return@launch }
            active.firstOrNull { it.level == PurposeLevel.LIFE }?.let { life -> _state.update { it.copy(lifeText = life.text) } }
        }
    }

    fun next() = _state.update { it.copy(step = 1) }
    fun setLife(v: String) = _state.update { it.copy(lifeText = v, error = null) }
    fun setGoal(v: String) = _state.update { it.copy(goalText = v, error = null) }

    fun finish(skipSave: Boolean = false) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                val s = _state.value
                if (!skipSave) {
                    val lifeId = if (!PurposeLogic.isBlank(s.lifeText)) repo.saveLifePurpose(s.lifeText) else null
                    if (!PurposeLogic.isBlank(s.goalText)) {
                        repo.saveGoal(GoalInput(level = PurposeLevel.LONG_TERM, text = s.goalText, parentId = lifeId))
                    }
                }
                prefs.setOnboardingCompleted(true)
                _state.update { it.copy(saving = false, finished = true) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = purposeErrorAr(e)) }
            }
        }
    }
}

@Composable
fun OnboardingScreen(viewModel: OnboardingViewModel, onFinished: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.finished) { if (state.finished) onFinished() }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState())
            .padding(WaTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
    ) {
        if (state.step == 0) {
            Spacer(Modifier.height(WaTheme.spacing.xl))
            // Full WaZaker brand lockup: standalone symbol + Arabic + Latin wordmarks + tagline.
            // Per the brand guidelines we display the symbol and the wordmarks together here —
            // the small launcher / notification surfaces only use the symbol.
            WaBrandLockup(modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(WaTheme.spacing.md))
            Text("وقتك أمانة، فاجعله لما يهم.", style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
            Spacer(Modifier.height(WaTheme.spacing.sm))
            listOf(
                "غايتي" to "اكتب لماذا أنت هنا، ثم قسّم غايتك إلى أهداف وخطوات صغيرة.",
                "اليوم" to "ترى كل يوم هدفك الرئيسي وخطوتك التالية، ولماذا تهمّ.",
                "خصوصيتك" to "كل ما تكتبه يبقى على جهازك فقط.",
            ).forEach { (t, b) ->
                WaCard {
                    Text(t, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                    Text(b, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                }
            }
            Spacer(Modifier.height(WaTheme.spacing.md))
            WaPrimaryButton(text = "ابدأ", onClick = viewModel::next, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = { viewModel.finish(skipSave = true) }, modifier = Modifier.fillMaxWidth().testTag("onboarding_skip")) { Text("تخطٍّ الآن") }
        } else {
            Text("لماذا أنا هنا؟", style = MaterialTheme.typography.headlineMedium, color = WaTheme.colors.textPrimary)
            Text("كلا السؤالين اختياري، وجملة واحدة تكفي. يمكنك التعديل لاحقًا من «غايتي».", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
            OutlinedTextField(
                value = state.lifeText, onValueChange = viewModel::setLife, modifier = Modifier.fillMaxWidth(),
                label = { Text("غايتي في الحياة") }, placeholder = { Text("مثال: أن أعيش لما يرضي الله وأترك أثرًا نافعًا") },
                minLines = 3, enabled = !state.saving, shape = MaterialTheme.shapes.medium,
            )
            OutlinedTextField(
                value = state.goalText, onValueChange = viewModel::setGoal, modifier = Modifier.fillMaxWidth(),
                label = { Text("أهم هدف بعيد المدى الآن") }, placeholder = { Text("مثال: إتقان مهارة نافعة") },
                minLines = 2, enabled = !state.saving, shape = MaterialTheme.shapes.medium,
            )
            state.error?.let { WaInlineMessage(it, isError = true) }
            if (state.saving) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                }
            } else {
                WaPrimaryButton(text = "حفظ والمتابعة", onClick = { viewModel.finish() }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { viewModel.finish(skipSave = true) }, modifier = Modifier.fillMaxWidth()) { Text("لاحقًا") }
            }
        }
    }
}
