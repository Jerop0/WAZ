package com.wadhakkir.feature.purpose.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.purpose.data.ReflectionQuestion
import com.wadhakkir.feature.purpose.domain.GoalNode
import com.wadhakkir.feature.purpose.domain.PurposeTree
import com.wadhakkir.feature.tasks.data.TaskRepository
import com.wadhakkir.feature.tasks.domain.TaskProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PurposeHubState(
    val loading: Boolean = true,
    /** The canonical life purpose node (with its sub-goals), if written. */
    val life: GoalNode? = null,
    /** Top-level goal branches: the life purpose's children plus any other root goals. */
    val branches: List<GoalNode> = emptyList(),
    /** Every node, depth-first — used by pickers. */
    val allNodes: List<GoalNode> = emptyList(),
    val needsNextStep: List<GoalNode> = emptyList(),
    val reflectionsAnswered: Int = 0,
    val reflectionsTotal: Int = ReflectionQuestion.entries.size,
    val archivedCount: Int = 0,
    val expanded: Set<Long> = emptySet(),
)

class PurposeHubViewModel(private val repo: PurposeRepository, tasks: TaskRepository) : ViewModel() {

    private val expanded = MutableStateFlow<Set<Long>>(emptySet())
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val state: StateFlow<PurposeHubState> = combine(
        repo.observeAll(),
        repo.observeReflections(),
        repo.observeArchived(),
        expanded,
        tasks.observeActive(),
    ) { active, reflections, archived, open, allTasks ->
        val forest = PurposeTree.buildForest(active, TaskProgress.linkedWork(allTasks))
        val life = forest.filter { it.goal.level == PurposeLevel.LIFE }
            .minWithOrNull(compareBy({ it.goal.createdAtMs }, { it.goal.id }))
        val branches = (life?.children ?: emptyList()) + forest.filter { it !== life }
        val all = PurposeTree.flatten(forest)
        PurposeHubState(
            loading = false,
            life = life,
            branches = branches,
            allNodes = all,
            needsNextStep = all.filter { it.needsNextStep && it.goal.level != PurposeLevel.LIFE },
            reflectionsAnswered = reflections.size,
            archivedCount = archived.size,
            expanded = open,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PurposeHubState())

    fun applyLifeTemplate() {
        viewModelScope.launch {
            try {
                val n = repo.applyLifeTemplate()
                _message.value = if (n > 0) "أُضيفت مجالات الحياة — عدّلها كما تشاء" else "المجالات موجودة بالفعل"
            } catch (e: Exception) { _message.value = purposeErrorAr(e) }
        }
    }

    fun toggleExpanded(id: Long) {
        expanded.value = expanded.value.let { if (id in it) it - id else it + id }
    }

    fun toggleComplete(node: GoalNode) = act(if (node.goal.isCompleted) null else "أحسنت، تم تسجيل الإنجاز") {
        repo.setCompleted(node.goal.id, !node.goal.isCompleted)
    }

    fun consumeMessage() { _message.value = null }

    private fun act(success: String?, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                if (success != null) _message.value = success
            } catch (e: Exception) {
                _message.value = purposeErrorAr(e)
            }
        }
    }
}
