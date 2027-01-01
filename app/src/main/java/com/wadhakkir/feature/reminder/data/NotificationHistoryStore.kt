package com.wadhakkir.feature.reminder.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.core.data.prefs.startAgain
import com.wadhakkir.feature.reminder.domain.DeliveryRecord
import com.wadhakkir.feature.reminder.domain.RotationCategory
import com.wadhakkir.feature.reminder.domain.RotationCodec
import com.wadhakkir.feature.reminder.domain.RotationConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.notificationRotationStore: DataStore<Preferences> by preferencesDataStore(name = "notification_rotation", corruptionHandler = startAgain("notification_rotation"))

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
     * Saved choice for the legacy 100-sentence catalog. PRESERVED for a future release but IGNORED in
     * this one: the general stream is posts only, whatever value an older version stored here.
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

    /**
     * Configuration of the general stream in this release: published posts are the ONLY source, so
     * the stream is 100% posts (no 60/40 category split). Posts still rotate by topic (cooldown and
     * "different topic than last") and never repeat inside the recycle cooldown.
     */
    fun toPostsOnlyConfig(): RotationConfig = RotationConfig(
        weights = mapOf(RotationCategory.POST to 100),
        enabled = if (posts) setOf(RotationCategory.POST) else emptySet(),
        topicCooldownMs = topicCooldownHours.coerceIn(0, 72) * RotationConfig.HOUR_MS,
    )
}

/**
 * Local-only delivery history and deferred queue. It records WHAT was delivered and WHEN so the
 * rotation can avoid repeats; it is never uploaded and survives restarts and reboots.
 *
 * History lives in Room (`notification_delivery`, kept for [RETENTION_MS]); the deferred queue and the
 * category switches stay in DataStore. The old DataStore history (capped at 400 entries, i.e. under
 * seven hours at a one-minute cadence) is copied into Room once and left in place.
 */
class NotificationHistoryStore(context: Context, private val dao: DeliveryHistoryDao) {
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
        val HISTORY_MIGRATED = booleanPreferencesKey("history_in_room")
        /** Deliveries before this instant may be missing (old 400-entry cap, or retention pruning). */
        val INCOMPLETE_BEFORE = longPreferencesKey("history_incomplete_before")
        /** Start of the current post cycle (every post once per cycle); 0 = all history counts. */
        val CYCLE_START = longPreferencesKey("post_cycle_start")
    }

    private val migration = Mutex()

    private suspend fun ensureMigrated() {
        if (store.data.first()[K.HISTORY_MIGRATED] == true) return
        migration.withLock {
            val p = store.data.first()
            if (p[K.HISTORY_MIGRATED] == true) return
            val legacy = RotationCodec.decodeHistory(p[K.HISTORY])
            if (legacy.isNotEmpty() && dao.count() == 0) dao.insertAll(legacy.map { DeliveryHistoryEntity.of(it) })
            store.edit { e ->
                e[K.HISTORY_MIGRATED] = true
                // The old store kept only the last 400: anything before its oldest entry may be lost.
                if (legacy.size >= LEGACY_CAP) e[K.INCOMPLETE_BEFORE] = legacy.minOf { it.deliveredAtMs }
            }
        }
    }

    /**
     * What the rotation needs, most recent first: the latest delivery of every key (repeat checks over
     * the full retention), plus every delivery inside the longest topic cooldown and the share window.
     */
    suspend fun history(nowMs: Long = System.currentTimeMillis()): List<DeliveryRecord> {
        ensureMigrated()
        val rows = (dao.latestPerKey() + dao.since(nowMs - MAX_TOPIC_COOLDOWN_MS) + dao.latest(RECENT_WINDOW))
            .distinctBy { it.id }
            .sortedByDescending { it.deliveredAtMs }
        return rows.mapNotNull { it.toRecord() }
    }

    /** Every recorded delivery of one post (all its repost keys), most recent first. */
    suspend fun historyOf(postId: String): List<DeliveryRecord> {
        ensureMigrated()
        return dao.forPost(postId).mapNotNull { it.toRecord() }
    }

    suspend fun cycleStartMs(): Long = store.data.first()[K.CYCLE_START] ?: 0L
    suspend fun setCycleStartMs(ms: Long) { store.edit { it[K.CYCLE_START] = ms } }

    /** Start of the complete history, or null when nothing was ever dropped. */
    suspend fun incompleteBeforeMs(): Long? {
        ensureMigrated()
        return store.data.first()[K.INCOMPLETE_BEFORE]
    }

    suspend fun record(record: DeliveryRecord) {
        ensureMigrated()
        dao.insert(DeliveryHistoryEntity.of(record))
        val cutoff = record.deliveredAtMs - RETENTION_MS
        if (dao.deleteBefore(cutoff) > 0) {
            store.edit { e -> e[K.INCOMPLETE_BEFORE] = maxOf(e[K.INCOMPLETE_BEFORE] ?: 0L, cutoff) }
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

    companion object {
        /** Cap of the retired DataStore history. */
        const val LEGACY_CAP = 400
        /** Room history is kept this long (far beyond the 14-day recycle cooldown). */
        const val RETENTION_MS = 365L * RotationConfig.DAY_MS
        private const val MAX_TOPIC_COOLDOWN_MS = 72L * RotationConfig.HOUR_MS
        private const val RECENT_WINDOW = 200
    }
}
