package com.wadhakkir.feature.purpose.data

import com.wadhakkir.feature.purpose.domain.PurposeLogic
import com.wadhakkir.feature.purpose.domain.PurposeTemplate
import com.wadhakkir.feature.purpose.domain.PurposeTree
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What the goal editor submits. [id] = 0 means "create". */
data class GoalInput(
    val id: Long = 0,
    val level: PurposeLevel,
    val text: String,
    val parentId: Long? = null,
    val priority: GoalPriority = GoalPriority.NORMAL,
    val targetDateMs: Long? = null,
)

/**
 * Single entry point for MY PURPOSE data. ViewModels depend on this, not on DAOs.
 *
 * Guarantees: saves are idempotent (update-by-id, never blind insert); one canonical
 * LIFE purpose and one primary daily goal; parent/child links are level-checked and
 * cycle-free; nothing is hard-deleted — goals are archived and can be restored; every
 * multi-row change runs in a Room transaction.
 */
class PurposeRepository(
    private val dao: PurposeDao,
    private val reflectionDao: ReflectionDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    class BlankTextException : IllegalArgumentException("Purpose text must not be blank")
    class InvalidHierarchyException(message: String) : IllegalArgumentException(message)
    class NotFoundException : IllegalStateException("Goal not found")

    // --- Observation ---
    fun observeAll(): Flow<List<PurposeEntity>> = dao.observeAllActive()
    fun observeArchived(): Flow<List<PurposeEntity>> = dao.observeArchived()
    fun observeById(id: Long): Flow<PurposeEntity?> = dao.observeById(id)
    fun observeLifePurpose(): Flow<PurposeEntity?> = dao.observeLifePurpose()
    fun observePrimaryDaily(): Flow<PurposeEntity?> = dao.observePrimaryDaily()
    fun observeByLevel(level: PurposeLevel): Flow<List<PurposeEntity>> = dao.observeByLevel(level)

    /** The user's guided answers, keyed by [ReflectionQuestion.key]. Local only. */
    fun observeReflections(): Flow<Map<String, String>> =
        reflectionDao.observeAll().map { list -> list.associate { it.questionKey to it.answer } }

    suspend fun getById(id: Long): PurposeEntity? = dao.getById(id)
    suspend fun getAllActive(): List<PurposeEntity> = dao.getAllActive()

    // --- Canonical saves (single LIFE, single primary DAILY) ---

    /** Create or UPDATE the single canonical LIFE purpose. Returns its id. */
    suspend fun saveLifePurpose(text: String): Long {
        if (PurposeLogic.isBlank(text)) throw BlankTextException()
        val now = clock()
        val plan = PurposeLogic.planCanonicalSave(
            activeSameKind = dao.getActiveByLevel(PurposeLevel.LIFE),
            level = PurposeLevel.LIFE, text = text, nowMs = now, primaryDaily = false,
        )
        return dao.saveCanonical(plan.toPersist, plan.duplicatesToArchive, clearOtherPrimaryDaily = false, now = now)
    }

    /** Create or UPDATE the single primary DAILY goal, atomically. Returns its id. */
    suspend fun saveDailyPurpose(text: String): Long {
        if (PurposeLogic.isBlank(text)) throw BlankTextException()
        val now = clock()
        val plan = PurposeLogic.planCanonicalSave(
            activeSameKind = dao.getActivePrimaryDaily(),
            level = PurposeLevel.DAILY, text = text, nowMs = now, primaryDaily = true,
        )
        return dao.saveCanonical(plan.toPersist, plan.duplicatesToArchive, clearOtherPrimaryDaily = true, now = now)
    }

    /** Make an existing DAILY goal today's main goal (the previous one stays, unflagged). */
    suspend fun setPrimaryDaily(id: Long) {
        val goal = dao.getById(id) ?: throw NotFoundException()
        if (goal.level != PurposeLevel.DAILY || goal.isArchived) {
            throw InvalidHierarchyException("only an active daily goal can be today's main goal")
        }
        val now = clock()
        dao.saveCanonical(goal.copy(isPrimaryDaily = true, updatedAtMs = now), emptyList(), clearOtherPrimaryDaily = true, now = now)
    }

    // --- Editor upsert ---

    /**
     * Create (id = 0) or update a goal from the editor. Updates preserve id, createdAt,
     * completion state and flags. Validates blank text, parent level, level changes
     * against children, and cycles. LIFE routes to the canonical life purpose.
     */
    suspend fun saveGoal(input: GoalInput): Long {
        if (PurposeLogic.isBlank(input.text)) throw BlankTextException()
        if (input.level == PurposeLevel.LIFE) return saveLifePurpose(input.text)
        val existing = if (input.id != 0L) dao.getById(input.id) ?: throw NotFoundException() else null
        if (existing?.level == PurposeLevel.LIFE) return saveLifePurpose(input.text)

        val active = dao.getAllActive()
        // Keeping an unchanged link is always allowed, even if that parent was archived
        // (the goal then shows at top level until the parent is restored).
        val parentUnchanged = existing != null && input.parentId == existing.parentId
        val parent = input.parentId?.let { pid -> active.firstOrNull { it.id == pid } }
        if (input.parentId != null && parent == null && !parentUnchanged) {
            throw InvalidHierarchyException("parent not found")
        }
        if (parent != null && !PurposeLogic.isValidParentLevel(input.level, parent.level)) {
            throw InvalidHierarchyException("${parent.level} cannot be parent of ${input.level}")
        }
        val now = clock()

        if (existing == null) {
            val siblings = active.count { it.parentId == input.parentId }
            return dao.insert(
                PurposeEntity(
                    level = input.level, text = input.text.trim(), parentId = input.parentId,
                    sortOrder = siblings, priority = input.priority, targetDateMs = input.targetDateMs,
                    createdAtMs = now, updatedAtMs = now,
                ),
            )
        }

        val childLevels = active.filter { it.parentId == existing.id }.map { it.level }
        if (input.level != existing.level &&
            !PurposeTree.canChangeLevel(input.level, parent?.level, childLevels)
        ) {
            throw InvalidHierarchyException("level change conflicts with parent or sub-goals")
        }
        val parentChanged = !parentUnchanged
        if (parentChanged) {
            val parentOf = active.associate { it.id to it.parentId }
            if (PurposeLogic.wouldCreateCycle(existing.id, input.parentId, parentOf)) {
                throw InvalidHierarchyException("move would create a cycle")
            }
        }
        dao.update(
            existing.copy(
                level = input.level,
                text = input.text.trim(),
                parentId = input.parentId,
                priority = input.priority,
                targetDateMs = input.targetDateMs,
                sortOrder = if (parentChanged) active.count { it.parentId == input.parentId } else existing.sortOrder,
                isPrimaryDaily = existing.isPrimaryDaily && input.level == PurposeLevel.DAILY,
                updatedAtMs = now,
            ),
        )
        return existing.id
    }

    /**
     * Add the life-areas template as LONG_TERM targets under the (existing) life purpose.
     * Skips any area whose exact text is already present, so it is safe to run twice.
     */
    suspend fun applyLifeTemplate(areas: List<String> = PurposeTemplate.lifeAreas): Int {
        val active = dao.getAllActive()
        val lifeId = active.filter { it.level == PurposeLevel.LIFE }.minWithOrNull(compareBy({ it.createdAtMs }, { it.id }))?.id
        val existing = active.filter { it.level == PurposeLevel.LONG_TERM }.map { it.text.trim() }.toSet()
        var added = 0
        areas.map { it.trim() }.filter { it.isNotEmpty() && it !in existing }.forEach { area ->
            add(PurposeLevel.LONG_TERM, area, lifeId); added++
        }
        return added
    }

    /** Convenience used by quick-add flows. */
    suspend fun add(level: PurposeLevel, text: String, parentId: Long? = null): Long =
        saveGoal(GoalInput(level = level, text = text, parentId = parentId))

    /** Edit text only — preserves everything else. */
    suspend fun edit(id: Long, newText: String) {
        if (PurposeLogic.isBlank(newText)) throw BlankTextException()
        val current = dao.getById(id) ?: throw NotFoundException()
        if (current.level == PurposeLevel.LIFE) { saveLifePurpose(newText); return }
        dao.update(current.copy(text = newText.trim(), updatedAtMs = clock()))
    }

    /** Move [id] under [newParentId] (null = top level), rejecting level violations and cycles. */
    suspend fun reparent(id: Long, newParentId: Long?) {
        val node = dao.getById(id) ?: throw NotFoundException()
        saveGoal(
            GoalInput(
                id = node.id, level = node.level, text = node.text, parentId = newParentId,
                priority = node.priority, targetDateMs = node.targetDateMs,
            ),
        )
    }

    // --- Status ---

    suspend fun setCompleted(id: Long, done: Boolean) {
        val now = clock()
        dao.setCompleted(id, done, if (done) now else null, now)
    }

    suspend fun setPriority(id: Long, priority: GoalPriority) {
        val g = dao.getById(id) ?: throw NotFoundException()
        dao.update(g.copy(priority = priority, updatedAtMs = clock()))
    }

    suspend fun setTargetDate(id: Long, targetDateMs: Long?) {
        val g = dao.getById(id) ?: throw NotFoundException()
        dao.update(g.copy(targetDateMs = targetDateMs, updatedAtMs = clock()))
    }

    // --- Archive / restore (never hard delete) ---

    /** Archive one goal; its sub-goals move up to its parent (nothing is lost). */
    suspend fun archiveKeepChildren(id: Long) {
        val goal = dao.getById(id) ?: throw NotFoundException()
        val childIds = dao.getAllActive().filter { it.parentId == id }.map { it.id }
        dao.archiveAndReparentChildren(id, childIds, goal.parentId, clock())
    }

    /** Archive a goal together with its whole branch. Every item can be restored. */
    suspend fun archiveWithBranch(id: Long) {
        val active = dao.getAllActive()
        dao.archiveAll(setOf(id) + PurposeTree.descendantIds(id, active), clock())
    }

    /** Back-compat for callers that pass an explicit new parent for the children. */
    suspend fun archive(id: Long, reparentChildrenTo: Long? = null) {
        val childIds = dao.getAllActive().filter { it.parentId == id }.map { it.id }
        dao.archiveAndReparentChildren(id, childIds, reparentChildrenTo, clock())
    }

    /** Restore an archived goal. A second LIFE purpose is refused (one canonical life purpose). */
    suspend fun restore(id: Long) {
        val goal = dao.getById(id) ?: throw NotFoundException()
        if (goal.level == PurposeLevel.LIFE && dao.getActiveByLevel(PurposeLevel.LIFE).isNotEmpty()) {
            throw InvalidHierarchyException("an active life purpose already exists")
        }
        dao.unarchive(id, clock())
    }

    // --- Ordering ---

    /** Move a goal up (-1) or down (+1) among its siblings, persisting a dense order. */
    suspend fun moveAmongSiblings(id: Long, delta: Int) {
        val active = dao.getAllActive()
        val goal = active.firstOrNull { it.id == id } ?: throw NotFoundException()
        val siblings = active.filter { it.parentId == goal.parentId }
            .sortedWith(PurposeTree.siblingOrder).map { it.id }
        val reordered = PurposeTree.moveAmongSiblings(siblings, id, delta)
        if (reordered != siblings) dao.applySiblingOrder(reordered, clock())
    }

    /** Persist an explicit sibling ordering. */
    suspend fun reorder(orderedIds: List<Long>) = dao.applySiblingOrder(orderedIds, clock())

    /** The purpose chain from a node up to its root (child → root). */
    suspend fun chainToRoot(startId: Long): List<PurposeEntity> {
        val byId = dao.getAllActive().associateBy { it.id }
        return PurposeLogic.chainToRoot(startId, byId)
    }

    // --- Reflections ---

    /** Save the guided answers atomically; a blank answer clears only that answer. */
    suspend fun saveReflections(answers: Map<String, String>) = reflectionDao.saveAnswers(answers, clock())
}
