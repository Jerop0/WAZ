package com.wadhakkir.feature.reminder.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * In-memory fallback implementation of [ReminderSentenceDao] used by receivers when
 * the integration layer has not yet supplied the real Room-backed DAO. It keeps the
 * receivers self-contained and compiling without touching shared DI files.
 */
class InMemoryReminderSentenceDao : ReminderSentenceDao {

    private val sentences = MutableStateFlow(emptyList<ReminderUserSentenceEntity>())
    private val favorites = MutableStateFlow(emptyList<ReminderFavoriteRow>())

    override fun observeAll(): Flow<List<ReminderUserSentenceEntity>> = sentences

    override suspend fun getAll(): List<ReminderUserSentenceEntity> = sentences.value

    override suspend fun insert(entity: ReminderUserSentenceEntity): Long {
        val id = (sentences.value.maxOfOrNull { it.id } ?: 0L) + 1
        sentences.value = sentences.value + entity.copy(id = id)
        return id
    }

    override suspend fun update(entity: ReminderUserSentenceEntity) {
        sentences.value = sentences.value.map { if (it.id == entity.id) entity else it }
    }

    override suspend fun delete(id: Long) {
        sentences.value = sentences.value.filter { it.id != id }
    }

    override fun observeFavorites(): Flow<List<ReminderFavoriteRow>> = favorites

    override suspend fun getFavorites(): List<ReminderFavoriteRow> = favorites.value

    override suspend fun addFavorite(source: String, sentenceId: Long, addedAtMs: Long) {
        if (favorites.value.none { it.source == source && it.sentenceId == sentenceId }) {
            favorites.value = favorites.value + ReminderFavoriteRow(source, sentenceId)
        }
    }

    override suspend fun removeFavorite(source: String, sentenceId: Long) {
        favorites.value = favorites.value.filter { !(it.source == source && it.sentenceId == sentenceId) }
    }

    override suspend fun removeFavoritesForUserSentence(userSentenceId: Long) {
        favorites.value = favorites.value.filter { !(it.source == "USER" && it.sentenceId == userSentenceId) }
    }
}
