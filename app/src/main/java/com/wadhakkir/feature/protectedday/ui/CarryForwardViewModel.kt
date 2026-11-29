package com.wadhakkir.feature.protectedday.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.feature.protectedday.data.ProtectedDayRepository
import com.wadhakkir.feature.protectedday.domain.Commitment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * UI state for one carry-forward review item. [selected] means the user wants to
 * bring this unresolved commitment into today.
 */
data class CarryItem(
    val commitment: Commitment,
    val selected: Boolean,
)

data class CarryForwardUiState(
    val loading: Boolean = true,
    val fromDay: Long = 0L,
    val toDay: Long = 0L,
    val items: List<CarryItem> = emptyList(),
)

class CarryForwardViewModel(
    private val repository: ProtectedDayRepository,
    fromEpochDay: Long? = null,
    toEpochDay: Long? = null,
) : ViewModel() {

    private val today: Long = repository.todayEpochDay()
    val fromDay: Long = fromEpochDay ?: (today - 1)
    val toDay: Long = toEpochDay ?: today

    private val _selected = MutableStateFlow<Set<String>>(emptySet())
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    private val _unresolved = MutableStateFlow<List<Commitment>>(emptyList())

    val state: StateFlow<CarryForwardUiState> = kotlinx.coroutines.flow.combine(
        _unresolved,
        _selected,
    ) { list, selected ->
        CarryForwardUiState(
            loading = false,
            fromDay = fromDay,
            toDay = toDay,
            items = list.map { CarryItem(it, selected.contains(it.id)) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CarryForwardUiState(loading = true, fromDay = fromDay, toDay = toDay))

    init {
        viewModelScope.launch {
            runCatching {
                // Ensure today's snapshot exists before carrying forward into it.
                repository.getOrCreateSnapshot(toDay)
                repository.unresolvedForReview(fromDay)
            }.onSuccess { list ->
                _unresolved.value = list
            }.onFailure {
                _message.value = "تعذّر تحميل الالتزامات المتبقية"
            }
        }
    }

    fun toggle(id: String) {
        val current = _selected.value
        _selected.value = if (current.contains(id)) current - id else current + id
    }

    fun carryForward(onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching {
                repository.carryForward(fromDay, toDay, _selected.value)
            }.onSuccess {
                _message.value = "نُقلت الالتزامات المختارة إلى اليوم"
                onDone()
            }.onFailure {
                _message.value = "تعذّر نقل الالتزامات"
            }
        }
    }

    /** Format an epoch day as a short Arabic date label, e.g. "أمس" or a calendar date. */
    fun dayLabel(day: Long): String {
        val date = LocalDate.ofEpochDay(day)
        return "${date.dayOfMonth} ${monthName(date.monthValue)}"
    }

    private fun monthName(m: Int): String = when (m) {
        1 -> "يناير"
        2 -> "فبراير"
        3 -> "مارس"
        4 -> "أبريل"
        5 -> "مايو"
        6 -> "يونيو"
        7 -> "يوليو"
        8 -> "أغسطس"
        9 -> "سبتمبر"
        10 -> "أكتوبر"
        11 -> "نوفمبر"
        12 -> "ديسمبر"
        else -> ""
    }
}
