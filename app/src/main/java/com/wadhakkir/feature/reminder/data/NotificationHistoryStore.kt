package com.wadhakkir.feature.reminder.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.feature.reminder.domain.DeliveryRecord
import com.wadhakkir.feature.reminder.domain.RotationCategory
import com.wadhakkir.feature.reminder.domain.RotationCodec
import com.wadhakkir.feature.reminder.domain.RotationConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.notificationRotationStore: DataStore<Preferences> by preferencesDataStore(name = "notification_rotation")

/** Which categories of the general stream the user allows, plus the topic cooldown. */
data class RotationPrefs(
    val posts: Boolean = true,
    val adhkar: Boolean = true,
    val prayer: Boolean = true,
    val hereafter: Boolean = true,
    val workRizq: Boolean = true,
    val intention: Boolean = true,
    val topicCooldownHours: Int = 6,
    /**
     * The legacy 100-sentence catalog is preserved but no longer a random source of the general
     * stream; it joins only when the user explicitly enables it.
     */
    val legacySentences: Boolean = false,
) {
    fun enabledCategories(): Set<RotationCategory> = buildSet {
        if (posts) add(RotationCategory.POST)
        if (adhkar) add(RotationCategory.ADHKAR)
        if (prayer) add(RotationCategory.PRAYER)
        if (hereafter) add(RotationCategory.HEREAFTER)
        if (workRizq) add(RotationCategory.WORK_RIZQ)
        if (intention) add(RotationCategory.INTENTION)
    }

    fun toConfig(): RotationConfig = RotationConfig(
        enabled = enabledCategories(),
        topicCooldownMs = topicCooldownHours.coerceIn(0, 72) * RotationConfig.HOUR_MS,
    )
}

/**
 * Local-only delivery history and deferred queue. It records WHAT was delivered and WHEN so the
 * rotation can avoid repeats; it is never uploaded and survives restarts and reboots (DataStore).
 */
class NotificationHistoryStore(context: Context) {
    private val store = context.applicationContext.notificationRotationStore

    private object K {
        val HISTORY = stringPreferencesKey("history")
        val QUEUE = stringPreferencesKey("queue")
        val POSTS = booleanPreferencesKey("cat_posts")
        val LEGACY_SENTENCES = booleanPreferencesKey("legacy_sentences")
        val ADHKAR = booleanPreferencesKey("cat_adhkar")
        val PRAYER = booleanPreferencesKey("cat_prayer")
        val HEREAFTER = booleanPreferencesKey("cat_hereafter")
        val WORK = booleanPreferencesKey("cat_work_rizq")
        val INTENTION = booleanPreferencesKey("cat_intention")
        val COOLDOWN = intPreferencesKey("topic_cooldown_hours")
    }

    /** Most recent first. */
    suspend fun history(): List<DeliveryRecord> = RotationCodec.decodeHistory(store.data.first()[K.HISTORY])

    suspend fun record(record: DeliveryRecord) {
        store.edit { p ->
            val current = RotationCodec.decodeHistory(p[K.HISTORY])
            p[K.HISTORY] = RotationCodec.encodeHistory((listOf(record) + current).take(MAX_HISTORY))
        }
    }

    suspend fun queue(): Map<String, Long> = RotationCodec.decodeQueue(store.data.first()[K.QUEUE])

    suspend fun saveQueue(queue: Map<String, Long>) {
        store.edit { p -> p[K.QUEUE] = RotationCodec.encodeQueue(queue) }
    }

    val prefs: Flow<RotationPrefs> = store.data.map { p ->
        RotationPrefs(
            posts = p[K.POSTS] ?: true,
            adhkar = p[K.ADHKAR] ?: true,
            prayer = p[K.PRAYER] ?: true,
            hereafter = p[K.HEREAFTER] ?: true,
            workRizq = p[K.WORK] ?: true,
            intention = p[K.INTENTION] ?: true,
            topicCooldownHours = p[K.COOLDOWN] ?: 6,
            legacySentences = p[K.LEGACY_SENTENCES] ?: false,
        )
    }

    suspend fun prefsOnce(): RotationPrefs = prefs.first()

    suspend fun setCategory(category: RotationCategory, enabled: Boolean) {
        store.edit { p ->
            when (category) {
                RotationCategory.POST -> p[K.POSTS] = enabled
                RotationCategory.ADHKAR -> p[K.ADHKAR] = enabled
                RotationCategory.PRAYER -> p[K.PRAYER] = enabled
                RotationCategory.HEREAFTER -> p[K.HEREAFTER] = enabled
                RotationCategory.WORK_RIZQ -> p[K.WORK] = enabled
                RotationCategory.INTENTION -> p[K.INTENTION] = enabled
            }
        }
    }

    suspend fun setLegacySentences(enabled: Boolean) {
        store.edit { it[K.LEGACY_SENTENCES] = enabled }
    }

    suspend fun setTopicCooldownHours(hours: Int) {
        store.edit { it[K.COOLDOWN] = hours.coerceIn(0, 72) }
    }

    private companion object {
        const val MAX_HISTORY = 400
    }
}
