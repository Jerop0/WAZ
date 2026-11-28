package com.wadhakkir.tasks

import com.wadhakkir.feature.purpose.data.GoalPriority
import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskCompletionEntity
import com.wadhakkir.feature.tasks.data.TaskDao
import com.wadhakkir.feature.tasks.data.TaskEntity
import com.wadhakkir.feature.tasks.data.TaskInput
import com.wadhakkir.feature.tasks.data.TaskRepository
import com.wadhakkir.feature.tasks.data.TaskSkipEntity
import com.wadhakkir.feature.tasks.domain.EditScope
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.tasks.domain.TaskProblem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** In-memory stand-in for TaskDao mirroring its SQL semantics. */
class FakeTaskDao : TaskDao() {
    val tasks = MutableStateFlow<List<TaskEntity>>(emptyList())
    val completions = MutableStateFlow<List<TaskCompletionEntity>>(emptyList())
    private var nextId = 1L
    private fun mutate(id: Long, f: (TaskEntity) -> TaskEntity) { tasks.value = tasks.value.map { if (it.id == id) f(it) else it } }

    override fun observeActive(): Flow<List<TaskEntity>> = tasks.map { l -> l.filter { !it.isArchived } }
    override fun observeArchived(): Flow<List<TaskEntity>> = tasks.map { l -> l.filter { it.isArchived } }
    override fun observeById(id: Long): Flow<TaskEntity?> = tasks.map { l -> l.firstOrNull { it.id == id } }
    override fun observeForPurpose(purposeId: Long): Flow<List<TaskEntity>> =
        tasks.map { l -> l.filter { it.purposeId == purposeId && !it.isArchived } }
    override fun observeCompletions(): Flow<List<TaskCompletionEntity>> = completions
    override suspend fun getById(id: Long) = tasks.value.firstOrNull { it.id == id }
    override suspend fun insert(task: TaskEntity): Long {
        require(task.id == 0L); val id = nextId++; tasks.value = tasks.value + task.copy(id = id); return id
    }
    override suspend fun update(task: TaskEntity) { require(tasks.value.any { it.id == task.id }); mutate(task.id) { task } }
    override suspend fun setArchived(id: Long, archived: Boolean, now: Long) = mutate(id) { it.copy(isArchived = archived, updatedAtMs = now) }
    override suspend fun setCompleted(id: Long, done: Boolean, completedAt: Long?, now: Long) =
        mutate(id) { it.copy(isCompleted = done, completedAtMs = completedAt, updatedAtMs = now) }
    override suspend fun insertCompletion(completion: TaskCompletionEntity) {
        completions.value = completions.value.filterNot { it.taskId == completion.taskId && it.epochDay == completion.epochDay } + completion
    }
    override suspend fun deleteCompletion(taskId: Long, epochDay: Long) {
        completions.value = completions.value.filterNot { it.taskId == taskId && it.epochDay == epochDay }
    }

    val skips = MutableStateFlow<List<TaskSkipEntity>>(emptyList())
    override fun observeSkips(): Flow<List<TaskSkipEntity>> = skips
    override suspend fun insertSkip(skip: TaskSkipEntity) { skips.value = skips.value.filterNot { it == skip } + skip }
    override suspend fun deleteSkip(taskId: Long, epochDay: Long) { skips.value = skips.value.filterNot { it.taskId == taskId && it.epochDay == epochDay } }
    override suspend fun setUntil(id: Long, until: Long?, now: Long) = mutate(id) { it.copy(untilEpochDay = until, updatedAtMs = now) }
    override suspend fun moveCompletions(fromId: Long, toId: Long, fromDay: Long) {
        completions.value = completions.value.map { if (it.taskId == fromId && it.epochDay >= fromDay) it.copy(taskId = toId) else it }
    }
    override suspend fun moveSkips(fromId: Long, toId: Long, fromDay: Long) {
        skips.value = skips.value.map { if (it.taskId == fromId && it.epochDay >= fromDay) it.copy(taskId = toId) else it }
    }
}

class TaskRepositoryTest {
    private lateinit var dao: FakeTaskDao
    private lateinit var repo: TaskRepository
    private var now = 10_000L
    private val day = 20_000L

    @Before fun setUp() { dao = FakeTaskDao(); repo = TaskRepository(dao) { now++ } }

    @Test
    fun createThenEdit_sameRecord_createdAtKept_noDuplicates() = runTest {
        val id = repo.save(TaskInput(title = "read", dateEpochDay = day, startMinute = 480, endMinute = 510))
        val created = dao.getById(id)!!.createdAtMs
        repeat(3) { repo.save(TaskInput(id = id, title = "read more", dateEpochDay = day, startMinute = 480, endMinute = 540, priority = GoalPriority.HIGH)) }
        assertEquals(1, dao.tasks.value.size)
        val t = dao.getById(id)!!
        assertEquals("read more", t.title); assertEquals(540, t.endMinute); assertEquals(created, t.createdAtMs)
    }

    @Test
    fun invalidTask_isRejected_andNothingWritten() = runTest {
        try {
            repo.save(TaskInput(title = "x", dateEpochDay = day, startMinute = 600, endMinute = 540))
            fail("expected validation error")
        } catch (e: TaskRepository.TaskValidationException) {
            assertTrue(TaskProblem.END_NOT_AFTER_START in e.problems)
        }
        assertTrue(dao.tasks.value.isEmpty())
    }

    @Test
    fun allDay_dropsTimes_andWeeklyDaysOnlyKeptForWeekly() = runTest {
        val id = repo.save(TaskInput(title = "x", dateEpochDay = day, startMinute = 600, endMinute = 660, allDay = true, recurrenceDays = 5))
        val t = dao.getById(id)!!
        assertNull(t.startMinute); assertNull(t.endMinute); assertEquals(0, t.recurrenceDays)
    }

    @Test
    fun unscheduledTask_staysUnscheduled() = runTest {
        val id = repo.save(TaskInput(title = "someday"))
        assertNull(dao.getById(id)!!.dateEpochDay)
    }

    @Test
    fun oneTimeCompletion_usesFlag() = runTest {
        val id = repo.save(TaskInput(title = "x", dateEpochDay = day))
        repo.setDone(id, day, true)
        assertTrue(dao.getById(id)!!.isCompleted)
        repo.setDone(id, day, false)
        assertFalse(dao.getById(id)!!.isCompleted)
        assertNull(dao.getById(id)!!.completedAtMs)
    }

    @Test
    fun recurringCompletion_isPerDay() = runTest {
        val id = repo.save(TaskInput(title = "ward", dateEpochDay = day, recurrence = Recurrence.DAILY))
        repo.setDone(id, day, true)
        repo.setDone(id, day + 1, true)
        repo.setDone(id, day + 1, false)
        assertEquals(mapOf(id to setOf(day)), repo.observeCompletedDays().first())
        assertFalse(dao.getById(id)!!.isCompleted) // the series itself is never "done"
    }

    @Test
    fun reschedule_keepsDuration() = runTest {
        val id = repo.save(TaskInput(title = "x", dateEpochDay = day, startMinute = 480, endMinute = 525))
        repo.reschedule(id, day + 2, 600)
        val t = dao.getById(id)!!
        assertEquals(day + 2, t.dateEpochDay); assertEquals(600, t.startMinute); assertEquals(645, t.endMinute)
    }

    @Test
    fun rescheduleToNoDay_unschedulesCleanly() = runTest {
        val id = repo.save(TaskInput(title = "x", dateEpochDay = day, startMinute = 480, endMinute = 525))
        repo.reschedule(id, null, null)
        val t = dao.getById(id)!!
        assertNull(t.dateEpochDay); assertNull(t.startMinute); assertNull(t.endMinute)
    }

    @Test
    fun archiveAndRestore_neverDeletes() = runTest {
        val id = repo.save(TaskInput(title = "x"))
        repo.archive(id)
        assertTrue(repo.observeActive().first().isEmpty())
        assertEquals(1, dao.tasks.value.size)
        repo.restore(id)
        assertEquals(1, repo.observeActive().first().size)
    }

    @Test
    fun linkedToGoal_isQueryableByGoal() = runTest {
        repo.save(TaskInput(title = "a", purposeId = 7L))
        repo.save(TaskInput(title = "b", purposeId = 8L))
        assertEquals(listOf("a"), repo.observeForPurpose(7L).first().map { it.title })
    }

    // --- WAZ-016: recurring-series editing ---

    private suspend fun agenda(d: Long) = TaskSchedule.dayAgenda(
        repo.observeActive().first(), d, repo.observeCompletedDays().first(), repo.observeSkippedDays().first(),
    )

    @Test
    fun editThisOccurrenceOnly_changesOneDay_seriesIntact() = runTest {
        val id = repo.save(TaskInput(title = "ward", dateEpochDay = day, startMinute = 480, endMinute = 510, recurrence = Recurrence.DAILY))
        val newId = repo.saveEdit(
            TaskInput(id = id, title = "ward (late)", dateEpochDay = day + 2, startMinute = 1200, endMinute = 1230, recurrence = Recurrence.DAILY),
            occurrenceDay = day + 2, scope = EditScope.THIS, occurrenceDone = false,
        )
        assertTrue(newId != id)
        assertEquals(listOf("ward (late)"), agenda(day + 2).map { it.task.title }) // no duplicate
        assertEquals(listOf("ward"), agenda(day + 1).map { it.task.title })
        assertEquals(listOf("ward"), agenda(day + 3).map { it.task.title })
        assertEquals(480, dao.getById(id)!!.startMinute) // series untouched
    }

    @Test
    fun editThisAndFollowing_splits_andMovesLaterCompletions() = runTest {
        val id = repo.save(TaskInput(title = "ward", dateEpochDay = day, startMinute = 480, endMinute = 510, recurrence = Recurrence.DAILY))
        repo.setDone(id, day + 1, true) // before the split: stays with the old series
        repo.setDone(id, day + 5, true) // after the split: moves to the new series
        val newId = repo.saveEdit(
            TaskInput(id = id, title = "ward v2", dateEpochDay = day + 3, startMinute = 600, endMinute = 630, recurrence = Recurrence.DAILY),
            occurrenceDay = day + 3, scope = EditScope.THIS_AND_FOLLOWING, occurrenceDone = false,
        )
        assertEquals(day + 2, dao.getById(id)!!.untilEpochDay)
        assertEquals(listOf("ward"), agenda(day + 2).map { it.task.title })
        assertEquals(listOf("ward v2"), agenda(day + 3).map { it.task.title })
        val done = repo.observeCompletedDays().first()
        assertEquals(setOf(day + 1), done[id]); assertEquals(setOf(day + 5), done[newId])
        assertTrue(agenda(day + 5).single().done)
    }

    @Test
    fun editEntireSeries_updatesInPlace_keepsCompletions() = runTest {
        val id = repo.save(TaskInput(title = "ward", dateEpochDay = day, startMinute = 480, endMinute = 510, recurrence = Recurrence.DAILY))
        repo.setDone(id, day + 1, true)
        val same = repo.saveEdit(
            TaskInput(id = id, title = "ward all", dateEpochDay = day + 1, startMinute = 500, endMinute = 530, recurrence = Recurrence.DAILY),
            occurrenceDay = day + 1, scope = EditScope.ALL, occurrenceDone = true,
        )
        assertEquals(id, same)
        assertEquals(day, dao.getById(id)!!.dateEpochDay) // start unchanged (occurrence day not moved)
        assertEquals("ward all", agenda(day + 4).single().task.title)
        assertTrue(agenda(day + 1).single().done)
        assertEquals(1, dao.tasks.value.size)
    }

    @Test
    fun skipOneOccurrence_isReversible() = runTest {
        val id = repo.save(TaskInput(title = "ward", dateEpochDay = day, recurrence = Recurrence.DAILY))
        repo.setDone(id, day + 1, true)
        repo.skipOccurrence(id, day + 1)
        assertTrue(agenda(day + 1).isEmpty())
        assertTrue(repo.observeCompletedDays().first()[id].isNullOrEmpty()) // skipping drops that day's completion
        repo.restoreOccurrence(id, day + 1)
        assertEquals(1, agenda(day + 1).size)
    }
}
