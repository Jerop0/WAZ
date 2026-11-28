package com.wadhakkir.feature.purpose.domain

import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.purpose.data.PurposeLevel

/**
 * Pure, Android-free decision logic for MY PURPOSE. This is where the data-integrity
 * rules live so they can be unit-tested on the JVM in CI (the Room persistence layer
 * is a thin executor of these decisions). See docs/DECISIONS.md ADR-006.
 *
 * The bugs this fixes (GitHub issue #1):
 *  - saving a LIFE/primary-DAILY purpose used to INSERT a new row every time;
 *  - the ViewModel built a fresh entity with id=0, duplicating records;
 *  - canonical selection was "most recently updated", which hid duplicates instead
 *    of enforcing one stable canonical record.
 */
object PurposeLogic {

    /** A save that must keep a single canonical row (LIFE, or the primary DAILY). */
    data class CanonicalSavePlan(
        /** Row to persist: update-by-id when id != 0, otherwise insert. */
        val toPersist: PurposeEntity,
        /** Other active rows of the same canonical kind to archive (never delete). */
        val duplicatesToArchive: List<Long>,
        /** True when this plan updates an existing row (preserving id + createdAt). */
        val isUpdate: Boolean,
    )

    /**
     * Deterministic canonical among candidates: oldest [PurposeEntity.createdAtMs],
     * tie-broken by smallest [PurposeEntity.id]. Stable across edits, unlike
     * "most recently updated". Archived rows are ignored by the caller before this.
     */
    fun canonical(candidates: List<PurposeEntity>): PurposeEntity? =
        candidates.minWithOrNull(compareBy({ it.createdAtMs }, { it.id }))

    /**
     * Plan an idempotent save of a single-canonical purpose. If a canonical row
     * already exists, its id, createdAt and parentId are preserved and only the text
     * (and updatedAt / primary flag) change — no new row. Any other active rows of the
     * same kind are returned for archiving so text is preserved, never discarded.
     *
     * @param activeSameKind active (non-archived) rows of the same canonical kind
     *        (all LIFE rows, or all rows with isPrimaryDaily = true).
     */
    fun planCanonicalSave(
        activeSameKind: List<PurposeEntity>,
        level: PurposeLevel,
        text: String,
        nowMs: Long,
        primaryDaily: Boolean,
    ): CanonicalSavePlan {
        val clean = text.trim()
        val existing = canonical(activeSameKind)
        return if (existing != null) {
            val updated = existing.copy(
                level = level,
                text = clean,
                isPrimaryDaily = primaryDaily,
                isArchived = false,
                updatedAtMs = nowMs,
                // id, parentId, createdAtMs, sortOrder preserved.
            )
            CanonicalSavePlan(
                toPersist = updated,
                duplicatesToArchive = activeSameKind.filter { it.id != existing.id }.map { it.id },
                isUpdate = true,
            )
        } else {
            CanonicalSavePlan(
                toPersist = PurposeEntity(
                    level = level,
                    text = clean,
                    isPrimaryDaily = primaryDaily,
                    createdAtMs = nowMs,
                    updatedAtMs = nowMs,
                ),
                duplicatesToArchive = emptyList(),
                isUpdate = false,
            )
        }
    }

    fun isBlank(text: String): Boolean = text.trim().isEmpty()

    /** A valid parent is a STRICTLY higher level (e.g. LIFE may parent LONG_TERM). */
    fun isValidParentLevel(childLevel: PurposeLevel, parentLevel: PurposeLevel): Boolean =
        parentLevel.ordinal < childLevel.ordinal

    /**
     * True if setting [newParentId] as the parent of [nodeId] would create a cycle
     * (i.e. newParentId is [nodeId] itself or one of its descendants). Walks UP from
     * the proposed parent following parentId; a cycle exists if we reach nodeId.
     */
    fun wouldCreateCycle(
        nodeId: Long,
        newParentId: Long?,
        parentOf: Map<Long, Long?>,
    ): Boolean {
        if (newParentId == null) return false
        if (newParentId == nodeId) return true
        var cursor: Long? = newParentId
        val seen = HashSet<Long>()
        while (cursor != null) {
            if (cursor == nodeId) return true
            if (!seen.add(cursor)) return true // pre-existing cycle guard
            cursor = parentOf[cursor]
        }
        return false
    }

    /**
     * The chain from [startId] up to its root (LIFE), inclusive, ordered child→root.
     * Stops on a missing link or a detected loop.
     */
    fun chainToRoot(startId: Long, byId: Map<Long, PurposeEntity>): List<PurposeEntity> {
        val out = ArrayList<PurposeEntity>()
        val seen = HashSet<Long>()
        var cursor: Long? = startId
        while (cursor != null && seen.add(cursor)) {
            val node = byId[cursor] ?: break
            out.add(node)
            cursor = node.parentId
        }
        return out
    }

    /** Assign dense [PurposeEntity.sortOrder] values (0..n-1) to the given order. */
    fun reindex(ordered: List<PurposeEntity>): List<PurposeEntity> =
        ordered.mapIndexed { index, e -> if (e.sortOrder == index) e else e.copy(sortOrder = index) }
}
