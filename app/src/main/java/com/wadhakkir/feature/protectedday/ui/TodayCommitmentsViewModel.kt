package com.wadhakkir.feature.protectedday.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.feature.protectedday.data.ProtectedDayRepository
import com.wadhakkir.feature.protectedday.domain.ProtectedDay
import com.wadhakkir.feature.protectedday.domain.ProtectedDayPlan
import com.wadhakkir.feature.protectedday.domain.ProtectedStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZoneId

data class TodayCommitmentsUiState(
    val loading: Boolean = true,
    val plan: ProtectedDayPlan = ProtectedDayPlan(epochDay = 0L),
    val status: ProtectedStatus = ProtectedDay.status(ProtectedDayPlan(epochDay = 0L), 0),
    val nowMinute: Int = 0,
)

class TodayCommitmentsViewModel(
    private val repository: ProtectedDayRepository,
) : ViewModel() {

    private val today: Long = repository.todayEpochDay()
    private val zone: ZoneId = ZoneId.systemDefault()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    private fun currentMinute(): Int {
        val now = LocalTime.now(zone)
        return now.hour * 60 + now.minute
    }

    private val minuteTick: Flow<Int> = flow {
        while (true) {
            emit(currentMinute())
            delay(60_000)
        }
    }.onStart { emit(currentMinute()) }

    val state: StateFlow<TodayCommitmentsUiState> = combine(
        repository.observeSnapshot(today),
        minuteTick,
    ) { plan, now ->
        val p = plan ?: repository.getOrCreateSnapshot(today)
        TodayCommitmentsUiState(
            loading = false,
            plan = p,
            status = ProtectedDay.status(p, now),
            nowMinute = now,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayCommitmentsUiState())

    fun setActive(active: Boolean) = act { repository.setActive(today, active) }

    fun emergencyExit() = act {
        val until = state.value.nowMinute + 10
        repository.setEmergencyExit(today, until)
        _message.value = "أُطلق الجهاز لمدة 10 دقائق"
    }

    fun addProgress(id: String, delta: Int) = act {
        repository.addProgress(today, id, delta, state.value.nowMinute)
    }

    fun setDone(id: String, done: Boolean) = act {
        repository.setDone(today, id, done, state.value.nowMinute)
    }

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
                .onFailure { _message.value = "تعذّر تنفيذ العملية" }
        }
    }
}
