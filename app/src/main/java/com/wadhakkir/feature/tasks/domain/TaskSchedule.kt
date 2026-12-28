package com.wadhakkir.feature.tasks.domain

import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskEntity
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

/** Problems that block saving a task. Each maps to one clear Arabic message in the UI. */
enum class TaskProblem {
    BLANK_TITLE,
    TIME_OUT_OF_RANGE,
    END_WITHOUT_START,
    END_NOT_AFTER_START,
    TIME_WITHOUT_DATE,
    RECURRING_WITHOUT_DATE,
    WEEKLY_WITHOUT_DAYS,
}

/** One task on one specific day (recurring tasks yield one per matching day). */
data class TaskOccurrence(val task: TaskEntity, val epochDay: Long, val done: Boolean) {
    val isTimed: Boolean get() = !task.allDay && task.startMinute != null
}

/** Weekday bitmask helpers: bit (dayOfWeek.value - 1). */
object Weekdays {
    fun bit(day: DayOfWeek): Int = 1 shl (day.value - 1)
    fun contains(mask: Int, day: DayOfWeek): Boolean = mask and bit(day) != 0
    fun toggle(mask: Int, day: DayOfWeek): Int = mask xor bit(day)
    fun of(vararg days: DayOfWeek): Int = days.fold(0) { m, d -> m or bit(d) }

    /** The 7 weekdays starting from [first], e.g. Saturday → Sat, Sun, …, Fri. */
    fun ordered(first: DayOfWeek): List<DayOfWeek> = (0L until 7L).map { first.plus(it) }
}

/**
 * Pure scheduling rules for tasks (no Android imports; JVM-tested). The UI and the
 * repository both use these, so validation and expansion are defined exactly once.
 */
object TaskSchedule {
    const val MINUTES_PER_DAY = 1440

    fun validate(
        title: String,
        dateEpochDay: Long?,
        startMinute: Int?,
        endMinute: Int?,
        allDay: Boolean,
        recurrence: Recurrence,
        recurrenceDays: Int,
    ): List<TaskProblem> {
        val out = ArrayList<TaskProblem>()
        if (title.isBlank()) out += TaskProblem.BLANK_TITLE
        if (!allDay) {
            if (startMinute != null && startMinute !in 0 until MINUTES_PER_DAY) out += TaskProblem.TIME_OUT_OF_RANGE
            if (endMinute != null && endMinute !in 1..MINUTES_PER_DAY) out += TaskProblem.TIME_OUT_OF_RANGE
            if (endMinute != null && startMinute == null) out += TaskProblem.END_WITHOUT_START
            if (startMinute != null && endMinute != null && endMinute <= startMinute) out += TaskProblem.END_NOT_AFTER_START
            if ((startMinute != null || endMinute != null) && dateEpochDay == null) out += TaskProblem.TIME_WITHOUT_DATE
        }
        if (recurrence != Recurrence.NONE && dateEpochDay == null) out += TaskProblem.RECURRING_WITHOUT_DATE
        if (recurrence == Recurrence.WEEKLY && recurrenceDays and 0b1111111 == 0) out += TaskProblem.WEEKLY_WITHOUT_DAYS
        return out.distinct()
    }

    /** Duration in minutes when both times are set and valid, else null. */
    fun durationMinutes(startMinute: Int?, endMinute: Int?): Int? =
        if (startMinute != null && endMinute != null && endMinute > startMinute) endMinute - startMinute else null

    /** End minute for a start plus a duration, capped at midnight. */
    fun endForDuration(startMinute: Int, minutes: Int): Int = (startMinute + minutes).coerceAtMost(MINUTES_PER_DAY)

    /**
     * Does [task] fall on [epochDay]? Archived tasks never do; a series never runs past
     * its [TaskEntity.untilEpochDay]; [skippedDays] removes individual occurrences.
     */
    fun occursOn(task: TaskEntity, epochDay: Long, skippedDays: Set<Long> = emptySet()): Boolean {
        if (task.isArchived) return false
        val first = task.dateEpochDay ?: return false
        if (epochDay < first) return false
        if (task.recurrence != Recurrence.NONE) {
            if (task.untilEpochDay != null && epochDay > task.untilEpochDay) return false
            if (epochDay in skippedDays) return false
        }
        return when (task.recurrence) {
            Recurrence.NONE -> epochDay == first
            Recurrence.DAILY -> true
            Recurrence.WEEKLY -> Weekdays.contains(task.recurrenceDays, LocalDate.ofEpochDay(epochDay).dayOfWeek)
        }
    }

    /** Completed on that day? One-time tasks use their flag; recurring use per-day rows. */
    fun isDone(task: TaskEntity, epochDay: Long, completedDays: Map<Long, Set<Long>>): Boolean =
        if (task.recurrence == Recurrence.NONE) task.isCompleted
        else completedDays[task.id]?.contains(epochDay) == true

    /** All tasks on [epochDay]: timed ones by start time, then whole-day ones. */
    fun dayAgenda(
        tasks: List<TaskEntity>,
        epochDay: Long,
        completedDays: Map<Long, Set<Long>>,
        skippedDays: Map<Long, Set<Long>> = emptyMap(),
    ): List<TaskOccurrence> =
        tasks.filter { occursOn(it, epochDay, skippedDays[it.id].orEmpty()) }
            .map { TaskOccurrence(it, epochDay, isDone(it, epochDay, completedDays)) }
            .sortedWith(
                compareBy<TaskOccurrence>({ !it.isTimed }, { it.task.startMinute ?: Int.MAX_VALUE })
                    .thenByDescending { it.task.priority.ordinal }
                    .thenBy { it.task.createdAtMs }
                    .thenBy { it.task.id },
            )

    /** Active tasks with no date: open first, then by priority, then newest. */
    fun unscheduled(tasks: List<TaskEntity>): List<TaskEntity> =
        tasks.filter { !it.isArchived && it.dateEpochDay == null }
            .sortedWith(compareBy<TaskEntity>({ it.isCompleted }).thenByDescending { it.priority.ordinal }.thenByDescending { it.createdAtMs })

    /** Ids of timed occurrences that overlap another timed occurrence on the same day. */
    fun conflicts(agenda: List<TaskOccurrence>): Set<Long> {
        val timed = agenda.filter { it.isTimed }.sortedBy { it.task.startMinute }
        val out = HashSet<Long>()
        for (i in timed.indices) for (j in i + 1 until timed.size) {
            val a = timed[i].task; val b = timed[j].task
            val aEnd = a.endMinute ?: (a.startMinute!! + 1)
            val bEnd = b.endMinute ?: (b.startMinute!! + 1)
            if (b.startMinute!! < aEnd && a.startMinute!! < bEnd) { out += a.id; out += b.id }
        }
        return out
    }

    /** The 7 epoch days of the week containing [anyDay], starting on [firstDayOfWeek]. */
    fun weekOf(anyDay: Long, firstDayOfWeek: DayOfWeek): List<Long> {
        val date = LocalDate.ofEpochDay(anyDay)
        val back = ((date.dayOfWeek.value - firstDayOfWeek.value) + 7) % 7
        val start = anyDay - back
        return (0 until 7).map { start + it }
    }

    // --- Arabic formatting ---

    private val arabic = Locale("ar")
    private fun n(v: Int): String = NumberFormat.getIntegerInstance(arabic).format(v.toLong())
    private fun pad2(v: Int): String = NumberFormat.getIntegerInstance(arabic).apply { minimumIntegerDigits = 2 }.format(v.toLong())

    /** "08:30" (24h) or "8:30 م" (12h with ص/م). */
    fun formatTime(minute: Int, use24h: Boolean): String {
        val m = minute.coerceIn(0, MINUTES_PER_DAY)
        val h = (m / 60) % 24
        val mm = m % 60
        if (m == MINUTES_PER_DAY) return if (use24h) "${pad2(24)}:${pad2(0)}" else "${n(12)}:${pad2(0)} ص"
        return if (use24h) "${pad2(h)}:${pad2(mm)}"
        else {
            val h12 = if (h % 12 == 0) 12 else h % 12
            "${n(h12)}:${pad2(mm)} ${if (h < 12) "ص" else "م"}"
        }
    }

    /** «٢:٤٢» without ص or م, where the name of the prayer already says which half of the day it is. */
    fun formatClock(minute: Int, use24h: Boolean): String = if (use24h) formatTime(minute, true) else formatTime(minute, false).substringBefore(' ')

    /** "30 دقيقة", "ساعة", "ساعتان و15 دقيقة" — with Arabic count agreement. */
    fun formatDuration(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        fun mins(x: Int) = when {
            x == 1 -> "دقيقة"
            x == 2 -> "دقيقتان"
            x in 3..10 -> "${n(x)} دقائق"
            else -> "${n(x)} دقيقة"
        }
        fun hours(x: Int) = when {
            x == 1 -> "ساعة"
            x == 2 -> "ساعتان"
            x in 3..10 -> "${n(x)} ساعات"
            else -> "${n(x)} ساعة"
        }
        return when {
            h == 0 -> mins(m)
            m == 0 -> hours(h)
            else -> "${hours(h)} و${mins(m)}"
        }
    }
}
