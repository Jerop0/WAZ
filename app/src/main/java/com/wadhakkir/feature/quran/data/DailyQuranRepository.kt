package com.wadhakkir.feature.quran.data

import kotlinx.coroutines.flow.Flow

/**
 * Repository for daily Quran reading progress.
 *
 * - One row per local calendar day.
 * - Additive progress: pages and ayahs accumulate.
 * - A single daily review flag (not duplicated requirements).
 */
class DailyQuranRepository(
    private val dao: DailyQuranDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun observeToday(todayEpochDay: Long): Flow<DailyQuranEntity?> = dao.observe(todayEpochDay)

    private suspend fun getOrCreate(epochDay: Long): DailyQuranEntity {
        return dao.get(epochDay) ?: DailyQuranEntity(
            dateEpochDay = epochDay,
            updatedAtMs = clock(),
        ).also { dao.upsert(it) }
    }

    suspend fun addPages(epochDay: Long, pages: Int) {
        val current = getOrCreate(epochDay)
        dao.upsert(current.copy(pagesRead = (current.pagesRead + pages).coerceAtLeast(0), updatedAtMs = clock()))
    }

    suspend fun addAyahs(epochDay: Long, ayahs: Int) {
        val current = getOrCreate(epochDay)
        dao.upsert(current.copy(ayahsRead = (current.ayahsRead + ayahs).coerceAtLeast(0), updatedAtMs = clock()))
    }

    suspend fun setReviewDone(epochDay: Long, done: Boolean) {
        val current = getOrCreate(epochDay)
        dao.upsert(current.copy(reviewDone = done, updatedAtMs = clock()))
    }

    suspend fun setTargets(epochDay: Long, pages: Int, ayahs: Int) {
        val current = getOrCreate(epochDay)
        dao.upsert(
            current.copy(
                targetPages = pages.coerceAtLeast(0),
                targetAyahs = ayahs.coerceAtLeast(0),
                updatedAtMs = clock(),
            ),
        )
    }

    suspend fun setProgress(epochDay: Long, pages: Int, ayahs: Int, reviewDone: Boolean) {
        val current = getOrCreate(epochDay)
        dao.upsert(
            current.copy(
                pagesRead = pages.coerceAtLeast(0),
                ayahsRead = ayahs.coerceAtLeast(0),
                reviewDone = reviewDone,
                updatedAtMs = clock(),
            ),
        )
    }
}
