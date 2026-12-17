package com.wadhakkir.feature.quran.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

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

    /** Today's row, or an empty day with the user's last own target. Null when there is neither. */
    fun observeToday(todayEpochDay: Long): Flow<DailyQuranEntity?> =
        combine(dao.observe(todayEpochDay), dao.observeLatestBefore(todayEpochDay)) { row, previous ->
            row ?: previous?.let { emptyDay(todayEpochDay, it) }
        }

    private suspend fun getOrCreate(epochDay: Long): DailyQuranEntity =
        dao.get(epochDay) ?: emptyDay(epochDay, dao.latestBefore(epochDay)).also { dao.upsert(it) }

    /** The target is the user's standing choice and carries over; progress starts at zero every day. */
    private fun emptyDay(epochDay: Long, previous: DailyQuranEntity?) = DailyQuranEntity(
        dateEpochDay = epochDay,
        targetPages = previous?.targetPages ?: 0,
        targetAyahs = previous?.targetAyahs ?: 0,
        updatedAtMs = clock(),
    )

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
