package com.wadhakkir.feature.azkar.domain

/** The place in one section while it is read: one dhikr at a time. Pure; the counts are kept by the caller until the day ends. */
object AdhkarReading {
    fun isDone(index: Int, targets: List<Int>, counts: Map<Int, Int>): Boolean = (counts[index] ?: 0) >= targets[index]

    fun doneOf(targets: List<Int>, counts: Map<Int, Int>): Int = targets.indices.count { isDone(it, targets, counts) }

    /** Where the user stopped: the first dhikr that is left, or the start when none or all are done. */
    fun start(targets: List<Int>, counts: Map<Int, Int>): Int =
        targets.indices.firstOrNull { !isDone(it, targets, counts) } ?: 0

    /** The next one that is left after [index], then the ones skipped before it; null when the section is complete. */
    fun next(index: Int, targets: List<Int>, counts: Map<Int, Int>): Int? {
        val left = targets.indices.filter { !isDone(it, targets, counts) }
        return left.firstOrNull { it > index } ?: left.firstOrNull { it != index }
    }

    /** One large dhikr fills the page; a long one has the size of a text that is read. */
    fun size(letters: Int): Int = when {
        letters <= 60 -> 38
        letters <= 160 -> 31
        letters <= 420 -> 26
        else -> 23
    }
}
