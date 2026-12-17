package com.wadhakkir.feature.reminder.data

import com.wadhakkir.feature.reminder.domain.ReminderSlot

import com.wadhakkir.feature.reminder.domain.CategoryFilter
import com.wadhakkir.feature.reminder.domain.ReminderSchedule
import com.wadhakkir.feature.reminder.domain.ReminderSettings
import com.wadhakkir.feature.reminder.domain.RotationMode
import com.wadhakkir.feature.reminder.domain.RotationState
import com.wadhakkir.feature.reminder.domain.Sentence
import com.wadhakkir.feature.reminder.domain.SentenceRotation
import com.wadhakkir.feature.reminder.domain.SentenceSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.ZoneId

/**
 * Coordinates the built-in sentence catalog, user sentences, favorites and rotation.
 *
 * This repository is deliberately independent from alarm scheduling and notification
 * delivery; those live in [ReminderAlarmScheduler] and [ReminderNotifier].
 */
class ReminderRepository(
    private val prefs: ReminderPreferencesRepository,
    private val dao: ReminderSentenceDao,
) {

    /** All built-in catalog sentences. */
    val catalog: List<Sentence> = SentenceCatalog.all

    /** User-created sentences as a flow. */
    val userSentences: Flow<List<Sentence>> = dao.observeAll()
        .map { list -> list.map { it.toDomain() } }

    /** Favorite refs as a flow. */
    val favorites: Flow<Set<String>> = dao.observeFavorites()
        .map { rows -> rows.map { "${it.source}:${it.sentenceId}" }.toSet() }

    /** Combined stream of current settings and rotation state. */
    val settings: Flow<ReminderSettings> = prefs.settings

    val rotationState: Flow<RotationState> = prefs.rotationState

    /**
     * Build the eligible pool according to the current [categoryFilter].
     */
    suspend fun eligiblePool(categoryFilter: CategoryFilter): List<Sentence> {
        val user = dao.getAll().map { it.toDomain() }
        return SentenceRotation.eligiblePool(catalog, user, categoryFilter)
    }

    /**
     * Pick the next sentence to show and advance persisted rotation state.
     */
    suspend fun nextSentence(settings: ReminderSettings, state: RotationState): Sentence {
        val pool = eligiblePool(settings.categoryFilter)
        val (sentence, nextState) = SentenceRotation.next(pool, state)
        prefs.saveRotationState(nextState)
        return sentence
    }

    /**
     * Re-initialise rotation when the user changes mode or filter. Preserves the
     * last shown ref so the cycle boundary no-repeat rule still holds.
     */
    suspend fun resetRotation(settings: ReminderSettings) {
        val pool = eligiblePool(settings.categoryFilter)
        val state = SentenceRotation.initialState(settings.rotationMode, pool, prefs.rotationState.first().lastRef)
        prefs.saveRotationState(state)
    }

    /**
     * Compute the next alarm time from the current settings.
     */
    suspend fun nextReminderTime(nowEpochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long? =
        nextSlot(nowEpochMs, zone)?.atMs

    suspend fun nextSlot(nowEpochMs: Long, zone: ZoneId = ZoneId.systemDefault()): ReminderSlot? =
        ReminderSchedule.nextSlot(prefs.settings.first(), nowEpochMs, zone)

    /**
     * Record that a reminder was just shown. Returns the updated settings.
     */
    suspend fun recordShown(shownAtEpochMs: Long, zone: ZoneId = ZoneId.systemDefault(), delivered: Boolean = true): ReminderSettings {
        prefs.updateSettings { current ->
            ReminderSchedule.recordShown(current, shownAtEpochMs, zone, delivered)
        }
        return prefs.settings.first()
    }

    /** Pause reminders for a duration. */
    suspend fun pauseUntil(untilEpochMs: Long) {
        prefs.updateSettings { current -> ReminderSchedule.pauseUntil(current, untilEpochMs) }
    }

    /** Resume reminders. */
    suspend fun resume() {
        prefs.updateSettings { current -> ReminderSchedule.resume(current) }
    }

    /** Update the full settings block (e.g. from the UI). */
    suspend fun updateSettings(transform: (ReminderSettings) -> ReminderSettings) {
        prefs.updateSettings(transform)
    }

    /** Toggle favorite status for a sentence. */
    suspend fun toggleFavorite(sentence: Sentence) {
        val current = dao.getFavorites().map { "${it.source}:${it.sentenceId}" }.toSet()
        if (current.contains(sentence.ref)) {
            dao.removeFavorite(sentence.source.name, sentence.id)
        } else {
            dao.addFavorite(sentence.source.name, sentence.id)
        }
    }

    /** Add a user sentence and re-initialise rotation so it can appear. */
    suspend fun addUserSentence(text: String, category: com.wadhakkir.feature.reminder.domain.SentenceCategory): Sentence {
        val entity = ReminderUserSentenceEntity(
            text = text.trim(),
            category = category.name,
            createdAtMs = System.currentTimeMillis(),
        )
        val id = dao.insert(entity)
        resetRotation(prefs.settings.first())
        return entity.copy(id = id).toDomain()
    }

    /** Delete a user sentence and clean up its favorites. */
    suspend fun deleteUserSentence(id: Long) {
        dao.removeFavoritesForUserSentence(id)
        dao.delete(id)
        resetRotation(prefs.settings.first())
    }

    // --- General content reminders (Posts/Intention/Good Character), separate from sentences ---

    suspend fun includeContentInReminders(): Boolean = prefs.includeContentInReminders()
    suspend fun contentNotificationSettings(): ContentNotificationSettings = prefs.contentNotificationSettingsOnce()
    suspend fun nextTickIndex(): Int = prefs.nextTickIndex()
    suspend fun contentReminderHistory(): ContentReminderHistory = prefs.contentReminderHistory()
    suspend fun recordContentShown(ref: String, type: String, topicId: String?) =
        prefs.recordContentShown(ref, type, topicId)

    /** Reset daily counters if the local day has changed. */
    suspend fun reconcileDayCounters(nowEpochMs: Long, zone: ZoneId = ZoneId.systemDefault()) {
        val today = com.wadhakkir.core.time.WaDates.epochDayOf(nowEpochMs, zone)
        prefs.resetDailyCountIfDayChanged(today)
    }
}
