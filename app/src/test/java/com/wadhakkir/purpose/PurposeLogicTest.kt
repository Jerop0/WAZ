package com.wadhakkir.purpose

import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.domain.PurposeLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for the MY PURPOSE data-integrity logic (GitHub issue #1). These run in
 * CI via testDebugUnitTest. Room round-trip is covered by instrumented tests
 * (device/emulator only) documented in the task.
 */
class PurposeLogicTest {

    private fun life(id: Long, text: String, created: Long) = PurposeEntity(
        id = id, level = PurposeLevel.LIFE, text = text, createdAtMs = created, updatedAtMs = created,
    )

    private fun daily(id: Long, text: String, created: Long) = PurposeEntity(
        id = id, level = PurposeLevel.DAILY, text = text, isPrimaryDaily = true,
        createdAtMs = created, updatedAtMs = created,
    )

    @Test
    fun savingLifeTwice_updatesSameRow_notInsert() {
        val existing = listOf(life(5, "v1", created = 100))
        val plan = PurposeLogic.planCanonicalSave(existing, PurposeLevel.LIFE, "v2", nowMs = 200, primaryDaily = false)
        assertTrue(plan.isUpdate)
        assertEquals(5L, plan.toPersist.id)          // same row id -> UPDATE, not insert
        assertEquals("v2", plan.toPersist.text)
        assertEquals(100L, plan.toPersist.createdAtMs) // creation timestamp preserved
        assertEquals(200L, plan.toPersist.updatedAtMs)
        assertTrue(plan.duplicatesToArchive.isEmpty())
    }

    @Test
    fun savingLife_firstTime_inserts() {
        val plan = PurposeLogic.planCanonicalSave(emptyList(), PurposeLevel.LIFE, "hello", nowMs = 10, primaryDaily = false)
        assertFalse(plan.isUpdate)
        assertEquals(0L, plan.toPersist.id) // id 0 -> Room autogenerates (insert)
        assertEquals("hello", plan.toPersist.text)
    }

    @Test
    fun savingDailyTwice_updatesSameRow_andStaysPrimary() {
        val existing = listOf(daily(9, "ward 1", created = 50))
        val plan = PurposeLogic.planCanonicalSave(existing, PurposeLevel.DAILY, "ward 2", nowMs = 80, primaryDaily = true)
        assertTrue(plan.isUpdate)
        assertEquals(9L, plan.toPersist.id)
        assertTrue(plan.toPersist.isPrimaryDaily)
        assertEquals(50L, plan.toPersist.createdAtMs)
    }

    @Test
    fun legacyDuplicates_areArchivedNotDeleted_canonicalIsOldest() {
        // Three LIFE rows exist (legacy). Canonical = oldest (created=10, id=2).
        val existing = listOf(
            life(2, "oldest", created = 10),
            life(7, "newer", created = 20),
            life(3, "newest", created = 30),
        )
        val plan = PurposeLogic.planCanonicalSave(existing, PurposeLevel.LIFE, "edited", nowMs = 99, primaryDaily = false)
        assertEquals(2L, plan.toPersist.id)                 // oldest kept as canonical
        assertEquals(setOf(7L, 3L), plan.duplicatesToArchive.toSet()) // others archived, not deleted
    }

    @Test
    fun blankText_isRejected() {
        assertTrue(PurposeLogic.isBlank("   "))
        assertFalse(PurposeLogic.isBlank(" x "))
    }

    @Test
    fun canonical_isDeterministic_oldestThenSmallestId() {
        val a = life(5, "a", created = 100)
        val b = life(2, "b", created = 100) // same time, smaller id wins
        val c = life(9, "c", created = 50)  // older wins overall
        assertEquals(c, PurposeLogic.canonical(listOf(a, b, c)))
        assertEquals(b, PurposeLogic.canonical(listOf(a, b)))
        assertNull(PurposeLogic.canonical(emptyList()))
    }

    @Test
    fun parentLevel_validation() {
        assertTrue(PurposeLogic.isValidParentLevel(PurposeLevel.LONG_TERM, PurposeLevel.LIFE))
        assertTrue(PurposeLogic.isValidParentLevel(PurposeLevel.ACTIVITY, PurposeLevel.DAILY))
        assertFalse(PurposeLogic.isValidParentLevel(PurposeLevel.LIFE, PurposeLevel.DAILY)) // parent lower level
        assertFalse(PurposeLogic.isValidParentLevel(PurposeLevel.DAILY, PurposeLevel.DAILY)) // same level
    }

    @Test
    fun cycleDetection() {
        // 1 <- 2 <- 3  (parentOf[child] = parent)
        val parentOf = mapOf(1L to null, 2L to 1L, 3L to 2L)
        assertTrue(PurposeLogic.wouldCreateCycle(nodeId = 1, newParentId = 3, parentOf)) // 1 under its descendant 3
        assertTrue(PurposeLogic.wouldCreateCycle(nodeId = 2, newParentId = 2, parentOf)) // self-parent
        assertFalse(PurposeLogic.wouldCreateCycle(nodeId = 3, newParentId = 1, parentOf)) // fine
        assertFalse(PurposeLogic.wouldCreateCycle(nodeId = 3, newParentId = null, parentOf))
    }

    @Test
    fun chainToRoot_ordersChildToRoot() {
        val byId = mapOf(
            1L to life(1, "life", 1),
            2L to PurposeEntity(2, PurposeLevel.ANNUAL, "annual", parentId = 1L, createdAtMs = 2, updatedAtMs = 2),
            3L to PurposeEntity(3, PurposeLevel.DAILY, "daily", parentId = 2L, createdAtMs = 3, updatedAtMs = 3),
        )
        val chain = PurposeLogic.chainToRoot(3, byId).map { it.id }
        assertEquals(listOf(3L, 2L, 1L), chain)
    }

    @Test
    fun chainToRoot_stopsOnLoop() {
        val byId = mapOf(
            1L to PurposeEntity(1, PurposeLevel.DAILY, "a", parentId = 2L, createdAtMs = 1, updatedAtMs = 1),
            2L to PurposeEntity(2, PurposeLevel.DAILY, "b", parentId = 1L, createdAtMs = 2, updatedAtMs = 2),
        )
        // Must terminate, not infinite loop.
        val chain = PurposeLogic.chainToRoot(1, byId)
        assertEquals(2, chain.size)
    }

    @Test
    fun reindex_assignsDenseSortOrder() {
        val items = listOf(
            life(1, "a", 1).copy(sortOrder = 5),
            life(2, "b", 2).copy(sortOrder = 9),
        )
        val out = PurposeLogic.reindex(items)
        assertEquals(0, out[0].sortOrder)
        assertEquals(1, out[1].sortOrder)
    }
}
