package com.wadhakkir.tasks

import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.domain.PurposeTree
import com.wadhakkir.feature.purpose.domain.StepProgress
import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskEntity
import com.wadhakkir.feature.tasks.domain.TaskProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** WAZ-032 counting rules: goal progress includes linked tasks, without double counting. */
class GoalProgressWithTasksTest {

    private fun goal(id: Long, level: PurposeLevel, parent: Long? = null, done: Boolean = false) =
        PurposeEntity(id = id, level = level, text = "g$id", parentId = parent, isCompleted = done, createdAtMs = id, updatedAtMs = id)

    private fun task(id: Long, goal: Long?, done: Boolean = false, rec: Recurrence = Recurrence.NONE, archived: Boolean = false) =
        TaskEntity(
            id = id, title = "t$id", purposeId = goal, isCompleted = done, recurrence = rec, isArchived = archived,
            dateEpochDay = if (rec == Recurrence.NONE) null else 1L, createdAtMs = id, updatedAtMs = id,
        )

    private fun nodes(goals: List<PurposeEntity>, tasks: List<TaskEntity>) =
        PurposeTree.flatten(PurposeTree.buildForest(goals, TaskProgress.linkedWork(tasks))).associateBy { it.goal.id }

    @Test
    fun goalWithOnlyTasks_isMeasuredByThem() {
        val n = nodes(listOf(goal(1, PurposeLevel.WEEKLY)), listOf(task(10, 1, done = true), task(11, 1)))
        assertEquals(StepProgress(1, 2), n.getValue(1).progress)
        assertTrue(n.getValue(1).isMeasured)
    }

    @Test
    fun subGoalsAndOwnTasks_add_andRollUpOnce() {
        val goals = listOf(goal(1, PurposeLevel.LONG_TERM), goal(2, PurposeLevel.MONTHLY, parent = 1))
        val tasks = listOf(task(10, 2, done = true), task(11, 2), task(12, 1, done = true))
        val n = nodes(goals, tasks)
        assertEquals(StepProgress(1, 2), n.getValue(2).progress)
        assertEquals(StepProgress(2, 3), n.getValue(1).progress) // 2 from child + 1 own; nothing counted twice
    }

    @Test
    fun recurringTasks_notCounted_butAreAnOpenStep() {
        val n = nodes(listOf(goal(1, PurposeLevel.WEEKLY)), listOf(task(10, 1, rec = Recurrence.DAILY)))
        assertEquals(StepProgress(0, 1), n.getValue(1).progress) // goal counted as itself
        assertFalse(n.getValue(1).isMeasured)
        assertFalse(n.getValue(1).needsNextStep) // it has a habit to do
    }

    @Test
    fun archivedTasks_excluded() {
        val n = nodes(listOf(goal(1, PurposeLevel.WEEKLY)), listOf(task(10, 1, archived = true)))
        assertEquals(StepProgress(0, 1), n.getValue(1).progress)
        assertTrue(n.getValue(1).needsNextStep)
    }

    @Test
    fun tasksOfArchivedOrMissingGoals_countedNowhere() {
        val n = nodes(listOf(goal(1, PurposeLevel.WEEKLY)), listOf(task(10, 99, done = true)))
        assertEquals(StepProgress(0, 1), n.getValue(1).progress)
    }

    @Test
    fun completedGoal_countsLinkedTasksDone() {
        val n = nodes(listOf(goal(1, PurposeLevel.WEEKLY, done = true)), listOf(task(10, 1), task(11, 1)))
        assertEquals(StepProgress(2, 2), n.getValue(1).progress)
    }

    @Test
    fun openLinkedTask_meansGoalHasANextStep() {
        val n = nodes(listOf(goal(1, PurposeLevel.MONTHLY)), listOf(task(10, 1)))
        assertFalse(n.getValue(1).needsNextStep)
        val allDone = nodes(listOf(goal(1, PurposeLevel.MONTHLY)), listOf(task(10, 1, done = true)))
        assertTrue(allDone.getValue(1).needsNextStep) // everything done but the goal is still open
    }
}
