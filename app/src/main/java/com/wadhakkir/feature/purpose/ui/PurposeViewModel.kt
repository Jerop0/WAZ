package com.wadhakkir.feature.purpose.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.purpose.domain.PurposeLogic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PurposeUiState(
    val lifePurpose: PurposeEntity? = null,
    val dailyPurpose: PurposeEntity? = null,
    val all: List<PurposeEntity> = emptyList(),
)

/** Explicit, observable outcome of a save so the UI never navigates before it lands. */
sealed interface SaveState {
    data object Idle : SaveState
    data object Saving : SaveState
    data object Success : SaveState
    data class Error(val messageAr: String) : SaveState
}

class PurposeViewModel(private val repo: PurposeRepository) : ViewModel() {

    val uiState: StateFlow<PurposeUiState> =
        combine(
            repo.observeLifePurpose(),
            repo.observePrimaryDaily(),
            repo.observeAll(),
        ) { life, daily, all -> PurposeUiState(life, daily, all) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PurposeUiState())

    private val _saveState = MutableStateFlow<SaveState>(SaveState.Idle)
    val saveState: StateFlow<SaveState> = _saveState.asStateFlow()

    fun clearSaveState() { _saveState.value = SaveState.Idle }

    /**
     * Save the setup form: life and/or today's goal. Both fields optional, but at
     * least one must be non-blank. Emits Saving → Success/Error so the screen can wait.
     */
    fun saveSetup(lifeText: String, dailyText: String) {
        if (_saveState.value == SaveState.Saving) return // ignore duplicate taps
        val hasLife = !PurposeLogic.isBlank(lifeText)
        val hasDaily = !PurposeLogic.isBlank(dailyText)
        if (!hasLife && !hasDaily) {
            _saveState.value = SaveState.Error("اكتب هدفاً واحداً على الأقل")
            return
        }
        _saveState.value = SaveState.Saving
        viewModelScope.launch {
            try {
                if (hasLife) repo.saveLifePurpose(lifeText)
                if (hasDaily) repo.saveDailyPurpose(dailyText)
                _saveState.value = SaveState.Success
            } catch (e: PurposeRepository.BlankTextException) {
                _saveState.value = SaveState.Error("الرجاء كتابة نص الهدف")
            } catch (e: Exception) {
                _saveState.value = SaveState.Error("تعذّر الحفظ، حاول مرة أخرى")
            }
        }
    }

    // --- Hierarchy operations (issue #2) ---

    fun addPurpose(level: PurposeLevel, text: String, parentId: Long? = null) = runSave {
        repo.add(level, text, parentId)
    }

    fun editPurpose(id: Long, newText: String) = runSave { repo.edit(id, newText) }

    fun reparent(id: Long, newParentId: Long?) = runSave { repo.reparent(id, newParentId) }

    fun archive(id: Long, reparentChildrenTo: Long? = null) = runSave {
        repo.archive(id, reparentChildrenTo)
    }

    fun reorder(orderedIds: List<Long>) = runSave { repo.reorder(orderedIds) }

    private fun runSave(block: suspend () -> Unit) {
        if (_saveState.value == SaveState.Saving) return
        _saveState.value = SaveState.Saving
        viewModelScope.launch {
            try {
                block()
                _saveState.value = SaveState.Success
            } catch (e: PurposeRepository.BlankTextException) {
                _saveState.value = SaveState.Error("الرجاء كتابة نص الهدف")
            } catch (e: PurposeRepository.InvalidHierarchyException) {
                _saveState.value = SaveState.Error("لا يمكن إنشاء هذا الارتباط")
            } catch (e: Exception) {
                _saveState.value = SaveState.Error("تعذّر الحفظ، حاول مرة أخرى")
            }
        }
    }

    class Factory(private val repo: PurposeRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PurposeViewModel(repo) as T
    }
}
