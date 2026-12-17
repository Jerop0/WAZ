package com.wadhakkir.protectedday

import com.wadhakkir.feature.protectedday.domain.Commitment
import com.wadhakkir.feature.protectedday.domain.CommitmentKind
import com.wadhakkir.feature.protectedday.domain.ProtectedDay
import com.wadhakkir.feature.protectedday.domain.ProtectedDayPlan
import com.wadhakkir.feature.protectedday.domain.Requirement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectedDayTest {

    private fun req(id: String, kind: CommitmentKind, target: Int = 1, progress: Int = 0) =
        Commitment(id, id, kind, Requirement.REQUIRED, target = target, progress = progress)

    private fun opt(id: String, kind: CommitmentKind, target: Int = 1, progress: Int = 0) =
        Commitment(id, id, kind, Requirement.OPTIONAL, target = target, progress = progress)

    private fun plan(vararg c: Commitment, active: Boolean = true, start: Int? = null) =
        ProtectedDayPlan(epochDay = 20_000, commitments = c.toList(), active = active, startMinute = start)

    @Test
    fun release_needsEveryRequired_optionalIgnored() {
        val p = plan(
            req("prayers", CommitmentKind.PRAYER, target = 5, progress = 5),
            req("quran", CommitmentKind.QURAN, target = 2, progress = 2),
            req("adhkar", CommitmentKind.ADHKAR, target = 1000, progress = 300), // not done
            opt("extra", CommitmentKind.READING),                                 // optional, ignored
        )
        assertFalse(ProtectedDay.isReleased(p))
        val done = ProtectedDay.setProgress(p, "adhkar", 1000, nowMinute = 600)
        assertTrue(ProtectedDay.isReleased(done))               // all required complete now
        assertEquals(3, ProtectedDay.requiredTotal(done))       // optional not counted
    }

    @Test
    fun emptyRequired_isReleased_evenWithIncompleteOptional() {
        val p = plan(opt("extraQuran", CommitmentKind.QURAN, target = 10, progress = 1))
        assertTrue(ProtectedDay.isReleased(p))                  // nothing to gate on
        assertFalse(ProtectedDay.isRestricting(p, nowMinute = 720))
    }

    @Test
    fun optionalNeverBlocks_evenWhenFarFromDone() {
        val p = plan(
            req("task", CommitmentKind.TASK, progress = 1),     // required, done
            opt("moreIstighfar", CommitmentKind.ADHKAR, target = 10_000, progress = 0),
        )
        assertTrue(ProtectedDay.isReleased(p))
        assertFalse(ProtectedDay.isRestricting(p, nowMinute = 1000))
    }

    @Test
    fun restricting_respectsActive_startTime_andRelease() {
        val p = plan(req("quran", CommitmentKind.QURAN, target = 2, progress = 0), start = 480) // 08:00
        assertFalse(ProtectedDay.isRestricting(p, nowMinute = 400))  // before start → not yet
        assertTrue(ProtectedDay.isRestricting(p, nowMinute = 500))   // after start, work remains
        val inactive = p.copy(active = false)
        assertFalse(ProtectedDay.isRestricting(inactive, nowMinute = 500))
    }

    @Test
    fun emergencyExit_suspendsRestriction_untilItsMinute() {
        val p = plan(req("quran", CommitmentKind.QURAN, target = 2, progress = 0))
            .copy(emergencyUntilMinute = 610)
        assertFalse(ProtectedDay.isRestricting(p, nowMinute = 600)) // within emergency window
        assertTrue(ProtectedDay.isRestricting(p, nowMinute = 620))  // window passed, still gated
    }

    @Test
    fun completionIsNeverInferred_onlySetExplicitly() {
        val p = plan(req("adhkar", CommitmentKind.ADHKAR, target = 1000, progress = 999))
        assertFalse(ProtectedDay.isReleased(p))                 // 999/1000 is not "close enough"
        val plus = ProtectedDay.addProgress(p, "adhkar", delta = 1, nowMinute = 300)
        assertTrue(plus.commitments.single().isComplete)
        assertEquals(300, plus.commitments.single().completedAtMinute)
    }

    @Test
    fun setProgress_clampsAndStampsAndUnstamps() {
        val p = plan(req("pages", CommitmentKind.READING, target = 2, progress = 0))
        val over = ProtectedDay.setProgress(p, "pages", 9, nowMinute = 100)
        assertEquals(2, over.commitments.single().progress)     // clamped to target
        assertTrue(over.commitments.single().isComplete)
        val back = ProtectedDay.setProgress(over, "pages", 1, nowMinute = 200)
        assertFalse(back.commitments.single().isComplete)
        assertEquals(null, back.commitments.single().completedAtMinute) // completion stamp cleared
    }

    @Test
    fun status_reportsCountsAndRemaining() {
        val p = plan(
            req("prayers", CommitmentKind.PRAYER, target = 5, progress = 5),
            req("quran", CommitmentKind.QURAN, target = 2, progress = 1),
            req("task", CommitmentKind.TASK, progress = 0),
            opt("extra", CommitmentKind.READING, progress = 0),
        )
        val s = ProtectedDay.status(p, nowMinute = 720)
        assertEquals(1, s.requiredDone)
        assertEquals(3, s.requiredTotal)
        assertEquals(listOf("quran", "task"), s.remaining.map { it.id })
        assertEquals(listOf("extra"), s.optionalRemaining.map { it.id })
        assertTrue(s.restricting)
    }

    @Test
    fun rollover_unresolvedAreReviewed_neverAutoCompleted() {
        val p = plan(
            req("prayers", CommitmentKind.PRAYER, target = 5, progress = 5), // done
            req("quran", CommitmentKind.QURAN, target = 2, progress = 1),    // unresolved
            req("task", CommitmentKind.TASK, progress = 0),                  // unresolved
        )
        val review = ProtectedDay.unresolvedForReview(p)
        assertEquals(listOf("quran", "task"), review.map { it.id })
        // Nothing was mutated to "complete" by reviewing:
        assertFalse(ProtectedDay.isReleased(p))
    }

    @Test
    fun nextDay_dedupesCarryForward_preservesProgress_noAccumulation() {
        val template = listOf(
            req("prayers", CommitmentKind.PRAYER, target = 5),
            req("quran", CommitmentKind.QURAN, target = 2),
        )
        val carried = listOf(
            req("quran", CommitmentKind.QURAN, target = 2, progress = 1), // already in template → must not double
            req("task", CommitmentKind.TASK, progress = 0),               // genuinely carried
        )
        val next = ProtectedDay.nextDay(newEpochDay = 20_001, template = template, carriedForward = carried)
        assertEquals(listOf("prayers", "quran", "task"), next.commitments.map { it.id }) // no duplicate quran
        // The template's quran wins its slot (fresh day's quota), carry-forward did not stack a second one.
        assertEquals(0, next.commitments.first { it.id == "quran" }.progress)
        assertEquals(20_001, next.epochDay)
    }

    @Test
    fun nextDay_carriedItemKeepsItsState_whenNotInTemplate() {
        val next = ProtectedDay.nextDay(
            newEpochDay = 20_002,
            template = listOf(req("prayers", CommitmentKind.PRAYER, target = 5)),
            carriedForward = listOf(req("essay", CommitmentKind.LEARNING, target = 30, progress = 12)),
        )
        val essay = next.commitments.first { it.id == "essay" }
        assertEquals(12, essay.progress) // state preserved, not reset
    }

    @Test
    fun detectorRunsOnlyWhileItCanActuallyHelp() {
        val restricting = plan(req("quran", CommitmentKind.QURAN, target = 2))
        val apps = setOf("com.example.social")
        assertTrue(ProtectedDay.shouldRunDetector(restricting, apps, usageAccessGranted = true, nowMinute = 600))
        // No chosen apps, no Usage Access, no plan, inactive or released: no background detection.
        assertFalse(ProtectedDay.shouldRunDetector(restricting, emptySet(), usageAccessGranted = true, nowMinute = 600))
        assertFalse(ProtectedDay.shouldRunDetector(restricting, apps, usageAccessGranted = false, nowMinute = 600))
        assertFalse(ProtectedDay.shouldRunDetector(null, apps, usageAccessGranted = true, nowMinute = 600))
        assertFalse(ProtectedDay.shouldRunDetector(restricting.copy(active = false), apps, usageAccessGranted = true, nowMinute = 600))
        val done = ProtectedDay.setProgress(restricting, "quran", 2, nowMinute = 600)
        assertFalse(ProtectedDay.shouldRunDetector(done, apps, usageAccessGranted = true, nowMinute = 601))
        val exit = restricting.copy(emergencyUntilMinute = 630)
        assertFalse(ProtectedDay.shouldRunDetector(exit, apps, usageAccessGranted = true, nowMinute = 600))
    }
}
