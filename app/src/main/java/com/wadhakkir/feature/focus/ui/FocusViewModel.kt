package com.wadhakkir.feature.focus.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.focus.data.FocusRepository
import com.wadhakkir.feature.focus.data.FocusSessionEntity
import com.wadhakkir.feature.focus.domain.FocusSessionState
import com.wadhakkir.feature.protectedday.data.ProtectedDayRepository
import com.wadhakkir.feature.protectedday.domain.Commitment
import com.wadhakkir.feature.protectedday.domain.ProtectedDay
import com.wadhakkir.feature.protectedday.domain.ProtectedDayPlan
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.purpose.domain.GoalNode
import com.wadhakkir.feature.purpose.domain.PurposeTree
import com.wadhakkir.feature.tasks.data.TaskEntity
import com.wadhakkir.feature.tasks.data.TaskRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZoneId

data class FocusHistoryItem(val title: String, val linkText: String?, val minutes: Int, val completed: Boolean, val startEpochMs: Long)

data class FocusRestrictionState(
    val protecting: Boolean = false,
    val released: Boolean = true,
    val remaining: List<Commitment> = emptyList(),
    val requiredDone: Int = 0,
    val requiredTotal: Int = 0,
)

data class FocusUiState(
    val loading: Boolean = true,
    /** The live session, or null when idle (show the config form). */
    val current: FocusSessionEntity? = null,
    val currentLinkText: String? = null,
    val paused: Boolean = false,
    /** Targets the user can attach a session to. */
    val targets: List<GoalNode> = emptyList(),
    /** Active tasks the user can attach a session to (today's work, not completed). */
    val tasks: List<TaskEntity> = emptyList(),
    val completedCount: Int = 0,
    val history: List<FocusHistoryItem> = emptyList(),
    val restriction: FocusRestrictionState = FocusRestrictionState(),
)

class FocusViewModel(
    private val focus: FocusRepository,
    private val purposes: PurposeRepository,
    private val protectedDayRepository: ProtectedDayRepository,
    private val tasks: TaskRepository,
) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    init { viewModelScope.launch { runCatching { focus.recoverOnLaunch() } } }

    private val today = WaDates.todayEpochDay()
    private val nowMinute: Int
        get() = LocalTime.now(ZoneId.systemDefault()).hour * 60 + LocalTime.now(ZoneId.systemDefault()).minute

    // Pre-combine goals + tasks into a single flow so the main combine stays at 5 arms.
    private val goalsAndTasks = combine(purposes.observeAll(), tasks.observeActive()) { goals, taskList ->
        goals to taskList
    }

    val state: StateFlow<FocusUiState> = combine(
        focus.observeCurrent(),
        focus.observeHistory(),
        focus.observeCompletedCount(),
        goalsAndTasks,
        protectedDayRepository.observeSnapshot(today),
    ) { current, history, completed, goalsAndTasks, plan ->
        val (goals, taskList) = goalsAndTasks
        val textById = goals.associate { it.id to it.text }
        val taskById = taskList.associate { it.id to it.title }
        fun link(purposeId: Long?, taskId: Long?): String? =
            purposeId?.let { textById[it] } ?: taskId?.let { taskById[it] }
        val protectedPlan = plan ?: ProtectedDayPlan(epochDay = today)
        FocusUiState(
            loading = false,
            current = current,
            currentLinkText = current?.let { link(it.purposeId, it.taskId) },
            paused = current?.state == FocusSessionState.PAUSED.name,
            targets = PurposeTree.flatten(PurposeTree.buildForest(goals)).filter { it.goal.level != com.wadhakkir.feature.purpose.data.PurposeLevel.ACTIVITY },
            tasks = taskList.filter { !it.isCompleted && !it.isArchived },
            completedCount = completed,
            history = history.map {
                FocusHistoryItem(it.title, link(it.purposeId, it.taskId), (it.plannedDurationMs / 60_000L).toInt(), it.state == FocusSessionState.COMPLETED.name, it.startEpochMs)
            },
            restriction = computeRestriction(protectedPlan),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FocusUiState())

    private fun computeRestriction(plan: ProtectedDayPlan): FocusRestrictionState {
        val released = ProtectedDay.isReleased(plan)
        val restricting = ProtectedDay.isRestricting(plan, nowMinute)
        return FocusRestrictionState(
            protecting = plan.active,
            released = released,
            remaining = ProtectedDay.requiredRemaining(plan),
            requiredDone = ProtectedDay.requiredDone(plan),
            requiredTotal = ProtectedDay.requiredTotal(plan),
        )
    }

    fun start(title: String, minutes: Int, purposeId: Long?, taskId: Long? = null) {
        viewModelScope.launch {
            runCatching {
                val targetText = purposeId?.let { state.value.targets.firstOrNull { n -> n.goal.id == it }?.goal?.text }
                val taskText = taskId?.let { state.value.tasks.firstOrNull { t -> t.id == it }?.title }
                val t = title.ifBlank { taskText ?: targetText ?: "جلسة تركيز" }
                focus.start(t, minutes, purposeId, taskId)
            }.onFailure { _message.value = "تعذّر بدء الجلسة" }
        }
    }

    fun pause() = act { focus.pause(it) }
    fun resume() = act { focus.resume(it) }
    fun complete() = act("أحسنت، جلسة مكتملة") { focus.complete(it) }
    fun emergencyExit() = act { focus.abandon(it) }

    private fun act(success: String? = null, block: suspend (Long) -> Unit) {
        val id = state.value.current?.id ?: return
        viewModelScope.launch {
            runCatching { block(id) }
                .onSuccess { if (success != null) _message.value = success }
                .onFailure { _message.value = "تعذّر تنفيذ العملية" }
        }
    }
}
