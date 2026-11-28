package com.wadhakkir.feature.purpose.data

import com.wadhakkir.feature.purpose.domain.PurposeLogic
import kotlinx.coroutines.flow.Flow

/**
 * Single entry point for MY PURPOSE data. ViewModels depend on this, not on the DAO.
 * All saves are idempotent (update-by-id, never blind insert) and single-canonical
 * invariants (one LIFE, one primary DAILY) are enforced in a Room transaction.
 */
class PurposeRepository(private val dao: PurposeDao) {

    // --- Observation (deterministic ordering; active rows only) ---
    fun observeAll(): Flow<List<PurposeEntity>> = dao.observeAllActive()
    fun observeLifePurpose(): Flow<PurposeEntity?> = dao.observeLifePurpose()
    fun observePrimaryDaily(): Flow<PurposeEntity?> = dao.observePrimaryDaily()
    fun observeByLevel(level: PurposeLevel): Flow<List<PurposeEntity>> = dao.observeByLevel(level)

    suspend fun getById(id: Long): PurposeEntity? = dao.getById(id)
    suspend fun getAllActive(): List<PurposeEntity> = dao.getAllActive()

    class BlankTextException : IllegalArgumentException("Purpose text must not be blank")
    class InvalidHierarchyException(message: String) : IllegalArgumentException(message)

    // --- Idempotent canonical saves (fix for issue #1) ---

    /** Create or UPDATE the single canonical LIFE purpose. Returns its id. */
    suspend fun saveLifePurpose(text: String): Long {
        if (PurposeLogic.isBlank(text)) throw BlankTextException()
        val now = System.currentTimeMillis()
        val plan = PurposeLogic.planCanonicalSave(
            activeSameKind = dao.getActiveByLevel(PurposeLevel.LIFE),
            level = PurposeLevel.LIFE,
            text = text,
            nowMs = now,
            primaryDaily = false,
        )
        return dao.saveCanonical(plan.toPersist, plan.duplicatesToArchive, clearOtherPrimaryDaily = false, now = now)
    }

    /** Create or UPDATE the single primary DAILY purpose, atomically. Returns its id. */
    suspend fun saveDailyPurpose(text: String): Long {
        if (PurposeLogic.isBlank(text)) throw BlankTextException()
        val now = System.currentTimeMillis()
        val plan = PurposeLogic.planCanonicalSave(
            activeSameKind = dao.getActivePrimaryDaily(),
            level = PurposeLevel.DAILY,
            text = text,
            nowMs = now,
            primaryDaily = true,
        )
        return dao.saveCanonical(plan.toPersist, plan.duplicatesToArchive, clearOtherPrimaryDaily = true, now = now)
    }

    // --- Hierarchy CRUD (issue #2) ---

    /** Add a new purpose at [level], optionally under [parentId] (level-validated). */
    suspend fun add(level: PurposeLevel, text: String, parentId: Long? = null): Long {
        if (PurposeLogic.isBlank(text)) throw BlankTextException()
        if (parentId != null) {
            val parent = dao.getById(parentId) ?: throw InvalidHierarchyException("parent $parentId not found")
            if (!PurposeLogic.isValidParentLevel(level, parent.level)) {
                throw InvalidHierarchyException("${parent.level} cannot be parent of $level")
            }
        }
        val now = System.currentTimeMillis()
        val siblingCount = dao.getAllActive().count { it.parentId == parentId && it.level == level }
        return dao.insert(
            PurposeEntity(
                level = level, text = text.trim(), parentId = parentId,
                sortOrder = siblingCount, createdAtMs = now, updatedAtMs = now,
            ),
        )
    }

    /** Edit text only — preserves id, createdAt, parent, level, flags. */
    suspend fun edit(id: Long, newText: String) {
        if (PurposeLogic.isBlank(newText)) throw BlankTextException()
        val current = dao.getById(id) ?: return
        dao.update(current.copy(text = newText.trim(), updatedAtMs = System.currentTimeMillis()))
    }

    /** Move [id] under [newParentId], rejecting level violations and cycles. */
    suspend fun reparent(id: Long, newParentId: Long?) {
        val node = dao.getById(id) ?: return
        if (newParentId != null) {
            val parent = dao.getById(newParentId) ?: throw InvalidHierarchyException("parent not found")
            if (!PurposeLogic.isValidParentLevel(node.level, parent.level)) {
                throw InvalidHierarchyException("${parent.level} cannot be parent of ${node.level}")
            }
        }
        val parentOf = dao.getAllActive().associate { it.id to it.parentId }
        if (PurposeLogic.wouldCreateCycle(id, newParentId, parentOf)) {
            throw InvalidHierarchyException("move would create a cycle")
        }
        dao.setParent(id, newParentId, System.currentTimeMillis())
    }

    /**
     * Archive (soft-delete) a purpose. Its text is preserved. Children are NOT
     * silently removed: caller chooses [reparentChildrenTo] (move them up) first.
     */
    suspend fun archive(id: Long, reparentChildrenTo: Long? = null) {
        val now = System.currentTimeMillis()
        val children = dao.getAllActive().filter { it.parentId == id }
        children.forEach { dao.setParent(it.id, reparentChildrenTo, now) }
        dao.archive(id, now)
    }

    /** Persist a new sibling ordering (dense sortOrder) for the given ids in order. */
    suspend fun reorder(orderedIds: List<Long>) {
        val now = System.currentTimeMillis()
        orderedIds.forEachIndexed { index, id -> dao.setSortOrder(id, index, now) }
    }

    /** The purpose chain from a node up to its root (child → root). */
    suspend fun chainToRoot(startId: Long): List<PurposeEntity> {
        val byId = dao.getAllActive().associateBy { it.id }
        return PurposeLogic.chainToRoot(startId, byId)
    }
}
