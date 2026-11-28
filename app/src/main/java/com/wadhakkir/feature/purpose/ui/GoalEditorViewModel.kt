package com.wadhakkir.feature.purpose.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.ui.SaveState
import com.wadhakkir.feature.purpose.data.GoalInput
import com.wadhakkir.feature.purpose.data.GoalPriority
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.purpose.domain.GoalNode
import com.wadhakkir.feature.purpose.domain.PurposeLogic
import com.wadhakkir.feature.purpose.domain.PurposeTree
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The editable form, independent of derived lists. */
private data class EditorForm(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val isNew: Boolean = true,
    val text: String = "",
    val level: PurposeLevel = PurposeLevel.LONG_TERM,
    val parentId: Long? = null,
    val priority: GoalPriority = GoalPriority.NORMAL,
    val targetDateMs: Long? = null,
    val makeTodaysGoal: Boolean = false,
    val saveState: SaveState = SaveState.Idle,
)

data class GoalEditorState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val isNew: Boolean = true,
    val isLife: Boolean = false,
    val text: String = "",
    val level: PurposeLevel = PurposeLevel.LONG_TERM,
    val parentId: Long? = null,
    val parentText: String? = null,
    val priority: GoalPriority = GoalPriority.NORMAL,
    val targetDateMs: Long? = null,
    val makeTodaysGoal: Boolean = false,
    val allowedLevels: List<PurposeLevel> = emptyList(),
    val parentCandidates: List<GoalNode> = emptyList(),
    val saveState: SaveState = SaveState.Idle,
)

/**
 * Create / edit any goal. [goalId] = 0 creates; [presetParentId] and [presetLevel] seed a
 * new goal (e.g. "add step under X"). Cancel writes nothing; save waits for success.
 */
class GoalEditorViewModel(
    private val repo: PurposeRepository,
    goalId: Long,
    private val presetParentId: Long?,
    private val presetLevel: PurposeLevel?,
    private val presetToday: Boolean = false,
) : ViewModel() {

    /** Id of the persisted record. Becomes non-zero after the first successful save, so
     * any repeated save updates the same goal instead of inserting a duplicate. */
    private var persistedId: Long = goalId

    private val form = MutableStateFlow(EditorForm())

    val state: StateFlow<GoalEditorState> = combine(form, repo.observeAll()) { f, active ->
        val forest = PurposeTree.buildForest(active)
        val all = PurposeTree.flatten(forest)
        val descendants = if (persistedId != 0L) PurposeTree.descendantIds(persistedId, active) else emptySet()
        val parent = active.firstOrNull { it.id == f.parentId }
        val ownChildLevels = if (persistedId != 0L) active.filter { it.parentId == persistedId }.map { it.level } else emptyList()
        val allowed = PurposeTree.allowedChildLevels(parent?.level)
            .filter { lvl -> ownChildLevels.all { it.ordinal > lvl.ordinal } }
        GoalEditorState(
            loading = f.loading,
            notFound = f.notFound,
            isNew = f.isNew,
            isLife = f.level == PurposeLevel.LIFE,
            text = f.text,
            level = f.level,
            parentId = f.parentId,
            parentText = parent?.text,
            priority = f.priority,
            targetDateMs = f.targetDateMs,
            makeTodaysGoal = f.makeTodaysGoal,
            allowedLevels = allowed,
            // Any goal that can hold sub-goals, except this goal and its own branch.
            parentCandidates = all.filter {
                it.goal.id != persistedId && it.goal.id !in descendants && it.goal.level != PurposeLevel.ACTIVITY
            },
            saveState = f.saveState,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalEditorState())

    init {
        viewModelScope.launch {
            val active = repo.getAllActive()
            val existingLife = active.filter { it.level == PurposeLevel.LIFE }
                .minWithOrNull(compareBy({ it.createdAtMs }, { it.id }))
            // "Write my life purpose" when one already exists edits that one (no duplicate).
            if (persistedId == 0L && presetLevel == PurposeLevel.LIFE && existingLife != null) {
                persistedId = existingLife.id
            }
            if (persistedId != 0L) {
                val g = repo.getById(persistedId)
                if (g == null) {
                    form.value = EditorForm(loading = false, notFound = true)
                } else {
                    form.value = EditorForm(
                        loading = false, isNew = false, text = g.text, level = g.level, parentId = g.parentId,
                        priority = g.priority, targetDateMs = g.targetDateMs, makeTodaysGoal = g.isPrimaryDaily,
                    )
                }
            } else {
                val parent = presetParentId?.let { pid -> active.firstOrNull { it.id == pid } }
                val level = when {
                    presetLevel == PurposeLevel.LIFE -> PurposeLevel.LIFE
                    presetLevel != null && (parent == null || PurposeLogic.isValidParentLevel(presetLevel, parent.level)) -> presetLevel
                    else -> PurposeTree.defaultChildLevel(parent?.level) ?: PurposeLevel.ACTIVITY
                }
                form.value = EditorForm(
                    loading = false, isNew = true, level = level,
                    parentId = if (level == PurposeLevel.LIFE) null else parent?.id,
                    makeTodaysGoal = presetToday && level == PurposeLevel.DAILY,
                )
            }
        }
    }

    fun setText(v: String) = form.update { it.copy(text = v, saveState = clearError(it.saveState)) }
    fun setLevel(v: PurposeLevel) = form.update { it.copy(level = v, makeTodaysGoal = it.makeTodaysGoal && v == PurposeLevel.DAILY) }
    fun setPriority(v: GoalPriority) = form.update { it.copy(priority = v) }
    fun setTargetDate(ms: Long?) = form.update { it.copy(targetDateMs = ms) }
    fun setMakeTodaysGoal(v: Boolean) = form.update { it.copy(makeTodaysGoal = v) }

    /** Choosing a parent keeps the level when valid, otherwise moves to the natural level under it. */
    fun setParent(parentId: Long?) {
        viewModelScope.launch {
            val parentLevel = parentId?.let { repo.getById(it)?.level }
            form.update { f ->
                val level = if (parentLevel == null || PurposeLogic.isValidParentLevel(f.level, parentLevel)) f.level
                else PurposeTree.defaultChildLevel(parentLevel) ?: f.level
                f.copy(parentId = parentId, level = level)
            }
        }
    }

    fun save() {
        val f = form.value
        if (f.saveState == SaveState.Saving || f.loading) return
        if (PurposeLogic.isBlank(f.text)) {
            form.update { it.copy(saveState = SaveState.Error("الرجاء كتابة نص الهدف")) }
            return
        }
        form.update { it.copy(saveState = SaveState.Saving) }
        viewModelScope.launch {
            try {
                val id = repo.saveGoal(
                    GoalInput(
                        id = persistedId, level = f.level, text = f.text,
                        parentId = if (f.level == PurposeLevel.LIFE) null else f.parentId,
                        priority = f.priority, targetDateMs = f.targetDateMs,
                    ),
                )
                persistedId = id
                if (f.level == PurposeLevel.DAILY && f.makeTodaysGoal) repo.setPrimaryDaily(id)
                form.update { it.copy(isNew = false, saveState = SaveState.Success) }
            } catch (e: Exception) {
                form.update { it.copy(saveState = SaveState.Error(purposeErrorAr(e))) }
            }
        }
    }

    private fun clearError(s: SaveState) = if (s is SaveState.Error) SaveState.Idle else s
}
