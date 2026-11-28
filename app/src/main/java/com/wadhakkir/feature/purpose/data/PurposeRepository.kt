package com.wadhakkir.feature.purpose.data

import kotlinx.coroutines.flow.Flow

/**
 * Single entry point for MY PURPOSE data. ViewModels depend on this, not on the DAO.
 */
class PurposeRepository(private val dao: PurposeDao) {

    fun observeAll(): Flow<List<PurposeEntity>> = dao.observeAll()
    fun observeLifePurpose(): Flow<PurposeEntity?> = dao.observeLifePurpose()
    fun observePrimaryDaily(): Flow<PurposeEntity?> = dao.observePrimaryDaily()
    fun observeByLevel(level: PurposeLevel): Flow<List<PurposeEntity>> = dao.observeByLevel(level)

    suspend fun add(level: PurposeLevel, text: String, parentId: Long? = null): Long {
        val now = System.currentTimeMillis()
        return dao.insert(
            PurposeEntity(
                level = level,
                text = text.trim(),
                parentId = parentId,
                createdAtMs = now,
                updatedAtMs = now,
            ),
        )
    }

    suspend fun edit(entity: PurposeEntity, newText: String) {
        dao.update(entity.copy(text = newText.trim(), updatedAtMs = System.currentTimeMillis()))
    }

    suspend fun delete(entity: PurposeEntity) = dao.delete(entity)

    /** Set [entity] as the one daily purpose shown on Today, clearing any previous. */
    suspend fun setPrimaryDaily(entity: PurposeEntity) {
        val now = System.currentTimeMillis()
        val id = dao.insert(entity.copy(isPrimaryDaily = true, updatedAtMs = now))
        dao.clearPrimaryDailyExcept(if (entity.id != 0L) entity.id else id)
    }
}
