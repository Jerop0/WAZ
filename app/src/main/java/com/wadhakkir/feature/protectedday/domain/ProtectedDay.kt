package com.wadhakkir.feature.protectedday.domain

/**
 * يومك في أمان — Protected Day.
 *
 * The user chooses the commitments that matter for the day. While any REQUIRED commitment
 * is still unfinished, selected distracting apps stay restricted. When every required
 * commitment is complete, browsing is released automatically for the rest of that day.
 * OPTIONAL commitments are encouraged but never gate browsing.
 *
 * This file is the pure decision core: no Android, no persistence, no clock of its own —
 * callers pass the current minute-of-day in. Everything here is unit-tested with simulated
 * commitments (see ProtectedDayTest) so the gate logic is proven before any device work.
 *
 * Deliberate rules, each covered by a test:
 *  - Release depends ONLY on the day's required commitments, never on long-term/annual goals.
 *  - A day with no required commitments is already released (nothing to gate on).
 *  - Optional commitments never keep the phone restricted.
 *  - Nothing is ever silently marked complete, and carry-forward never duplicates an item.
 */

/** What a commitment is, for its icon/label and where its progress comes from. */
enum class CommitmentKind { PRAYER, QURAN, ADHKAR, LEARNING, READING, TASK, GOAL, REVIEW, CUSTOM }

/** Whether finishing this is needed to release browsing, or merely encouraged. */
enum class Requirement { REQUIRED, OPTIONAL }

/** Unit of measurement for a commitment target/progress. */
enum class CommitmentUnit { COUNT, MINUTES, PAGES }

/**
 * One daily commitment. [target] is the quota the user chose (2 pages, 1000 istighfār,
 * 5 minutes, …); [progress] is how much of it is done. A simple done/undone item uses
 * target = 1. Completion is progress >= target; it is never inferred any other way.
 */
data class Commitment(
    val id: String,
    val title: String,
    val kind: CommitmentKind,
    val requirement: Requirement,
    val unit: CommitmentUnit = CommitmentUnit.COUNT,
    val target: Int = 1,
    val progress: Int = 0,
    /** Minutes-of-day it was completed, for display/order only; null while incomplete. */
    val completedAtMinute: Int? = null,
    /** Optional link to an existing task (no duplication of TaskEntity). */
    val linkedTaskId: Long? = null,
    /** Optional link to an existing goal/purpose (no duplication of PurposeEntity). */
    val linkedGoalId: Long? = null,
) {
    val isComplete: Boolean get() = target > 0 && progress >= target
    val remaining: Int get() = (target - progress).coerceAtLeast(0)
}

/**
 * The user's plan for one calendar day plus whether protection is switched on. Pure data;
 * the repository persists it and supplies [epochDay]. [startMinute] is when protection
 * auto-activates (null = the user starts it by hand). [emergencyUntilMinute], when set,
 * is a minute-of-day before which restriction is suspended (the always-available exit).
 */
data class ProtectedDayPlan(
    val epochDay: Long,
    val commitments: List<Commitment> = emptyList(),
    val active: Boolean = false,
    val startMinute: Int? = null,
    val emergencyUntilMinute: Int? = null,
)

/** A compact view for the UI: the "٣ من ٦" header, what remains, and whether apps are gated. */
data class ProtectedStatus(
    val active: Boolean,
    val released: Boolean,
    val restricting: Boolean,
    val requiredDone: Int,
    val requiredTotal: Int,
    val remaining: List<Commitment>,
    val optionalRemaining: List<Commitment>,
)

object ProtectedDay {

    fun required(plan: ProtectedDayPlan): List<Commitment> =
        plan.commitments.filter { it.requirement == Requirement.REQUIRED }

    fun optional(plan: ProtectedDayPlan): List<Commitment> =
        plan.commitments.filter { it.requirement == Requirement.OPTIONAL }

    fun requiredRemaining(plan: ProtectedDayPlan): List<Commitment> =
        required(plan).filter { !it.isComplete }

    fun requiredDone(plan: ProtectedDayPlan): Int = required(plan).count { it.isComplete }
    fun requiredTotal(plan: ProtectedDayPlan): Int = required(plan).size

    /**
     * Browsing is released exactly when every REQUIRED commitment is complete. A plan with
     * no required commitments is released. Optional progress is irrelevant here — this is a
     * daily-commitment gate, never a lifetime-goal gate.
     */
    fun isReleased(plan: ProtectedDayPlan): Boolean = requiredRemaining(plan).isEmpty()

    /**
     * Should the selected distracting apps be restricted at [nowMinute]?
     * Only while protection is active, at or after the start time, no emergency exit is in
     * effect, and required work still remains. Everything else (calls, camera, Settings) is
     * the caller's allowlist concern, not decided here.
     */
    fun isRestricting(plan: ProtectedDayPlan, nowMinute: Int): Boolean {
        if (!plan.active) return false
        plan.emergencyUntilMinute?.let { if (nowMinute < it) return false }
        plan.startMinute?.let { if (nowMinute < it) return false }
        return !isReleased(plan)
    }

    /**
     * Should the foreground detection service run at all? Only while it can do something for the
     * user: today's gate is restricting, at least one app was chosen to be restricted, and Usage
     * Access is granted. Otherwise no background app detection may stay alive.
     */
    fun shouldRunDetector(
        plan: ProtectedDayPlan?,
        restrictedPackages: Set<String>,
        usageAccessGranted: Boolean,
        nowMinute: Int,
    ): Boolean = plan != null && usageAccessGranted && restrictedPackages.isNotEmpty() && isRestricting(plan, nowMinute)

    fun status(plan: ProtectedDayPlan, nowMinute: Int): ProtectedStatus = ProtectedStatus(
        active = plan.active,
        released = isReleased(plan),
        restricting = isRestricting(plan, nowMinute),
        requiredDone = requiredDone(plan),
        requiredTotal = requiredTotal(plan),
        remaining = requiredRemaining(plan),
        optionalRemaining = optional(plan).filter { !it.isComplete },
    )

    // --- Progress updates (pure; return a new plan, never mutate) --------------------------

    private fun mapItem(plan: ProtectedDayPlan, id: String, f: (Commitment) -> Commitment) =
        plan.copy(commitments = plan.commitments.map { if (it.id == id) f(it) else it })

    /** Set absolute progress on one commitment, clamped to `0..target`; stamps completion. */
    fun setProgress(plan: ProtectedDayPlan, id: String, progress: Int, nowMinute: Int): ProtectedDayPlan =
        mapItem(plan, id) { c ->
            val p = progress.coerceIn(0, c.target)
            c.copy(progress = p, completedAtMinute = if (p >= c.target && c.target > 0) nowMinute else null)
        }

    /** Add [delta] to a commitment's progress (e.g. +100 istighfār, +1 page). */
    fun addProgress(plan: ProtectedDayPlan, id: String, delta: Int, nowMinute: Int): ProtectedDayPlan {
        val current = plan.commitments.firstOrNull { it.id == id } ?: return plan
        return setProgress(plan, id, current.progress + delta, nowMinute)
    }

    /** Mark a simple commitment done / not done. Completion is only ever set by the user. */
    fun setDone(plan: ProtectedDayPlan, id: String, done: Boolean, nowMinute: Int): ProtectedDayPlan =
        mapItem(plan, id) { c ->
            if (done) c.copy(progress = c.target.coerceAtLeast(1), completedAtMinute = nowMinute)
            else c.copy(progress = 0, completedAtMinute = null)
        }

    // --- Daily rollover -------------------------------------------------------------------

    /**
     * The unresolved REQUIRED commitments from a finished day, for the carry-forward review.
     * These are shown to the user at the day boundary; they are NEVER auto-completed and
     * NEVER auto-inserted into the next day. The user decides per item.
     */
    fun unresolvedForReview(plan: ProtectedDayPlan): List<Commitment> = requiredRemaining(plan)

    /**
     * Build the next day's plan from the user's chosen template for the new day plus the
     * items the user explicitly chose to carry forward. De-duplicated by id so a carried
     * item never doubles a template item — this is what prevents an endless accumulating
     * lock from stale tasks. Carried items keep their partial progress (state is preserved).
     */
    fun nextDay(
        newEpochDay: Long,
        template: List<Commitment>,
        carriedForward: List<Commitment> = emptyList(),
    ): ProtectedDayPlan {
        val byId = LinkedHashMap<String, Commitment>()
        template.forEach { byId[it.id] = it }
        carriedForward.forEach { c -> byId.putIfAbsent(c.id, c) }
        return ProtectedDayPlan(epochDay = newEpochDay, commitments = byId.values.toList())
    }
}
