package com.wadhakkir.feature.tasks.domain

import com.wadhakkir.feature.purpose.domain.LinkedWork
import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskEntity

/** Builds the per-goal [LinkedWork] used by goal progress (see PurposeTree.progressOf). */
object TaskProgress {
    fun linkedWork(tasks: List<TaskEntity>): Map<Long, LinkedWork> =
        tasks.asSequence()
            .filter { !it.isArchived && it.purposeId != null }
            .groupBy { it.purposeId!! }
            .mapValues { (_, list) ->
                val oneTime = list.filter { it.recurrence == Recurrence.NONE }
                LinkedWork(
                    oneTimeTotal = oneTime.size,
                    oneTimeDone = oneTime.count { it.isCompleted },
                    recurring = list.count { it.recurrence != Recurrence.NONE },
                )
            }
}
