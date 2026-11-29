package com.wadhakkir.feature.reminder.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderSentenceDao {

    @Query("SELECT * FROM reminder_user_sentence ORDER BY createdAtMs ASC")
    fun observeAll(): Flow<List<ReminderUserSentenceEntity>>

    @Query("SELECT * FROM reminder_user_sentence ORDER BY createdAtMs ASC")
    suspend fun getAll(): List<ReminderUserSentenceEntity>

    @Insert
    suspend fun insert(entity: ReminderUserSentenceEntity): Long

    @Update
    suspend fun update(entity: ReminderUserSentenceEntity)

    @Query("DELETE FROM reminder_user_sentence WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT source, sentenceId FROM reminder_favorite ORDER BY addedAtMs DESC")
    fun observeFavorites(): Flow<List<ReminderFavoriteRow>>

    @Query("SELECT source, sentenceId FROM reminder_favorite ORDER BY addedAtMs DESC")
    suspend fun getFavorites(): List<ReminderFavoriteRow>

    @Query("INSERT OR REPLACE INTO reminder_favorite (source, sentenceId, addedAtMs) VALUES (:source, :sentenceId, :addedAtMs)")
    suspend fun addFavorite(source: String, sentenceId: Long, addedAtMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM reminder_favorite WHERE source = :source AND sentenceId = :sentenceId")
    suspend fun removeFavorite(source: String, sentenceId: Long)

    @Query("DELETE FROM reminder_favorite WHERE source = 'USER' AND sentenceId = :userSentenceId")
    suspend fun removeFavoritesForUserSentence(userSentenceId: Long)
}

/**
 * Lightweight projection for favorite refs; Room maps multiple columns to a data class.
 */
data class ReminderFavoriteRow(val source: String, val sentenceId: Long)
