package com.wadhakkir.feature.reminder.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.feature.reminder.data.ReminderPreferencesRepository
import com.wadhakkir.feature.reminder.data.ReminderRepository
import com.wadhakkir.feature.reminder.data.ReminderSentenceDao
import com.wadhakkir.feature.reminder.domain.Sentence
import com.wadhakkir.feature.reminder.domain.SentenceCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SentenceLibraryUiState(
    val catalog: List<Sentence> = emptyList(),
    val userSentences: List<Sentence> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val filter: SentenceCategory? = null,
    val showOnlyFavorites: Boolean = false,
)

class SentenceLibraryViewModel(
    prefs: ReminderPreferencesRepository,
    dao: ReminderSentenceDao,
) : ViewModel() {

    private val repository = ReminderRepository(prefs, dao)

    private val _filter = MutableStateFlow<SentenceCategory?>(null)
    private val _showOnlyFavorites = MutableStateFlow(false)

    val uiState: StateFlow<SentenceLibraryUiState> = combine(
        _filter,
        _showOnlyFavorites,
        repository.userSentences,
        repository.favorites,
    ) { filter, onlyFavorites, user, favorites ->
        SentenceLibraryUiState(
            catalog = repository.catalog,
            userSentences = user,
            favorites = favorites,
            filter = filter,
            showOnlyFavorites = onlyFavorites,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SentenceLibraryUiState(catalog = repository.catalog))

    fun setFilter(category: SentenceCategory?) {
        _filter.value = category
    }

    fun toggleFavoritesOnly() {
        _showOnlyFavorites.value = !_showOnlyFavorites.value
    }

    fun toggleFavorite(sentence: Sentence) {
        viewModelScope.launch { repository.toggleFavorite(sentence) }
    }

    fun addUserSentence(text: String, category: SentenceCategory) {
        viewModelScope.launch {
            if (text.isBlank()) return@launch
            repository.addUserSentence(text, category)
        }
    }

    fun deleteUserSentence(sentence: Sentence) {
        viewModelScope.launch {
            repository.deleteUserSentence(sentence.id)
        }
    }
}
