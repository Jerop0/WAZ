package com.wadhakkir.feature.protectedday.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.feature.protectedday.data.ProtectedDayRepository
import com.wadhakkir.feature.protectedday.domain.Commitment
import com.wadhakkir.feature.protectedday.domain.CommitmentKind
import com.wadhakkir.feature.protectedday.domain.CommitmentUnit
import com.wadhakkir.feature.protectedday.domain.Requirement
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class TemplateEditorUiState(
    val loading: Boolean = true,
    val commitments: List<Commitment> = emptyList(),
)

class TemplateEditorViewModel(
    private val repository: ProtectedDayRepository,
) : ViewModel() {

    private val _draft = MutableStateFlow<List<Commitment>?>(null)
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    val state: StateFlow<TemplateEditorUiState> = combine(
        repository.observeTemplate(),
        _draft,
    ) { saved, draft ->
        TemplateEditorUiState(loading = false, commitments = draft ?: saved)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TemplateEditorUiState())

    fun addCommitment() {
        val current = state.value.commitments
        val next = current + Commitment(
            id = UUID.randomUUID().toString(),
            title = "",
            kind = CommitmentKind.CUSTOM,
            requirement = Requirement.REQUIRED,
            unit = CommitmentUnit.COUNT,
            target = 1,
        )
        _draft.value = next
    }

    fun updateCommitment(id: String, transform: (Commitment) -> Commitment) {
        val next = state.value.commitments.map { if (it.id == id) transform(it) else it }
        _draft.value = next
    }

    fun setTitle(id: String, title: String) = updateCommitment(id) { it.copy(title = title) }
    fun setKind(id: String, kind: CommitmentKind) = updateCommitment(id) { it.copy(kind = kind) }
    fun setRequirement(id: String, requirement: Requirement) = updateCommitment(id) { it.copy(requirement = requirement) }
    fun setUnit(id: String, unit: CommitmentUnit) = updateCommitment(id) { it.copy(unit = unit) }
    fun setTarget(id: String, target: Int) = updateCommitment(id) { it.copy(target = target.coerceAtLeast(1)) }

    fun removeCommitment(id: String) {
        _draft.value = state.value.commitments.filter { it.id != id }
    }

    fun moveUp(id: String) = reorder(id, -1)
    fun moveDown(id: String) = reorder(id, +1)

    private fun reorder(id: String, delta: Int) {
        val list = state.value.commitments.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return
        val newIndex = (index + delta).coerceIn(0, list.lastIndex)
        if (newIndex == index) return
        val item = list.removeAt(index)
        list.add(newIndex, item)
        _draft.value = list
    }

    fun save() {
        viewModelScope.launch {
            runCatching { repository.saveTemplate(state.value.commitments) }
                .onSuccess {
                    _draft.value = null
                    _message.value = "حُفظت القالب"
                }
                .onFailure { _message.value = "تعذّر حفظ القالب" }
        }
    }
}
