package com.wadhakkir.feature.purpose.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.data.PurposeRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PurposeUiState(
    val lifePurpose: PurposeEntity? = null,
    val dailyPurpose: PurposeEntity? = null,
    val all: List<PurposeEntity> = emptyList(),
)

class PurposeViewModel(private val repo: PurposeRepository) : ViewModel() {

    val uiState: StateFlow<PurposeUiState> =
        combine(
            repo.observeLifePurpose(),
            repo.observePrimaryDaily(),
            repo.observeAll(),
        ) { life, daily, all -> PurposeUiState(life, daily, all) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PurposeUiState())

    fun addPurpose(level: PurposeLevel, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch { repo.add(level, text) }
    }

    fun setLifePurpose(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch { repo.add(PurposeLevel.LIFE, text) }
    }

    fun setDailyPurpose(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repo.setPrimaryDaily(
                PurposeEntity(
                    level = PurposeLevel.DAILY,
                    text = text.trim(),
                    isPrimaryDaily = true,
                    createdAtMs = now,
                    updatedAtMs = now,
                ),
            )
        }
    }

    fun edit(entity: PurposeEntity, newText: String) {
        viewModelScope.launch { repo.edit(entity, newText) }
    }

    fun delete(entity: PurposeEntity) {
        viewModelScope.launch { repo.delete(entity) }
    }

    class Factory(private val repo: PurposeRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PurposeViewModel(repo) as T
    }
}
