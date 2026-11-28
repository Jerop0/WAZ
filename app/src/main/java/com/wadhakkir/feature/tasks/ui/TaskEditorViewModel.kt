package com.wadhakkir.feature.tasks.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.ui.SaveState
import com.wadhakkir.feature.purpose.data.GoalPriority
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.purpose.domain.GoalNode
import com.wadhakkir.feature.purpose.domain.PurposeTree
import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskCategory
import com.wadhakkir.feature.tasks.data.TaskInput
import com.wadhakkir.feature.tasks.data.TaskRepository
import com.wadhakkir.feature.tasks.domain.EditScope
import com.wadhakkir.feature.tasks.domain.TaskProblem
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.tasks.domain.Weekdays
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

private data class TaskForm(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val isNew: Boolean = true,
    val title: String = "",
    val notes: String = "",
    val category: TaskCategory = TaskCategory.PERSONAL,
    val purposeId: Long? = null,
    val priority: GoalPriority = GoalPriority.NORMAL,
    val dateEpochDay: Long? = null,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val allDay: Boolean = false,
    val recurrence: Recurrence = Recurrence.NONE,
    val recurrenceDays: Int = 0,
    val isCompleted: Boolean = false,
    /** The stored task is recurring (editing a series). */
    val originalRecurring: Boolean = false,
    /** Done state of the opened occurrence (recurring tasks opened from a day). */
    val occurrenceDone: Boolean = false,
    val askScope: Boolean = false,
    val triedSave: Boolean = false,
    val saveState: SaveState = SaveState.Idle,
)

data class TaskEditorState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val isNew: Boolean = true,
    val title: String = "",
    val notes: String = "",
    val category: TaskCategory = TaskCategory.PERSONAL,
    val purposeId: Long? = null,
    val purposeText: String? = null,
    val priority: GoalPriority = GoalPriority.NORMAL,
    val dateEpochDay: Long? = null,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val durationMinutes: Int? = null,
    val allDay: Boolean = false,
    val recurrence: Recurrence = Recurrence.NONE,
    val recurrenceDays: Int = 0,
    val isCompleted: Boolean = false,
    /** Problems to show now (title-blank only after a save attempt). */
    val problems: List<TaskProblem> = emptyList(),
    val purposeCandidates: List<GoalNode> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val todayEpochDay: Long = LocalDate.now().toEpochDay(),
    /** Editing an existing recurring series. */
    val isSeriesEdit: Boolean = false,
    /** …opened on one specific occurrence (so per-occurrence actions and scopes apply). */
    val occurrenceDay: Long? = null,
    val occurrenceDone: Boolean = false,
    /** Ask "this / this and following / all" before saving. */
    val askScope: Boolean = false,
    val skippedDays: List<Long> = emptyList(),
    val saveState: SaveState = SaveState.Idle,
)

/**
 * Create / edit a task. Presets ([presetDay], [presetStart], [presetPurposeId]) come
 * only from what the user tapped (a day, an hour, a goal) — nothing else is invented.
 */
class TaskEditorViewModel(
    private val tasks: TaskRepository,
    purposes: PurposeRepository,
    settings: Flow<AppSettings>,
    taskId: Long,
    private val presetDay: Long?,
    private val presetStart: Int?,
    private val presetPurposeId: Long?,
    /** The occurrence day a recurring task was opened from (null = whole series). */
    private val occurrenceDay: Long? = null,
) : ViewModel() {

    /** Becomes the saved id after the first save: repeated saves update, never duplicate. */
    private var persistedId: Long = taskId
    private val form = MutableStateFlow(TaskForm())
    private val _closed = MutableStateFlow(false)
    val closed: StateFlow<Boolean> = _closed

    val state: StateFlow<TaskEditorState> = combine(form, purposes.observeAll(), settings, tasks.observeSkippedDays()) { f, goals, s, skips ->
        val all = PurposeTree.flatten(PurposeTree.buildForest(goals))
        val problems = TaskSchedule.validate(f.title, f.dateEpochDay, f.startMinute, f.endMinute, f.allDay, f.recurrence, f.recurrenceDays)
            .filter { it != TaskProblem.BLANK_TITLE || f.triedSave }
        TaskEditorState(
            loading = f.loading, notFound = f.notFound, isNew = f.isNew,
            title = f.title, notes = f.notes, category = f.category,
            purposeId = f.purposeId, purposeText = goals.firstOrNull { it.id == f.purposeId }?.text,
            priority = f.priority, dateEpochDay = f.dateEpochDay,
            startMinute = f.startMinute, endMinute = f.endMinute,
            durationMinutes = TaskSchedule.durationMinutes(f.startMinute, f.endMinute),
            allDay = f.allDay, recurrence = f.recurrence, recurrenceDays = f.recurrenceDays,
            isCompleted = f.isCompleted, problems = problems, purposeCandidates = all,
            settings = s, todayEpochDay = LocalDate.now().toEpochDay(),
            isSeriesEdit = !f.isNew && f.originalRecurring,
            occurrenceDay = if (!f.isNew && f.originalRecurring) occurrenceDay else null,
            occurrenceDone = f.occurrenceDone,
            askScope = f.askScope,
            skippedDays = if (persistedId != 0L) skips[persistedId].orEmpty().sorted() else emptyList(),
            saveState = f.saveState,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TaskEditorState())

    init {
        viewModelScope.launch {
            if (persistedId != 0L) {
                val t = tasks.getById(persistedId)
                form.value = if (t == null) TaskForm(loading = false, notFound = true) else {
                    val recurring = t.recurrence != Recurrence.NONE
                    val onOccurrence = recurring && occurrenceDay != null
                    TaskForm(
                        loading = false, isNew = false, title = t.title, notes = t.notes ?: "",
                        category = t.category, purposeId = t.purposeId, priority = t.priority,
                        // A recurring task opened from a day shows that day.
                        dateEpochDay = if (onOccurrence) occurrenceDay else t.dateEpochDay,
                        startMinute = t.startMinute, endMinute = t.endMinute,
                        allDay = t.allDay, recurrence = t.recurrence, recurrenceDays = t.recurrenceDays,
                        isCompleted = t.isCompleted,
                        originalRecurring = recurring,
                        occurrenceDone = onOccurrence && tasks.observeCompletedDays().first()[t.id]?.contains(occurrenceDay) == true,
                    )
                }
            } else {
                form.value = TaskForm(
                    loading = false, isNew = true, purposeId = presetPurposeId,
                    dateEpochDay = presetDay, startMinute = if (presetDay != null) presetStart else null,
                )
            }
        }
    }

    private fun edit(f: (TaskForm) -> TaskForm) = form.update { f(it).copy(saveState = if (it.saveState is SaveState.Error) SaveState.Idle else it.saveState) }

    fun setTitle(v: String) = edit { it.copy(title = v) }
    fun setNotes(v: String) = edit { it.copy(notes = v) }
    fun setCategory(v: TaskCategory) = edit { it.copy(category = v) }
    fun setPriority(v: GoalPriority) = edit { it.copy(priority = v) }
    fun setPurpose(id: Long?) = edit { it.copy(purposeId = id) }

    /** Clearing the date unschedules the task: times and repetition are cleared too. */
    fun setDate(day: Long?) = edit {
        if (day == null) it.copy(dateEpochDay = null, startMinute = null, endMinute = null, allDay = false, recurrence = Recurrence.NONE, recurrenceDays = 0)
        else it.copy(dateEpochDay = day)
    }

    fun setAllDay(v: Boolean) = edit { if (v) it.copy(allDay = true, startMinute = null, endMinute = null) else it.copy(allDay = false) }

    /** Changing the start keeps an existing duration, so the end moves with it. */
    fun setStart(minute: Int?) = edit { f ->
        val dur = TaskSchedule.durationMinutes(f.startMinute, f.endMinute)
        val end = when {
            minute == null -> null
            dur != null -> TaskSchedule.endForDuration(minute, dur)
            else -> f.endMinute
        }
        f.copy(startMinute = minute, endMinute = end, allDay = false)
    }

    fun setEnd(minute: Int?) = edit { it.copy(endMinute = minute) }

    fun setDuration(minutes: Int) = edit { f ->
        val start = f.startMinute ?: return@edit f
        f.copy(endMinute = TaskSchedule.endForDuration(start, minutes))
    }

    fun setRecurrence(r: Recurrence) = edit { f ->
        val days = if (r == Recurrence.WEEKLY && f.recurrenceDays == 0 && f.dateEpochDay != null) {
            Weekdays.bit(LocalDate.ofEpochDay(f.dateEpochDay).dayOfWeek) // start with the chosen day's weekday
        } else f.recurrenceDays
        f.copy(recurrence = r, recurrenceDays = days)
    }

    fun toggleWeekday(d: java.time.DayOfWeek) = edit { it.copy(recurrenceDays = Weekdays.toggle(it.recurrenceDays, d)) }

    fun save() {
        val f = form.value
        if (f.loading || f.saveState == SaveState.Saving) return
        val problems = TaskSchedule.validate(f.title, f.dateEpochDay, f.startMinute, f.endMinute, f.allDay, f.recurrence, f.recurrenceDays)
        if (problems.isNotEmpty()) {
            form.update { it.copy(triedSave = true, saveState = SaveState.Error(problems.joinToString("\n") { p -> p.messageAr() })) }
            return
        }
        // A recurring task opened on one day: ask what the edit applies to first.
        if (!f.isNew && f.originalRecurring && occurrenceDay != null) {
            form.update { it.copy(triedSave = true, askScope = true) }
            return
        }
        doSave(EditScope.ALL)
    }

    fun confirmScope(scope: EditScope) {
        form.update { it.copy(askScope = false) }
        doSave(scope)
    }

    fun dismissScope() = form.update { it.copy(askScope = false) }

    private fun doSave(scope: EditScope) {
        val f = form.value
        form.update { it.copy(triedSave = true, saveState = SaveState.Saving) }
        viewModelScope.launch {
            try {
                persistedId = tasks.saveEdit(
                    TaskInput(
                        id = persistedId, title = f.title, notes = f.notes, category = f.category,
                        purposeId = f.purposeId, priority = f.priority, dateEpochDay = f.dateEpochDay,
                        startMinute = f.startMinute, endMinute = f.endMinute, allDay = f.allDay,
                        recurrence = f.recurrence, recurrenceDays = f.recurrenceDays,
                    ),
                    occurrenceDay = if (f.originalRecurring) occurrenceDay else null,
                    scope = scope,
                    occurrenceDone = f.occurrenceDone,
                )
                form.update { it.copy(isNew = false, saveState = SaveState.Success) }
            } catch (e: Exception) {
                form.update { it.copy(saveState = SaveState.Error(taskErrorAr(e))) }
            }
        }
    }

    /** Mark only the opened occurrence done / not done. */
    fun toggleOccurrenceDone() {
        val day = occurrenceDay ?: return
        val f = form.value
        if (persistedId == 0L || !f.originalRecurring) return
        viewModelScope.launch {
            try {
                tasks.setDone(persistedId, day, !f.occurrenceDone)
                form.update { it.copy(occurrenceDone = !f.occurrenceDone) }
            } catch (e: Exception) { form.update { it.copy(saveState = SaveState.Error(taskErrorAr(e))) } }
        }
    }

    /** Skip only the opened occurrence, then close. Reversible from the skipped list. */
    fun skipOccurrence() {
        val day = occurrenceDay ?: return
        if (persistedId == 0L || !form.value.originalRecurring) return
        viewModelScope.launch {
            try { tasks.skipOccurrence(persistedId, day); _closed.value = true } catch (e: Exception) {
                form.update { it.copy(saveState = SaveState.Error(taskErrorAr(e))) }
            }
        }
    }

    fun restoreSkipped(day: Long) {
        if (persistedId == 0L) return
        viewModelScope.launch {
            try { tasks.restoreOccurrence(persistedId, day) } catch (e: Exception) {
                form.update { it.copy(saveState = SaveState.Error(taskErrorAr(e))) }
            }
        }
    }

    /** One-time tasks only (recurring ones complete per day from the schedule). */
    fun toggleCompleted() {
        val f = form.value
        if (persistedId == 0L || f.recurrence != Recurrence.NONE) return
        viewModelScope.launch {
            try {
                tasks.setDone(persistedId, f.dateEpochDay, !f.isCompleted)
                form.update { it.copy(isCompleted = !f.isCompleted) }
            } catch (e: Exception) {
                form.update { it.copy(saveState = SaveState.Error(taskErrorAr(e))) }
            }
        }
    }

    fun archive() {
        if (persistedId == 0L) return
        viewModelScope.launch {
            try { tasks.archive(persistedId); _closed.value = true } catch (e: Exception) {
                form.update { it.copy(saveState = SaveState.Error(taskErrorAr(e))) }
            }
        }
    }
}
