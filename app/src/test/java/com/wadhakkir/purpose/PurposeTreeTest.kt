package com.wadhakkir.purpose

import com.wadhakkir.feature.purpose.data.GoalPriority
import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.domain.PurposeTree
import com.wadhakkir.feature.purpose.domain.StepProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hierarchy logic tests. Generic sample text only — never real personal goals. */
class PurposeTreeTest {

    private fun goal(
        id: Long,
        level: PurposeLevel,
        parentId: Long? = null,
        sortOrder: Int = 0,
        done: Boolean = false,
        created: Long = id,
        target: Long? = null,
        priority: GoalPriority = GoalPriority.NORMAL,
        primary: Boolean = false,
    ) = PurposeEntity(
        id = id, level = level, text = "goal $id", parentId = parentId,
        isPrimaryDaily = primary, sortOrder = sortOrder, priority = priority,
        targetDateMs = target, isCompleted = done,
        createdAtMs = created, updatedAtMs = created,
    )

    @Test
    fun forest_nestsChildren_andOrdersSiblingsBySortOrder() {
        val life = goal(1, PurposeLevel.LIFE)
        val a = goal(2, PurposeLevel.LONG_TERM, parentId = 1L, sortOrder = 1)
        val b = goal(3, PurposeLevel.LONG_TERM, parentId = 1L, sortOrder = 0)
        val forest = PurposeTree.buildForest(listOf(a, life, b))
        assertEquals(1, forest.size)
        assertEquals(1L, forest[0].goal.id)
        assertEquals(listOf(3L, 2L), forest[0].children.map { it.goal.id })
        assertEquals(1, forest[0].children[0].depth)
    }

    @Test
    fun forest_orphanWithMissingParent_becomesRoot_notHidden() {
        val orphan = goal(5, PurposeLevel.WEEKLY, parentId = 99L)
        val forest = PurposeTree.buildForest(listOf(orphan))
        assertEquals(listOf(5L), forest.map { it.goal.id })
    }

    @Test
    fun forest_corruptCycle_terminates_andKeepsEveryGoal() {
        val x = goal(1, PurposeLevel.WEEKLY, parentId = 2L)
        val y = goal(2, PurposeLevel.MONTHLY, parentId = 1L)
        val all = PurposeTree.flatten(PurposeTree.buildForest(listOf(x, y))).map { it.goal.id }.toSet()
        assertEquals(setOf(1L, 2L), all)
    }

    @Test
    fun progress_countsLeafSteps_honestly() {
        val parent = goal(1, PurposeLevel.WEEKLY)
        val d1 = goal(2, PurposeLevel.DAILY, parentId = 1L, done = true)
        val d2 = goal(3, PurposeLevel.DAILY, parentId = 1L)
        val d3 = goal(4, PurposeLevel.DAILY, parentId = 1L)
        val node = PurposeTree.buildForest(listOf(parent, d1, d2, d3)).single()
        assertEquals(StepProgress(done = 1, total = 3), node.progress)
    }

    @Test
    fun progress_rollsUpThroughLevels() {
        val m = goal(1, PurposeLevel.MONTHLY)
        val w = goal(2, PurposeLevel.WEEKLY, parentId = 1L)
        val a1 = goal(3, PurposeLevel.ACTIVITY, parentId = 2L, done = true)
        val a2 = goal(4, PurposeLevel.ACTIVITY, parentId = 2L, done = true)
        val w2 = goal(5, PurposeLevel.WEEKLY, parentId = 1L) // open leaf
        val node = PurposeTree.buildForest(listOf(m, w, a1, a2, w2)).single()
        assertEquals(StepProgress(done = 2, total = 3), node.progress)
    }

    @Test
    fun progress_completedParent_countsWholeSubtreeDone() {
        val p = goal(1, PurposeLevel.WEEKLY, done = true)
        val c = goal(2, PurposeLevel.DAILY, parentId = 1L)
        val node = PurposeTree.buildForest(listOf(p, c)).single()
        assertTrue(node.progress.isComplete)
    }

    @Test
    fun needsNextStep_flagsBigGoalsWithoutOpenSteps_only() {
        val longTerm = goal(1, PurposeLevel.LONG_TERM)                 // no children
        val weekly = goal(2, PurposeLevel.WEEKLY)
        val doneDaily = goal(3, PurposeLevel.DAILY, parentId = 2L, done = true) // all children done
        val daily = goal(4, PurposeLevel.DAILY)                        // actionable itself
        val annual = goal(5, PurposeLevel.ANNUAL)
        val openMonthly = goal(6, PurposeLevel.MONTHLY, parentId = 5L) // annual has open step

        val nodes = PurposeTree.flatten(
            PurposeTree.buildForest(listOf(longTerm, weekly, doneDaily, daily, annual, openMonthly)),
        ).associateBy { it.goal.id }

        assertTrue(nodes.getValue(1L).needsNextStep)
        assertTrue(nodes.getValue(2L).needsNextStep)
        assertFalse(nodes.getValue(4L).needsNextStep)
        assertFalse(nodes.getValue(5L).needsNextStep)
        assertTrue(nodes.getValue(6L).needsNextStep) // the monthly itself has no step yet
    }

    @Test
    fun allowedChildLevels_respectHierarchy_andAllowSkipping() {
        assertEquals(PurposeLevel.entries.drop(1), PurposeTree.allowedChildLevels(null))
        assertEquals(
            listOf(PurposeLevel.DAILY, PurposeLevel.ACTIVITY),
            PurposeTree.allowedChildLevels(PurposeLevel.WEEKLY),
        )
        assertTrue(PurposeTree.allowedChildLevels(PurposeLevel.ACTIVITY).isEmpty())
        assertEquals(PurposeLevel.LONG_TERM, PurposeTree.defaultChildLevel(PurposeLevel.LIFE))
        assertEquals(null, PurposeTree.defaultChildLevel(PurposeLevel.ACTIVITY))
    }

    @Test
    fun canChangeLevel_keepsParentAboveAndChildrenBelow() {
        // parent ANNUAL, children DAILY -> MONTHLY or WEEKLY ok
        assertTrue(PurposeTree.canChangeLevel(PurposeLevel.WEEKLY, PurposeLevel.ANNUAL, listOf(PurposeLevel.DAILY)))
        // can't go above parent
        assertFalse(PurposeTree.canChangeLevel(PurposeLevel.LONG_TERM, PurposeLevel.ANNUAL, emptyList()))
        // can't go below a child
        assertFalse(PurposeTree.canChangeLevel(PurposeLevel.ACTIVITY, null, listOf(PurposeLevel.DAILY)))
        // LIFE reserved
        assertFalse(PurposeTree.canChangeLevel(PurposeLevel.LIFE, null, emptyList()))
    }

    @Test
    fun suggestNextActions_ordersByPrimaryThenDateThenPriority() {
        val far = goal(1, PurposeLevel.ACTIVITY, target = 500)
        val near = goal(2, PurposeLevel.ACTIVITY, target = 100)
        val undated = goal(3, PurposeLevel.DAILY, priority = GoalPriority.HIGH)
        val primary = goal(4, PurposeLevel.DAILY, primary = true)
        val done = goal(5, PurposeLevel.ACTIVITY, target = 1, done = true)
        val notActionable = goal(6, PurposeLevel.WEEKLY, target = 1)
        val out = PurposeTree.suggestNextActions(listOf(far, near, undated, primary, done, notActionable), limit = 4)
        assertEquals(listOf(4L, 2L, 1L, 3L), out.map { it.id })
    }

    @Test
    fun descendantIds_collectsWholeSubtree() {
        val all = listOf(
            goal(1, PurposeLevel.LONG_TERM),
            goal(2, PurposeLevel.ANNUAL, parentId = 1L),
            goal(3, PurposeLevel.MONTHLY, parentId = 2L),
            goal(4, PurposeLevel.ANNUAL, parentId = 1L),
            goal(5, PurposeLevel.LONG_TERM),
        )
        assertEquals(setOf(2L, 3L, 4L), PurposeTree.descendantIds(1L, all))
        assertTrue(PurposeTree.descendantIds(5L, all).isEmpty())
    }

    @Test
    fun moveAmongSiblings_movesAndClamps() {
        val ids = listOf(10L, 20L, 30L)
        assertEquals(listOf(20L, 10L, 30L), PurposeTree.moveAmongSiblings(ids, 20L, -1))
        assertEquals(listOf(10L, 30L, 20L), PurposeTree.moveAmongSiblings(ids, 20L, +1))
        assertEquals(ids, PurposeTree.moveAmongSiblings(ids, 10L, -1)) // clamp at top
        assertEquals(ids, PurposeTree.moveAmongSiblings(ids, 99L, +1)) // unknown id
    }
}
