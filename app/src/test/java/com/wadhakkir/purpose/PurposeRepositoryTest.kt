package com.wadhakkir.purpose

import com.wadhakkir.feature.purpose.data.GoalInput
import com.wadhakkir.feature.purpose.data.GoalPriority
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.data.PurposeRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * Repository-level integrity tests over an in-memory DAO that mirrors the SQL. Generic
 * sample text only. (True SQLite + migration checks need an emulator — see the task.)
 */
class PurposeRepositoryTest {

    private lateinit var dao: FakePurposeDao
    private lateinit var refl: FakeReflectionDao
    private lateinit var repo: PurposeRepository
    private var now = 1_000L

    @Before
    fun setUp() {
        dao = FakePurposeDao()
        refl = FakeReflectionDao()
        repo = PurposeRepository(dao, refl, clock = { now++ })
    }

    private inline fun <reified T : Throwable> assertThrows(block: () -> Unit) {
        try { block(); fail("expected ${T::class.simpleName}") } catch (e: Throwable) {
            if (e !is T) throw e
        }
    }

    @Test
    fun lifePurpose_savedTwice_isOneRow_sameId_createdAtKept() = runTest {
        val id1 = repo.saveLifePurpose("first")
        val created = dao.getById(id1)!!.createdAtMs
        val id2 = repo.saveLifePurpose("edited")
        assertEquals(id1, id2)
        assertEquals(1, dao.rows.value.size)
        assertEquals("edited", dao.getById(id1)!!.text)
        assertEquals(created, dao.getById(id1)!!.createdAtMs)
    }

    @Test
    fun editorSave_createThenEdit_neverDuplicates_andPreservesIdentity() = runTest {
        val id = repo.saveGoal(GoalInput(level = PurposeLevel.LONG_TERM, text = "learn"))
        val created = dao.getById(id)!!.createdAtMs
        repeat(3) { repo.saveGoal(GoalInput(id = id, level = PurposeLevel.LONG_TERM, text = "learn deeply", priority = GoalPriority.HIGH)) }
        assertEquals(1, dao.rows.value.size)
        val g = dao.getById(id)!!
        assertEquals("learn deeply", g.text)
        assertEquals(GoalPriority.HIGH, g.priority)
        assertEquals(created, g.createdAtMs)
    }

    @Test
    fun blankText_isRejected_andWritesNothing() = runTest {
        assertThrows<PurposeRepository.BlankTextException> { repo.saveGoal(GoalInput(level = PurposeLevel.WEEKLY, text = "  ")) }
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun childMustBeLowerLevelThanParent() = runTest {
        val weekly = repo.saveGoal(GoalInput(level = PurposeLevel.WEEKLY, text = "w"))
        assertThrows<PurposeRepository.InvalidHierarchyException> {
            repo.saveGoal(GoalInput(level = PurposeLevel.ANNUAL, text = "a", parentId = weekly))
        }
        val daily = repo.saveGoal(GoalInput(level = PurposeLevel.DAILY, text = "d", parentId = weekly))
        assertEquals(weekly, dao.getById(daily)!!.parentId)
    }

    @Test
    fun reparent_rejectsCycles() = runTest {
        val a = repo.saveGoal(GoalInput(level = PurposeLevel.LONG_TERM, text = "a"))
        val b = repo.saveGoal(GoalInput(level = PurposeLevel.ANNUAL, text = "b", parentId = a))
        // a under its own descendant b is both a level violation and a cycle -> refused
        assertThrows<PurposeRepository.InvalidHierarchyException> { repo.reparent(a, b) }
        assertNull(dao.getById(a)!!.parentId)
    }

    @Test
    fun levelChange_conflictingWithChildren_isRefused() = runTest {
        val m = repo.saveGoal(GoalInput(level = PurposeLevel.MONTHLY, text = "m"))
        repo.saveGoal(GoalInput(level = PurposeLevel.WEEKLY, text = "w", parentId = m))
        assertThrows<PurposeRepository.InvalidHierarchyException> {
            repo.saveGoal(GoalInput(id = m, level = PurposeLevel.DAILY, text = "m")) // below its weekly child
        }
        assertEquals(PurposeLevel.MONTHLY, dao.getById(m)!!.level)
    }

    @Test
    fun archiveKeepChildren_movesChildrenUp_nothingLost() = runTest {
        val top = repo.saveGoal(GoalInput(level = PurposeLevel.LONG_TERM, text = "top"))
        val mid = repo.saveGoal(GoalInput(level = PurposeLevel.ANNUAL, text = "mid", parentId = top))
        val leaf = repo.saveGoal(GoalInput(level = PurposeLevel.MONTHLY, text = "leaf", parentId = mid))
        repo.archiveKeepChildren(mid)
        assertTrue(dao.getById(mid)!!.isArchived)
        assertFalse(dao.getById(leaf)!!.isArchived)
        assertEquals(top, dao.getById(leaf)!!.parentId)
        assertEquals(3, dao.rows.value.size) // archived, not deleted
    }

    @Test
    fun archiveWithBranch_archivesSubtree_andRestoreBringsBack() = runTest {
        val top = repo.saveGoal(GoalInput(level = PurposeLevel.LONG_TERM, text = "top"))
        val child = repo.saveGoal(GoalInput(level = PurposeLevel.ANNUAL, text = "c", parentId = top))
        val other = repo.saveGoal(GoalInput(level = PurposeLevel.LONG_TERM, text = "other"))
        repo.archiveWithBranch(top)
        assertTrue(dao.getById(top)!!.isArchived && dao.getById(child)!!.isArchived)
        assertFalse(dao.getById(other)!!.isArchived)
        repo.restore(child)
        assertFalse(dao.getById(child)!!.isArchived)
        assertEquals(top, dao.getById(child)!!.parentId) // link kept for when parent returns
    }

    @Test
    fun editTextOfGoalWhoseParentIsArchived_isAllowed() = runTest {
        val top = repo.saveGoal(GoalInput(level = PurposeLevel.LONG_TERM, text = "top"))
        val child = repo.saveGoal(GoalInput(level = PurposeLevel.ANNUAL, text = "c", parentId = top))
        repo.archiveWithBranch(top)
        repo.restore(child)
        repo.saveGoal(GoalInput(id = child, level = PurposeLevel.ANNUAL, text = "c2", parentId = top))
        assertEquals("c2", dao.getById(child)!!.text)
    }

    @Test
    fun restoringSecondLifePurpose_isRefused() = runTest {
        val old = repo.saveLifePurpose("old")
        repo.archive(old)
        repo.saveLifePurpose("new")
        assertThrows<PurposeRepository.InvalidHierarchyException> { repo.restore(old) }
    }

    @Test
    fun setPrimaryDaily_keepsExactlyOne_andNeverArchivesThePrevious() = runTest {
        val d1 = repo.saveGoal(GoalInput(level = PurposeLevel.DAILY, text = "d1"))
        val d2 = repo.saveGoal(GoalInput(level = PurposeLevel.DAILY, text = "d2"))
        repo.setPrimaryDaily(d1)
        repo.setPrimaryDaily(d2)
        assertEquals(listOf(d2), dao.rows.value.filter { it.isPrimaryDaily }.map { it.id })
        assertFalse(dao.getById(d1)!!.isArchived)
        assertEquals(d2, repo.observePrimaryDaily().first()!!.id)
    }

    @Test
    fun moveAmongSiblings_persistsDenseOrder() = runTest {
        val a = repo.saveGoal(GoalInput(level = PurposeLevel.LONG_TERM, text = "a"))
        val b = repo.saveGoal(GoalInput(level = PurposeLevel.LONG_TERM, text = "b"))
        val c = repo.saveGoal(GoalInput(level = PurposeLevel.LONG_TERM, text = "c"))
        repo.moveAmongSiblings(c, -2)
        val order = dao.rows.value.sortedBy { it.sortOrder }.map { it.id }
        assertEquals(listOf(c, a, b), order)
    }

    @Test
    fun completion_setsAndClearsTimestamp() = runTest {
        val g = repo.saveGoal(GoalInput(level = PurposeLevel.ACTIVITY, text = "act"))
        repo.setCompleted(g, true)
        assertTrue(dao.getById(g)!!.isCompleted)
        assertTrue(dao.getById(g)!!.completedAtMs != null)
        repo.setCompleted(g, false)
        assertNull(dao.getById(g)!!.completedAtMs)
    }

    @Test
    fun reflections_blankClearsOnlyThatAnswer() = runTest {
        repo.saveReflections(mapOf("why_here" to "sample answer", "habit_drop" to "sample habit"))
        repo.saveReflections(mapOf("habit_drop" to "   "))
        val saved = repo.observeReflections().first()
        assertEquals(mapOf("why_here" to "sample answer"), saved)
    }
}
