package com.wadhakkir.feature.purpose.domain

import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.purpose.data.PurposeLevel

/**
 * Honest progress: completed steps out of total steps. A "step" is a leaf goal (a goal
 * with no open sub-goals). No invented percentages — the UI shows "x من y".
 */
data class StepProgress(val done: Int, val total: Int) {
    val fraction: Float get() = if (total == 0) 0f else done.toFloat() / total
    val isComplete: Boolean get() = total > 0 && done == total
}

/**
 * Tasks linked directly to one goal (archived tasks excluded). One-time tasks count as
 * steps; recurring tasks are habits — they never "finish", so they are not counted in
 * progress, but they do count as an open next step.
 */
data class LinkedWork(val oneTimeTotal: Int = 0, val oneTimeDone: Int = 0, val recurring: Int = 0) {
    val hasOpenWork: Boolean get() = oneTimeDone < oneTimeTotal || recurring > 0

    companion object { val NONE = LinkedWork() }
}

/** One goal in the rendered hierarchy, with its computed children and signals. */
data class GoalNode(
    val goal: PurposeEntity,
    val children: List<GoalNode>,
    val progress: StepProgress,
    /** True when this goal has no open, actionable step beneath it. */
    val needsNextStep: Boolean,
    val depth: Int,
    /** Tasks linked directly to this goal. */
    val work: LinkedWork = LinkedWork.NONE,
) {
    /** Progress is measured by sub-goals / linked tasks (otherwise the goal is one step). */
    val isMeasured: Boolean get() = children.isNotEmpty() || work.oneTimeTotal > 0
}

/**
 * Pure hierarchy logic for MY PURPOSE (no Android imports; JVM-tested). The Room layer
 * stores a flat list linked by stable ids; everything structural is derived here.
 */
object PurposeTree {

    /** Levels that are themselves concrete actions (never flagged as missing a step). */
    private val actionableLevels = setOf(PurposeLevel.DAILY, PurposeLevel.ACTIVITY)

    /** Manual sibling order, then creation, then id — fully deterministic. */
    val siblingOrder: Comparator<PurposeEntity> =
        compareBy<PurposeEntity>({ it.sortOrder }, { it.createdAtMs }, { it.id })

    /**
     * Build the forest from ACTIVE goals. A goal whose parent is missing (or itself)
     * becomes a root, and goals caught in a corrupt cycle are still emitted — so no
     * user goal is ever hidden by a broken link.
     */
    fun buildForest(
        active: List<PurposeEntity>,
        linked: Map<Long, LinkedWork> = emptyMap(),
    ): List<GoalNode> {
        val byId = active.associateBy { it.id }
        val childrenOf: Map<Long?, List<PurposeEntity>> = active.groupBy { e ->
            val p = e.parentId
            if (p != null && p != e.id && byId.containsKey(p)) p else null
        }
        val visited = HashSet<Long>()

        fun build(e: PurposeEntity, depth: Int): GoalNode {
            visited.add(e.id)
            val kids = childrenOf[e.id].orEmpty()
                .sortedWith(siblingOrder)
                .filter { it.id !in visited }
                .map { build(it, depth + 1) }
            val work = linked[e.id] ?: LinkedWork.NONE
            return GoalNode(
                goal = e,
                children = kids,
                progress = progressOf(e, kids, work),
                needsNextStep = needsNextStep(e, kids, work),
                depth = depth,
                work = work,
            )
        }

        val roots = childrenOf[null].orEmpty()
            .sortedWith(compareBy<PurposeEntity> { it.level.ordinal }.then(siblingOrder))
        val result = roots.map { build(it, 0) }.toMutableList()
        for (e in active.sortedWith(siblingOrder)) {
            if (e.id !in visited) result.add(build(e, 0)) // cycle survivors
        }
        return result
    }

    /**
     * Counting rule (WAZ-032): a goal's work = its sub-goals' work + the one-time tasks
     * linked directly to it. Each task is counted once, at its own goal, and rolls up by
     * summation, so nothing is double-counted. A goal with neither is one step itself. A
     * goal the user completed counts its whole subtree as done.
     */
    fun progressOf(goal: PurposeEntity, children: List<GoalNode>, work: LinkedWork = LinkedWork.NONE): StepProgress {
        if (children.isEmpty() && work.oneTimeTotal == 0) {
            return StepProgress(done = if (goal.isCompleted) 1 else 0, total = 1)
        }
        val total = children.sumOf { it.progress.total } + work.oneTimeTotal
        if (goal.isCompleted) return StepProgress(done = total, total = total)
        return StepProgress(done = children.sumOf { it.progress.done } + work.oneTimeDone, total = total)
    }

    fun needsNextStep(goal: PurposeEntity, children: List<GoalNode>, work: LinkedWork = LinkedWork.NONE): Boolean =
        !goal.isCompleted &&
            goal.level !in actionableLevels &&
            children.none { !it.goal.isCompleted } &&
            !work.hasOpenWork

    /** Depth-first flattening (parent before children), preserving sibling order. */
    fun flatten(forest: List<GoalNode>): List<GoalNode> {
        val out = ArrayList<GoalNode>()
        fun walk(n: GoalNode) { out.add(n); n.children.forEach(::walk) }
        forest.forEach(::walk)
        return out
    }

    /** Levels a new child may take under [parentLevel] (null = top-level goal). */
    fun allowedChildLevels(parentLevel: PurposeLevel?): List<PurposeLevel> =
        if (parentLevel == null) PurposeLevel.entries.filter { it != PurposeLevel.LIFE }
        else PurposeLevel.entries.filter { it.ordinal > parentLevel.ordinal }

    /** The natural next level down, or null when [parentLevel] cannot have children. */
    fun defaultChildLevel(parentLevel: PurposeLevel?): PurposeLevel? =
        allowedChildLevels(parentLevel).firstOrNull()

    /**
     * Whether a goal may change to [newLevel] given its parent's level and its
     * children's levels. LIFE is reserved for the single canonical life purpose.
     */
    fun canChangeLevel(
        newLevel: PurposeLevel,
        parentLevel: PurposeLevel?,
        childLevels: List<PurposeLevel>,
    ): Boolean =
        newLevel != PurposeLevel.LIFE &&
            (parentLevel == null || parentLevel.ordinal < newLevel.ordinal) &&
            childLevels.all { it.ordinal > newLevel.ordinal }

    /**
     * Open, concrete actions (DAILY / ACTIVITY) the user could do next, most relevant
     * first: today's main goal, then nearest target date, then priority, then order.
     */
    fun suggestNextActions(active: List<PurposeEntity>, limit: Int = 3): List<PurposeEntity> =
        active.asSequence()
            .filter { !it.isCompleted && !it.isArchived && it.level in actionableLevels }
            .sortedWith(
                compareByDescending<PurposeEntity> { it.isPrimaryDaily }
                    .thenBy { it.targetDateMs ?: Long.MAX_VALUE }
                    .thenByDescending { it.priority.ordinal }
                    .then(siblingOrder),
            )
            .take(limit)
            .toList()

    /** All descendants of [rootId] (excluding the root), cycle-safe. */
    fun descendantIds(rootId: Long, active: List<PurposeEntity>): Set<Long> {
        val childrenOf = active.groupBy { it.parentId }
        val out = LinkedHashSet<Long>()
        val queue = ArrayDeque<Long>().apply { add(rootId) }
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (child in childrenOf[cur].orEmpty()) {
                if (child.id != rootId && out.add(child.id)) queue.add(child.id)
            }
        }
        return out
    }

    /** New sibling order after moving [id] by [delta] places (clamped to bounds). */
    fun moveAmongSiblings(orderedIds: List<Long>, id: Long, delta: Int): List<Long> {
        val from = orderedIds.indexOf(id)
        if (from < 0) return orderedIds
        val to = (from + delta).coerceIn(0, orderedIds.lastIndex)
        if (to == from) return orderedIds
        return orderedIds.toMutableList().apply { add(to, removeAt(from)) }
    }
}
