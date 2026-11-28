package com.wadhakkir.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.purpose.domain.PurposeLogic
import com.wadhakkir.feature.purpose.domain.PurposeTree
import com.wadhakkir.feature.purpose.ui.purposeErrorAr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** An open, concrete step with the bigger goal it serves (the "why"). */
data class NextStep(val goal: PurposeEntity, val servesText: String?)

data class TodayState(
    val loading: Boolean = true,
    val nowMs: Long = System.currentTimeMillis(),
    val life: PurposeEntity? = null,
    val mainGoal: PurposeEntity? = null,
    /** Ancestors of today's main goal, closest first. */
    val mainGoalWhy: List<PurposeEntity> = emptyList(),
    val nextSteps: List<NextStep> = emptyList(),
    /** Today's concrete steps: main goal, steps dated today, and steps finished today. */
    val todayDone: Int = 0,
    val todayTotal: Int = 0,
    val needsNextStepCount: Int = 0,
    val hasAnyGoal: Boolean = false,
)

class TodayViewModel(private val repo: PurposeRepository) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    val state: StateFlow<TodayState> = repo.observeAll().map { active ->
        val now = System.currentTimeMillis()
        val byId = active.associateBy { it.id }
        val life = active.filter { it.level == PurposeLevel.LIFE }.minWithOrNull(compareBy({ it.createdAtMs }, { it.id }))
        val main = active.filter { it.isPrimaryDaily }.minWithOrNull(compareBy({ it.createdAtMs }, { it.id }))
        val actionable = active.filter { it.level == PurposeLevel.DAILY || it.level == PurposeLevel.ACTIVITY }
        val today = actionable.filter { g ->
            g.isPrimaryDaily ||
                (g.targetDateMs != null && WaDates.isSameDay(g.targetDateMs, now)) ||
                (g.completedAtMs != null && WaDates.isSameDay(g.completedAtMs, now))
        }
        val forest = PurposeTree.buildForest(active)
        TodayState(
            loading = false,
            nowMs = now,
            life = life,
            mainGoal = main,
            mainGoalWhy = main?.let { PurposeLogic.chainToRoot(it.id, byId).drop(1) } ?: emptyList(),
            nextSteps = PurposeTree.suggestNextActions(active.filter { it.id != main?.id }, limit = 4)
                .map { g -> NextStep(g, g.parentId?.let { byId[it]?.text }) },
            todayDone = today.count { it.isCompleted },
            todayTotal = today.size,
            needsNextStepCount = PurposeTree.flatten(forest).count { it.needsNextStep && it.goal.level != PurposeLevel.LIFE },
            hasAnyGoal = active.isNotEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    fun setCompleted(id: Long, done: Boolean) {
        viewModelScope.launch {
            try {
                repo.setCompleted(id, done)
                if (done) _message.value = "أحسنت، تم تسجيل الإنجاز"
            } catch (e: Exception) {
                _message.value = purposeErrorAr(e)
            }
        }
    }
}
