package com.wadhakkir.feature.mytime

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.availability.data.AvailabilityRepository
import com.wadhakkir.feature.availability.domain.AvailabilityMath
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.tasks.data.TaskEntity
import com.wadhakkir.feature.tasks.data.TaskRepository
import com.wadhakkir.feature.tasks.domain.TaskOccurrence
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.tasks.ui.taskErrorAr
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate

data class DayCell(
    val epochDay: Long,
    val weekday: DayOfWeek,
    val count: Int,
    val doneCount: Int,
    val isToday: Boolean,
    val isSelected: Boolean,
)

data class MyTimeState(
    val loading: Boolean = true,
    val today: Long = WaDates.todayEpochDay(),
    val selectedDay: Long = WaDates.todayEpochDay(),
    val week: List<DayCell> = emptyList(),
    val agenda: List<TaskOccurrence> = emptyList(),
    val conflicts: Set<Long> = emptySet(),
    val unscheduled: List<TaskEntity> = emptyList(),
    /** goal id → goal text, for "يخدم: …" on each task. */
    val goalText: Map<Long, String> = emptyMap(),
    val settings: AppSettings = AppSettings(),
    /** Declared free-time ranges for the selected day (closed hour ranges). */
    val availableRanges: List<IntRange> = emptyList(),
    val hasDeclaredAvailabilityToday: Boolean = false,
    /** Timed tasks on the selected day that fall outside declared free time. */
    val outsideAvailabilityIds: Set<Long> = emptySet(),
)

class MyTimeViewModel(
    private val tasks: TaskRepository,
    purposes: PurposeRepository,
    availability: AvailabilityRepository,
    settings: Flow<AppSettings>,
) : ViewModel() {

    private val selected = MutableStateFlow(WaDates.todayEpochDay())
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    private val perDay = combine(tasks.observeCompletedDays(), tasks.observeSkippedDays(), availability.observe()) { done, skips, avail ->
        Triple(done, skips, avail)
    }

    val state: StateFlow<MyTimeState> = combine(
        tasks.observeActive(), perDay, purposes.observeAll(), settings, selected,
    ) { all, (done, skips, avail), goals, s, day ->
        val today = WaDates.todayEpochDay()
        val agenda = TaskSchedule.dayAgenda(all, day, done, skips)
        val dow = LocalDate.ofEpochDay(day).dayOfWeek
        val outside = agenda.filter { it.isTimed }.filter { occ ->
            AvailabilityMath.outsideAvailability(avail, dow, occ.task.startMinute!!, occ.task.endMinute ?: (occ.task.startMinute!! + 1))
        }.map { it.task.id }.toSet()
        MyTimeState(
            loading = false,
            today = today,
            selectedDay = day,
            week = TaskSchedule.weekOf(day, s.firstDayOfWeek).map { d ->
                val items = TaskSchedule.dayAgenda(all, d, done, skips)
                DayCell(d, LocalDate.ofEpochDay(d).dayOfWeek, items.size, items.count { it.done }, d == today, d == day)
            },
            agenda = agenda,
            conflicts = TaskSchedule.conflicts(agenda),
            unscheduled = TaskSchedule.unscheduled(all),
            goalText = goals.associate { it.id to it.text },
            settings = s,
            availableRanges = avail.rangesOf(dow),
            hasDeclaredAvailabilityToday = avail.hoursOf(dow).isNotEmpty(),
            outsideAvailabilityIds = outside,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MyTimeState())

    fun selectDay(day: Long) { selected.value = day }
    fun shiftWeek(weeks: Int) { selected.value = selected.value + 7L * weeks }
    fun goToToday() { selected.value = WaDates.todayEpochDay() }

    fun toggle(occ: TaskOccurrence) = act(if (occ.done) null else "أحسنت، تم تسجيل الإنجاز") {
        tasks.setDone(occ.task.id, occ.epochDay, !occ.done)
    }

    fun toggleUnscheduled(t: TaskEntity) = act(if (t.isCompleted) null else "أحسنت، تم تسجيل الإنجاز") {
        tasks.setDone(t.id, null, !t.isCompleted)
    }

    private fun act(success: String?, block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block(); if (success != null) _message.value = success } catch (e: Exception) { _message.value = taskErrorAr(e) }
        }
    }
}
