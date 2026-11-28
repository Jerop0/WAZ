package com.wadhakkir.feature.tasks.domain

/**
 * Where one timed occurrence sits on the daily timeline. [column] / [columnCount] place
 * overlapping items side by side; [hasEnd] = false means the task has no end time and is
 * drawn with a short default height (the stored data is never changed).
 */
data class TimelineBlock(
    val occurrence: TaskOccurrence,
    val startMinute: Int,
    val endMinute: Int,
    val column: Int,
    val columnCount: Int,
    val hasEnd: Boolean,
)

object TimelineLayout {
    /** Display height for a task that has a start but no end. Visual only. */
    const val NO_END_VISUAL_MINUTES = 30

    /**
     * Lay out the timed occurrences of one day. Items that overlap (directly or through a
     * chain) form a cluster; each item takes the first free column in its cluster and all
     * items in the cluster share the cluster's column count.
     */
    fun layout(agenda: List<TaskOccurrence>): List<TimelineBlock> {
        data class Item(val occ: TaskOccurrence, val start: Int, val end: Int, val hasEnd: Boolean)

        val items = agenda.filter { it.isTimed }.map { occ ->
            val start = occ.task.startMinute!!.coerceIn(0, TaskSchedule.MINUTES_PER_DAY - 1)
            val realEnd = occ.task.endMinute
            val end = (realEnd ?: (start + NO_END_VISUAL_MINUTES)).coerceIn(start + 1, TaskSchedule.MINUTES_PER_DAY)
            Item(occ, start, end, realEnd != null)
        }.sortedWith(compareBy<Item>({ it.start }, { -it.end }, { it.occ.task.id }))

        val out = ArrayList<TimelineBlock>()
        var cluster = ArrayList<Pair<Item, Int>>()
        var clusterEnd = -1
        val columnEnds = ArrayList<Int>() // end minute of the last item in each column

        fun flush() {
            val count = (cluster.maxOfOrNull { it.second } ?: -1) + 1
            cluster.forEach { (it, col) -> out += TimelineBlock(it.occ, it.start, it.end, col, count, it.hasEnd) }
            cluster = ArrayList(); columnEnds.clear(); clusterEnd = -1
        }

        for (item in items) {
            if (cluster.isNotEmpty() && item.start >= clusterEnd) flush()
            val col = columnEnds.indexOfFirst { it <= item.start }.let { if (it >= 0) it else columnEnds.size }
            if (col == columnEnds.size) columnEnds.add(item.end) else columnEnds[col] = item.end
            cluster.add(item to col)
            clusterEnd = maxOf(clusterEnd, item.end)
        }
        if (cluster.isNotEmpty()) flush()
        return out
    }

    /** Start minute for a tap at [minuteOfDay], snapped down to a [stepMinutes] slot. */
    fun snapToSlot(minuteOfDay: Int, stepMinutes: Int = 30): Int =
        (minuteOfDay.coerceIn(0, TaskSchedule.MINUTES_PER_DAY - 1) / stepMinutes) * stepMinutes
}
