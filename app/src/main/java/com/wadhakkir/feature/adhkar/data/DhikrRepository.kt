package com.wadhakkir.feature.adhkar.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Repository for My Wird adhkar counters.
 *
 * - Active adhkar are observed in order.
 * - Counters reset automatically when [lastResetEpochDay] is older than today.
 * - Progress is persisted after every increment.
 */
class DhikrRepository(
    private val dao: DhikrDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /** Active adhkar with counters reset to today if needed. */
    fun observeActive(todayEpochDay: Long): Flow<List<DhikrEntity>> =
        dao.observeActive().map { list -> list.map { ensureReset(it, todayEpochDay) } }

    suspend fun getAll(): List<DhikrEntity> = dao.getAll().map { ensureReset(it, todayEpochDay()) }

    suspend fun getById(id: Long): DhikrEntity? = dao.getById(id)?.let { ensureReset(it, todayEpochDay()) }

    /**
     * Idempotently ensure every name in [names] exists in the dhikr table. Existing entries
     * (matched by trimmed name, case-sensitive) are left untouched — no duplicate rows, no
     * progress reset. Used by Dhikr Tap to seed the initial supported adhkar on first entry.
     */
    suspend fun ensureSeeds(names: List<String>, target: Int = 100) {
        val existing = dao.getAll().map { it.name.trim() }.toHashSet()
        names.map { it.trim() }.filter { it.isNotEmpty() && it !in existing }.forEach {
            add(name = it, target = target, period = DhikrPeriod.ANY)
        }
    }

    /** Add one dhikr with default quota. */
    suspend fun add(name: String, target: Int = 100, period: DhikrPeriod = DhikrPeriod.ANY) {
        val all = dao.getAll()
        dao.upsert(
            DhikrEntity(
                name = name.trim(),
                target = target.coerceAtLeast(1),
                period = period.name,
                orderIndex = all.size,
                lastResetEpochDay = todayEpochDay(),
                updatedAtMs = clock(),
            ),
        )
    }

    suspend fun update(entity: DhikrEntity) {
        dao.upsert(entity.copy(updatedAtMs = clock()))
    }

    suspend fun delete(id: Long) = dao.delete(id)

    /** Increment a dhikr by [delta], resetting first if the day changed. */
    suspend fun increment(id: Long, delta: Int = 1, todayEpochDay: Long = todayEpochDay()) {
        val current = dao.getById(id) ?: return
        val reset = ensureReset(current, todayEpochDay)
        dao.upsert(reset.copy(progress = (reset.progress + delta).coerceAtLeast(0), updatedAtMs = clock()))
    }

    /** Reset one dhikr's counter for today. */
    suspend fun reset(id: Long, todayEpochDay: Long = todayEpochDay()) {
        val current = dao.getById(id) ?: return
        dao.upsert(current.copy(progress = 0, lastResetEpochDay = todayEpochDay, updatedAtMs = clock()))
    }

    /** Reset all active adhkar counters for today. */
    suspend fun resetAll(todayEpochDay: Long = todayEpochDay()) {
        dao.getAll().filter { it.active }.forEach {
            dao.upsert(it.copy(progress = 0, lastResetEpochDay = todayEpochDay, updatedAtMs = clock()))
        }
    }

    /** Reorder adhkar by replacing the whole ordered list. */
    suspend fun reorder(ordered: List<DhikrEntity>) {
        ordered.mapIndexed { index, d -> d.copy(orderIndex = index, updatedAtMs = clock()) }
            .forEach { dao.upsert(it) }
    }

    private fun ensureReset(entity: DhikrEntity, todayEpochDay: Long): DhikrEntity {
        return if (entity.lastResetEpochDay < todayEpochDay) {
            entity.copy(progress = 0, lastResetEpochDay = todayEpochDay)
        } else {
            entity
        }
    }

    private fun todayEpochDay(): Long {
        val now = clock()
        return java.time.Instant.ofEpochMilli(now)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
            .toEpochDay()
    }
}
