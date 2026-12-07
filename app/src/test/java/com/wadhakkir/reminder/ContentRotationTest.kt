package com.wadhakkir.reminder

import com.wadhakkir.feature.reminder.domain.ContentRotation
import com.wadhakkir.feature.reminder.domain.DeliveryQueue
import com.wadhakkir.feature.reminder.domain.DeliveryRecord
import com.wadhakkir.feature.reminder.domain.RotationCandidate
import com.wadhakkir.feature.reminder.domain.RotationCategory
import com.wadhakkir.feature.reminder.domain.RotationCodec
import com.wadhakkir.feature.reminder.domain.RotationConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ContentRotationTest {

    private val minute = 60_000L
    private val day = RotationConfig.DAY_MS

    private fun cand(
        id: String,
        cat: RotationCategory,
        topic: String? = null,
        repost: String? = null,
        notBefore: Long = 0L,
        expires: Long? = null,
        revision: Int = 1,
    ) = RotationCandidate(
        ref = id, postId = id, revision = revision, topicId = topic, category = cat,
        title = "t", body = "b", route = "r", repostEventId = repost,
        notBeforeMs = notBefore, expiresAtMs = expires,
    )

    private fun pool(perCategory: Int): List<RotationCandidate> =
        RotationCategory.entries.flatMap { c -> (0 until perCategory).map { cand("${c.name}-$it", c) } }

    private fun record(c: RotationCandidate, at: Long) = DeliveryRecord(
        c.postId, c.revision, c.topicId, c.category, at, c.repostEventId,
    )

    /** Run [n] deliveries, one per minute, feeding each selection back into the history. */
    private fun simulate(candidates: List<RotationCandidate>, n: Int, config: RotationConfig = RotationConfig()): List<DeliveryRecord> {
        val random = Random(42)
        var history = emptyList<DeliveryRecord>()
        var now = 1_000_000_000L
        repeat(n) {
            val sel = ContentRotation.select(candidates, history, now, config, random) ?: return history
            history = listOf(record(sel.candidate, now)) + history
            now += minute
        }
        return history
    }

    @Test
    fun defaultDistributionTracksTheTargetShares() {
        val history = simulate(pool(2000), 1500)
        val d = ContentRotation.distribution(history, window = history.size)
        assertTrue("posts ${d[RotationCategory.POST]}", d.getValue(RotationCategory.POST) in 57.0..63.0)
        assertTrue("hereafter", d.getValue(RotationCategory.HEREAFTER) in 9.0..15.0)
        assertTrue("work", d.getValue(RotationCategory.WORK_RIZQ) in 9.0..15.0)
        assertTrue("adhkar", d.getValue(RotationCategory.ADHKAR) in 4.0..8.0)
        assertTrue("prayer", d.getValue(RotationCategory.PRAYER) in 3.0..7.0)
    }

    @Test
    fun postsStayNearSixtyPercentInEveryRollingWindow() {
        val chronological = simulate(pool(2000), 1000).reversed()
        for (start in 0..chronological.size - 50 step 10) {
            val posts = chronological.subList(start, start + 50).count { it.category == RotationCategory.POST }
            assertTrue("window at $start had $posts posts", posts in 27..33)
        }
    }

    @Test
    fun postsFillTheStreamWhenOtherCategoriesHaveNoContent() {
        val onlyPosts = (0 until 300).map { cand("p$it", RotationCategory.POST) }
        val history = simulate(onlyPosts, 200)
        assertEquals(200, history.size)
        assertTrue(history.all { it.category == RotationCategory.POST })
    }

    @Test
    fun aOneMinuteCadenceIsNeverCappedByTheRotation() {
        // A full day at one reminder per minute: every tick gets content, far beyond 20 or 60.
        val history = simulate(pool(1000), 24 * 60)
        assertEquals(24 * 60, history.size)
    }

    @Test
    fun consecutiveDeliveriesAvoidTheSameTopic() {
        val items = (0 until 200).map { cand("p$it", RotationCategory.POST, topic = "t${it % 4}") }
        val chronological = simulate(items, 100, RotationConfig(topicCooldownMs = 0L)).reversed()
        for (i in 1 until chronological.size) {
            assertFalse("repeat topic at $i", chronological[i].topicId == chronological[i - 1].topicId)
        }
    }

    @Test
    fun standaloneIntentionsNeverExceedFivePercentOfAnyWindow() {
        val history = simulate(pool(2000), 1500)
        val total = ContentRotation.distribution(history, window = history.size)
        assertTrue(total.getValue(RotationCategory.INTENTION) <= 5.0)
        val chronological = history.reversed()
        for (start in 0..chronological.size - 50) {
            val intentions = chronological.subList(start, start + 50).count { it.category == RotationCategory.INTENTION }
            assertTrue("window at $start had $intentions intentions", intentions <= 2)
        }
    }

    @Test
    fun noRunOfNonAdhkarCategoriesWhenAnotherIsAvailable() {
        val chronological = simulate(pool(2000), 800).reversed()
        var run = 1
        for (i in 1 until chronological.size) {
            run = if (chronological[i].category == chronological[i - 1].category) run + 1 else 1
            val limit = if (chronological[i].category == RotationCategory.POST) 3 else 1
            assertTrue("run $run of ${chronological[i].category}", run <= limit)
        }
    }

    @Test
    fun neverRepeatsAnItemWhileUnseenItemsRemain() {
        val history = simulate(pool(400), 600)
        assertEquals(history.size, history.map { it.dedupeKey }.toSet().size)
    }

    @Test
    fun fallsBackToAnotherCategoryWhenOneIsEmpty() {
        val noPrayer = pool(300).filter { it.category != RotationCategory.PRAYER }
        val history = simulate(noPrayer, 200)
        assertEquals(200, history.size)
        assertTrue(history.none { it.category == RotationCategory.PRAYER })
        val sel = ContentRotation.select(noPrayer, emptyList(), 0L, random = Random(1))
        assertNotNull(sel)
    }

    @Test
    fun disabledCategoriesAreNeverSelected() {
        val config = RotationConfig(enabled = setOf(RotationCategory.ADHKAR, RotationCategory.PRAYER))
        val history = simulate(pool(300), 200, config)
        assertTrue(history.all { it.category == RotationCategory.ADHKAR || it.category == RotationCategory.PRAYER })
    }

    @Test
    fun topicCooldownBlocksTheSameSubjectInQuickSuccession() {
        val items = listOf(
            cand("d1", RotationCategory.HEREAFTER, topic = "death"),
            cand("d2", RotationCategory.HEREAFTER, topic = "death"),
            cand("a1", RotationCategory.ADHKAR),
            cand("a2", RotationCategory.ADHKAR),
            cand("a3", RotationCategory.ADHKAR),
        )
        val now = 10 * day
        val history = listOf(record(items[0], now - minute))
        repeat(20) { seed ->
            val sel = ContentRotation.select(items, history, now, random = Random(seed))!!
            assertFalse("d2 is in cooldown", sel.candidate.postId == "d2")
        }
    }

    @Test
    fun topicCooldownIsRelaxedRatherThanGoingSilent() {
        val only = listOf(cand("d2", RotationCategory.HEREAFTER, topic = "death"))
        val history = listOf(DeliveryRecord("d1", 1, "death", RotationCategory.HEREAFTER, 10 * day - minute, null))
        assertEquals("d2", ContentRotation.select(only, history, 10 * day, random = Random(1))?.candidate?.postId)
    }

    @Test
    fun editedPostIsNotDeliveredAgainButAnExplicitRepostIs() {
        val original = cand("p1", RotationCategory.ADHKAR, revision = 1)
        val delivered = listOf(record(original, 0L))
        val edited = original.copy(revision = 2, body = "edited text")
        // The edit is the same stable post and already seen: only recycling (long cooldown) could repeat it.
        val shortlyAfter = ContentRotation.select(listOf(edited), delivered, 1 * day, random = Random(1))
        assertNull(shortlyAfter)
        // An explicit repost event carries a new key and is treated as unseen.
        val reposted = edited.copy(repostEventId = "rp-1")
        val sel = ContentRotation.select(listOf(reposted), delivered, 1 * day, random = Random(1))
        assertNotNull(sel)
        assertFalse(sel!!.recycled)
        // Once delivered as a repost, the same repost event is not repeated either.
        val after = delivered + record(reposted, 1 * day)
        assertNull(ContentRotation.select(listOf(reposted), after.reversed(), 2 * day, random = Random(1)))
    }

    @Test
    fun recyclesOnlyAfterTheUnseenPoolIsExhaustedAndOnlyAfterTheLongCooldown() {
        val items = listOf(cand("a", RotationCategory.ADHKAR), cand("b", RotationCategory.ADHKAR))
        val history = listOf(record(items[1], 2 * day), record(items[0], 1 * day))
        // Both seen, but only 3 days ago: still inside the 14-day recycle cooldown. With the last-resort
        // fallback disabled (huge minimum gap) nothing is recycled yet.
        val noFallback = RotationConfig(minRepeatGapMs = 1000 * day)
        assertNull(ContentRotation.select(items, history, 4 * day, noFallback, Random(1)))
        // After the cooldown, one is recycled (never the most recent delivery).
        val sel = ContentRotation.select(items, history, 20 * day, random = Random(1))!!
        assertTrue(sel.recycled)
        assertEquals("a", sel.candidate.postId)
    }

    @Test
    fun neverGoesSilentWhenTheWholeLibraryWasShownRecently() {
        val items = (1..6).map { cand("a$it", RotationCategory.ADHKAR) }
        // All six delivered 1..6 days ago (inside the 14-day cooldown) - the oldest half is reused.
        val history = items.mapIndexed { i, c -> record(c, 30 * day - (6 - i) * day) }.reversed()
        val sel = ContentRotation.select(items, history, 30 * day, random = Random(5))!!
        assertTrue(sel.recycled)
        assertTrue(sel.candidate.postId in setOf("a1", "a2", "a3"))
        // But never within the minimum repeat gap.
        val tooFresh = listOf(record(items[0], 30 * day - minute), record(items[1], 30 * day - 2 * minute))
        assertNull(ContentRotation.select(items.take(2), tooFresh, 30 * day, random = Random(5)))
    }

    @Test
    fun unseenItemsInAnotherCategoryBeatRecyclingThisOne() {
        val items = listOf(
            cand("old-prayer", RotationCategory.PRAYER),
            cand("fresh-adhkar", RotationCategory.ADHKAR),
        )
        val history = listOf(record(items[0], 0L))
        val sel = ContentRotation.select(items, history, 60 * day, random = Random(3))!!
        assertEquals("fresh-adhkar", sel.candidate.postId)
        assertFalse(sel.recycled)
    }

    @Test
    fun queuedAndExpiredItemsAreNotDeliverable() {
        val now = 5 * day
        val items = listOf(
            cand("queued", RotationCategory.ADHKAR, notBefore = now + day),
            cand("expired", RotationCategory.ADHKAR, expires = now - 1),
        )
        assertNull(ContentRotation.select(items, emptyList(), now, random = Random(1)))
        assertEquals("queued", ContentRotation.select(items, emptyList(), now + day, random = Random(1))?.candidate?.postId)
    }

    @Test
    fun queueSpreadsExcessContentOverFutureDays() {
        val fresh = (1..10).map { cand("n$it", RotationCategory.WORK_RIZQ) }
        val plan = DeliveryQueue.plan(fresh, emptyMap(), emptyList(), nowMs = 0L, perDayBudget = 3)
        assertEquals(3, plan.values.count { it == 0L })
        assertEquals(3, plan.values.count { it == day })
        assertEquals(1, plan.values.count { it == 3 * day })
        // Re-planning is stable: already queued items keep their release time.
        assertEquals(plan, DeliveryQueue.plan(fresh, plan, emptyList(), nowMs = 1_000L, perDayBudget = 3))
    }

    @Test
    fun queueNeverDefersTimeSensitiveContentPastItsExpiry() {
        val urgent = (1..4).map { cand("u$it", RotationCategory.PRAYER, expires = day / 2) }
        val evergreen = (1..4).map { cand("n$it", RotationCategory.WORK_RIZQ) }
        val plan = DeliveryQueue.plan(urgent + evergreen, emptyMap(), emptyList(), nowMs = 0L, perDayBudget = 3)
        // The 4th urgent item would land on day 1 (after its expiry), so it is released immediately.
        assertTrue(urgent.all { plan.getValue(it.dedupeKey) == 0L })
        assertTrue(evergreen.all { plan.getValue(it.dedupeKey) >= day })
    }

    @Test
    fun queueIgnoresAlreadyDeliveredItemsAndPrunesReleasedEntries() {
        val a = cand("a", RotationCategory.ADHKAR)
        val plan = DeliveryQueue.plan(listOf(a), emptyMap(), listOf(record(a, 0L)), nowMs = 10L)
        assertTrue(plan.isEmpty())
        assertEquals(mapOf("x" to 100L), DeliveryQueue.prune(mapOf("x" to 100L, "y" to 5L), nowMs = 50L))
    }

    @Test
    fun queueStateSurvivesRestartThroughTheCodec() {
        val plan = mapOf("p1" to 5L, "p2#rp|odd" to 99L)
        assertEquals(plan, RotationCodec.decodeQueue(RotationCodec.encodeQueue(plan)))
    }

    @Test
    fun historySurvivesRestartThroughTheCodecAndSkipsCorruptLines() {
        val records = listOf(
            DeliveryRecord("post|1", 3, "death", RotationCategory.HEREAFTER, 123L, "rp-9"),
            DeliveryRecord("post-2", 1, null, RotationCategory.ADHKAR, 99L, null),
        )
        val text = RotationCodec.encodeHistory(records) + "\ngarbage line\nx|y|z"
        assertEquals(records, RotationCodec.decodeHistory(text))
        assertTrue(RotationCodec.decodeHistory(null).isEmpty())
    }

    @Test
    fun distributionDiagnosticsReportActualShares() {
        val a = cand("a", RotationCategory.ADHKAR)
        val p = cand("p", RotationCategory.PRAYER)
        val history = listOf(record(a, 3), record(a, 2), record(a, 1), record(p, 0))
        val d = ContentRotation.distribution(history)
        assertEquals(0.0, d.getValue(RotationCategory.POST), 0.001)
        assertEquals(75.0, d.getValue(RotationCategory.ADHKAR), 0.001)
        assertEquals(25.0, d.getValue(RotationCategory.PRAYER), 0.001)
        assertEquals(0.0, d.getValue(RotationCategory.INTENTION), 0.001)
    }
}
