package com.wadhakkir

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wadhakkir.core.data.db.WaDhakkirDatabase
import com.wadhakkir.feature.purpose.data.GoalInput
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskInput
import com.wadhakkir.feature.tasks.data.TaskRepository
import com.wadhakkir.feature.tasks.domain.EditScope
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The repository logic against real Room + SQLite (the JVM tests use an in-memory fake). */
@RunWith(AndroidJUnit4::class)
class RoomRepositoryTest {
    private lateinit var db: WaDhakkirDatabase
    private lateinit var purposes: PurposeRepository
    private lateinit var tasks: TaskRepository
    private val day = 20_000L

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, WaDhakkirDatabase::class.java).build()
        purposes = PurposeRepository(db.purposeDao(), db.reflectionDao())
        tasks = TaskRepository(db.taskDao())
    }

    @After fun tearDown() = db.close()

    @Test
    fun lifePurpose_savedTwice_isOneRow() = runTest {
        val a = purposes.saveLifePurpose("first")
        val b = purposes.saveLifePurpose("second")
        assertEquals(a, b)
        assertEquals(listOf("second"), purposes.getAllActive().map { it.text })
    }

    @Test
    fun hierarchy_archiveKeepChildren_reparentsInATransaction() = runTest {
        val top = purposes.saveGoal(GoalInput(level = PurposeLevel.LONG_TERM, text = "top"))
        val mid = purposes.saveGoal(GoalInput(level = PurposeLevel.ANNUAL, text = "mid", parentId = top))
        val leaf = purposes.saveGoal(GoalInput(level = PurposeLevel.MONTHLY, text = "leaf", parentId = mid))
        purposes.archiveKeepChildren(mid)
        assertEquals(top, purposes.getById(leaf)!!.parentId)
        assertTrue(purposes.getById(mid)!!.isArchived)
        assertEquals(1, purposes.observeArchived().first().size)
    }

    @Test
    fun primaryDaily_isExclusive_onRealSql() = runTest {
        val d1 = purposes.saveGoal(GoalInput(level = PurposeLevel.DAILY, text = "d1"))
        val d2 = purposes.saveGoal(GoalInput(level = PurposeLevel.DAILY, text = "d2"))
        purposes.setPrimaryDaily(d1)
        purposes.setPrimaryDaily(d2)
        assertEquals(listOf(d2), purposes.getAllActive().filter { it.isPrimaryDaily }.map { it.id })
    }

    @Test
    fun quranTarget_carriesToTheNextDay_onRealSql() = runTest {
        val quran = com.wadhakkir.feature.quran.data.DailyQuranRepository(db.dailyQuranDao())
        quran.setTargets(day, pages = 5, ayahs = 0)
        quran.addPages(day, 2)
        quran.setTargets(day - 3, pages = 9, ayahs = 0) // an older day must not win
        val next = quran.observeToday(day + 1).first()!!
        assertEquals(5, next.targetPages); assertEquals(0, next.pagesRead)
        quran.addPages(day + 1, 1)
        assertEquals(1, quran.observeToday(day + 1).first()!!.pagesRead)
        assertEquals(2, quran.observeToday(day).first()!!.pagesRead)
    }

    @Test
    fun task_dateAndTime_persistExactly() = runTest {
        val id = tasks.save(TaskInput(title = "read", dateEpochDay = day, startMinute = 8 * 60, endMinute = 8 * 60 + 30))
        val t = tasks.getById(id)!!
        assertEquals(day, t.dateEpochDay); assertEquals(480, t.startMinute); assertEquals(510, t.endMinute)
    }

    @Test
    fun recurring_split_movesLaterCompletions_onRealSql() = runTest {
        val id = tasks.save(TaskInput(title = "ward", dateEpochDay = day, startMinute = 480, endMinute = 510, recurrence = Recurrence.DAILY))
        tasks.setDone(id, day + 1, true)
        tasks.setDone(id, day + 5, true)
        val newId = tasks.saveEdit(
            TaskInput(id = id, title = "ward v2", dateEpochDay = day + 3, startMinute = 600, endMinute = 630, recurrence = Recurrence.DAILY),
            occurrenceDay = day + 3, scope = EditScope.THIS_AND_FOLLOWING, occurrenceDone = false,
        )
        val done = tasks.observeCompletedDays().first()
        assertEquals(setOf(day + 1), done[id]); assertEquals(setOf(day + 5), done[newId])
        assertEquals(day + 2, tasks.getById(id)!!.untilEpochDay)
    }

    @Test
    fun recurring_thisOnly_andSkip_onRealSql() = runTest {
        val id = tasks.save(TaskInput(title = "ward", dateEpochDay = day, recurrence = Recurrence.DAILY))
        tasks.saveEdit(TaskInput(id = id, title = "moved", dateEpochDay = day + 2, recurrence = Recurrence.DAILY), day + 2, EditScope.THIS, false)
        tasks.skipOccurrence(id, day + 4)
        val all = tasks.observeActive().first()
        val skips = tasks.observeSkippedDays().first()
        val done = tasks.observeCompletedDays().first()
        assertEquals(listOf("moved"), TaskSchedule.dayAgenda(all, day + 2, done, skips).map { it.task.title })
        assertTrue(TaskSchedule.dayAgenda(all, day + 4, done, skips).isEmpty())
        assertEquals(listOf("ward"), TaskSchedule.dayAgenda(all, day + 3, done, skips).map { it.task.title })
        tasks.restoreOccurrence(id, day + 4)
        assertFalse(TaskSchedule.dayAgenda(tasks.observeActive().first(), day + 4, done, tasks.observeSkippedDays().first()).isEmpty())
    }
}
