package com.wadhakkir.feature.learning.data

import kotlinx.coroutines.flow.Flow

/**
 * Repository for learning resources attached to goals.
 *
 * - A resource belongs to an optional goal/purpose.
 * - Daily target is 5/10/15/30 minutes.
 * - Actual study time is recorded via focus sessions linked to the resource.
 * - External completion cannot be verified, so the UI asks for confirmation.
 */
class LearningResourceRepository(
    private val dao: LearningResourceDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun observeAll(): Flow<List<LearningResourceEntity>> = dao.observeAll()

    fun observeByGoal(goalId: Long): Flow<List<LearningResourceEntity>> = dao.observeByGoal(goalId)

    suspend fun getById(id: Long): LearningResourceEntity? = dao.getById(id)

    suspend fun save(
        id: Long = 0,
        goalId: Long?,
        title: String,
        type: LearningResourceType,
        url: String?,
        filePath: String?,
        targetMinutes: Int,
    ): Long {
        val entity = LearningResourceEntity(
            id = id,
            goalId = goalId,
            title = title.trim(),
            type = type.name,
            url = url?.trim()?.takeIf { it.isNotEmpty() },
            filePath = filePath?.trim()?.takeIf { it.isNotEmpty() },
            targetMinutes = targetMinutes.coerceIn(5, 30),
            createdAtMs = if (id == 0L) clock() else (dao.getById(id)?.createdAtMs ?: clock()),
        )
        return dao.upsert(entity)
    }

    suspend fun delete(id: Long) = dao.delete(id)

    /** Study targets the app supports. */
    val targetOptions: List<Int> = listOf(5, 10, 15, 30)
}
