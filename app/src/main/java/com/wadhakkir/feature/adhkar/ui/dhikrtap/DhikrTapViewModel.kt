package com.wadhakkir.feature.adhkar.ui.dhikrtap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.adhkar.data.DhikrEntity
import com.wadhakkir.feature.adhkar.data.DhikrRepository
import com.wadhakkir.feature.adhkar.domain.DhikrTapConfig
import com.wadhakkir.feature.adhkar.domain.DhikrTapMode
import com.wadhakkir.feature.adhkar.domain.DhikrTapSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The 7 seeded dhikr the brief lists. */
val DhikrTapSeeds: List<String> = listOf(
    "استغفر الله",
    "الحمد لله",
    "الله أكبر",
    "لا إله إلا الله",
    "سبحان الله",
    "لا حول ولا قوة إلا بالله",
    "اللهم صل وسلم على نبينا محمد",
)

data class DhikrTapEntryState(
    val loading: Boolean = true,
    val adhkar: List<DhikrEntity> = emptyList(),
)

/**
 * Entry step: show the selectable adhkar (seeded idempotently) and let the user pick a mode
 * before navigating to the game. No game logic lives here.
 */
class DhikrTapEntryViewModel(
    private val repository: DhikrRepository,
) : ViewModel() {

    init {
        viewModelScope.launch { repository.ensureSeeds(DhikrTapSeeds) }
    }

    val state: StateFlow<DhikrTapEntryState> =
        repository.observeActive(WaDates.todayEpochDay())
            .map { DhikrTapEntryState(loading = false, adhkar = it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DhikrTapEntryState())
}

/**
 * Game-session state kept in-memory. Each successful [tap] increments the per-dhikr counter
 * via the existing [DhikrRepository] (no schema change) and advances the session. The
 * monotonic `nextTapId` + the session's duplicate-tap guard protect against race-condition
 * double counting under rapid taps.
 */
data class DhikrTapGameState(
    val dhikr: DhikrEntity? = null,
    val session: DhikrTapSession = DhikrTapSession(mode = DhikrTapMode.Free),
    val justCompleted: Boolean = false,
)

class DhikrTapGameViewModel(
    private val repository: DhikrRepository,
    private val dhikrId: Long,
    initialMode: DhikrTapMode,
    val config: DhikrTapConfig = DhikrTapConfig(),
) : ViewModel() {

    private val mode = MutableStateFlow(initialMode)
    private val session = MutableStateFlow(DhikrTapSession(mode = initialMode))
    private val justCompleted = MutableStateFlow(false)
    private val dhikrFlow: StateFlow<DhikrEntity?> =
        repository.observeActive(WaDates.todayEpochDay())
            .map { list -> list.firstOrNull { it.id == dhikrId } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val state: StateFlow<DhikrTapGameState> =
        combine(dhikrFlow, session, justCompleted) { d, s, done ->
            DhikrTapGameState(dhikr = d, session = s, justCompleted = done)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DhikrTapGameState())

    private var tapCounter: Long = 0L

    /** Called by the UI when the orb is tapped. Returns the tapId so the UI can key the next spawn. */
    fun tap(): Long {
        val id = ++tapCounter
        val (next, done) = session.value.onTap(id)
        if (next.count != session.value.count) {
            session.value = next
            if (done) justCompleted.value = true
            viewModelScope.launch { repository.increment(dhikrId, delta = 1) }
        }
        return id
    }

    fun pause() { session.value = session.value.paused(true) }
    fun resume() { session.value = session.value.paused(false) }
    fun acknowledgeCompletion() { justCompleted.value = false }

    /** Start a new session in the same dhikr with (potentially) a new mode. */
    fun restart(newMode: DhikrTapMode = mode.value) {
        mode.value = newMode
        session.value = DhikrTapSession(mode = newMode)
        justCompleted.value = false
    }
}
