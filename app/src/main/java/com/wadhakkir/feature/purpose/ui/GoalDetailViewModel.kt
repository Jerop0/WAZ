package com.wadhakkir.feature.purpose.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskEntity
import com.wadhakkir.feature.tasks.data.TaskRepository
import com.wadhakkir.feature.tasks.domain.TaskProgress
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.tasks.ui.taskErrorAr
import kotlinx.coroutines.flow.Flow
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.purpose.domain.GoalNode
import com.wadhakkir.feature.purpose.domain.PurposeLogic
import com.wadhakkir.feature.purpose.domain.PurposeTree
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GoalDetailState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    /** Non-null when the goal exists but is archived (offer restore). */
    val archivedGoal: PurposeEntity? = null,
    val node: GoalNode? = null,
    /** Ancestors from the goal's parent up to the root (closest first) — the "why". */
    val whyChain: List<PurposeEntity> = emptyList(),
    val canMoveUp: Boolean = false,
    val canMoveDown: Boolean = false,
    /** Valid new parents for "move" (strictly higher level, not itself or a descendant). */
    val parentCandidates: List<GoalNode> = emptyList(),
    /** Tasks linked to this goal, with whether each is done (today's occurrence for recurring). */
    val linkedTasks: List<Pair<TaskEntity, Boolean>> = emptyList(),
    val use24h: Boolean = false,
    val today: Long = WaDates.todayEpochDay(),
)

class GoalDetailViewModel(
    private val repo: PurposeRepository,
    private val tasks: TaskRepository,
    settings: Flow<AppSettings>,
    private val goalId: Long,
) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** Set after an archive so the screen can leave. */
    private val _closed = MutableStateFlow(false)
    val closed: StateFlow<Boolean> = _closed.asStateFlow()

    val state: StateFlow<GoalDetailState> = combine(
        repo.observeAll(),
        repo.observeById(goalId),
        tasks.observeActive(),
        tasks.observeCompletedDays(),
        settings,
    ) { active, entity, allTasks, done, s ->
        val linked = allTasks.filter { it.purposeId == goalId }
        val today = WaDates.todayEpochDay()
        val linkedWithDone = linked
            .sortedWith(compareBy<TaskEntity>({ it.dateEpochDay ?: Long.MAX_VALUE }, { it.startMinute ?: Int.MAX_VALUE }, { it.id }))
            .map { t -> t to TaskSchedule.isDone(t, today, done) }
        when {
            entity == null -> GoalDetailState(loading = false, notFound = true)
            entity.isArchived -> GoalDetailState(loading = false, archivedGoal = entity)
            else -> {
                val forest = PurposeTree.buildForest(active, TaskProgress.linkedWork(allTasks))
                val all = PurposeTree.flatten(forest)
                val node = all.firstOrNull { it.goal.id == goalId }
                val byId = active.associateBy { it.id }
                val chain = PurposeLogic.chainToRoot(goalId, byId).drop(1)
                val siblings = active.filter { it.parentId == entity.parentId }
                    .sortedWith(PurposeTree.siblingOrder).map { it.id }
                val idx = siblings.indexOf(goalId)
                val descendants = PurposeTree.descendantIds(goalId, active)
                GoalDetailState(
                    loading = false,
                    node = node,
                    whyChain = chain,
                    canMoveUp = idx > 0,
                    canMoveDown = idx in 0 until siblings.lastIndex,
                    parentCandidates = all.filter {
                        it.goal.id != goalId && it.goal.id !in descendants &&
                            PurposeLogic.isValidParentLevel(entity.level, it.goal.level)
                    },
                    linkedTasks = linkedWithDone,
                    use24h = s.use24hTime,
                    today = today,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalDetailState())

    fun toggleComplete() {
        val g = state.value.node?.goal ?: return
        act(if (g.isCompleted) "أُعيد فتح الهدف" else "أحسنت، تم تسجيل الإنجاز") { repo.setCompleted(g.id, !g.isCompleted) }
    }

    /** Complete / reopen one of this goal's steps directly from the step list. */
    fun setGoalCompleted(id: Long, done: Boolean) =
        act(if (done) "أحسنت، تم تسجيل الإنجاز" else null) { repo.setCompleted(id, done) }

    /** One-time task: toggle it. Recurring task: toggle today's occurrence (if it occurs today). */
    fun toggleTask(task: TaskEntity, done: Boolean) {
        viewModelScope.launch {
            try {
                if (task.recurrence == Recurrence.NONE) tasks.setDone(task.id, task.dateEpochDay, !done)
                else if (TaskSchedule.occursOn(task, state.value.today)) tasks.setDone(task.id, state.value.today, !done)
                else _message.value = "هذه المهمة لا تتكرر اليوم"
            } catch (e: Exception) { _message.value = taskErrorAr(e) }
        }
    }

    fun makeTodaysGoal() = act("أصبح هذا هدف اليوم الرئيسي") { repo.setPrimaryDaily(goalId) }

    fun move(delta: Int) = act(null) { repo.moveAmongSiblings(goalId, delta) }

    fun reparent(newParentId: Long?) = act("تم نقل الهدف") { repo.reparent(goalId, newParentId) }

    fun archiveKeepChildren() = act("أُرشف الهدف، وانتقلت خطواته للأعلى", close = true) { repo.archiveKeepChildren(goalId) }

    fun archiveWithBranch() = act("أُرشف الهدف مع خطواته", close = true) { repo.archiveWithBranch(goalId) }

    fun restore() = act("تمت استعادة الهدف") { repo.restore(goalId) }

    fun consumeMessage() { _message.value = null }

    private fun act(success: String?, close: Boolean = false, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                if (success != null) _message.value = success
                if (close) _closed.value = true
            } catch (e: Exception) {
                _message.value = purposeErrorAr(e)
            }
        }
    }
}
