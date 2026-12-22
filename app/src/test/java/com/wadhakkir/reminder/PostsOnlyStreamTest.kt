package com.wadhakkir.reminder

import com.wadhakkir.feature.reminder.data.RotationPrefs
import com.wadhakkir.feature.reminder.domain.ContentRotation
import com.wadhakkir.feature.reminder.domain.DeliveryQueue
import com.wadhakkir.feature.reminder.domain.DeliveryRecord
import com.wadhakkir.feature.reminder.domain.PostCycle
import com.wadhakkir.feature.reminder.domain.RotationCandidate
import com.wadhakkir.feature.reminder.domain.RotationCategory
import com.wadhakkir.feature.reminder.domain.RotationConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** This release: the general rotating stream delivers published posts and nothing else. */
class PostsOnlyStreamTest {
    private val minute = 60_000L
    private val day = RotationConfig.DAY_MS

    private fun post(id: String, topic: String) = RotationCandidate(
        ref = "CONTENT:$id", postId = id, topicId = topic, category = RotationCategory.POST,
        title = "t", body = "b", route = "content/1",
    )

    private fun other(id: String, cat: RotationCategory) = RotationCandidate(
        ref = id, postId = id, category = cat, title = "t", body = "b", route = "r",
    )

    @Test
    fun oldSavedSettingsCannotReEnableNonPostSources() {
        // Everything an older version may have stored, including legacySentences = true.
        val prefs = RotationPrefs(posts = true, adhkar = true, prayer = true, hereafter = true, workRizq = true, intention = true, legacySentences = true)
        val config = prefs.toPostsOnlyConfig()
        assertEquals(setOf(RotationCategory.POST), config.enabled)
        assertEquals(mapOf(RotationCategory.POST to 100), config.weights) // no 60/40 split
        assertTrue(RotationPrefs(posts = false).toPostsOnlyConfig().enabled.isEmpty())
    }

    @Test
    fun nonPostCandidatesAreNeverSelectedEvenIfOneLeakedIntoThePool() {
        val config = RotationPrefs().toPostsOnlyConfig()
        val pool = listOf(
            other("SENTENCE:1", RotationCategory.HEREAFTER), other("AYAH:2:255", RotationCategory.ADHKAR),
            other("PRAYER:x", RotationCategory.PRAYER), other("INT:1", RotationCategory.INTENTION),
        )
        assertNull(ContentRotation.select(pool, emptyList(), 0L, config, Random(1)))
        val withPost = pool + post("p1", "death")
        assertEquals("p1", ContentRotation.select(withPost, emptyList(), 0L, config, Random(1))!!.candidate.postId)
    }

    private fun runCycles(posts: List<RotationCandidate>, n: Int, startHistory: List<DeliveryRecord> = emptyList(), startCycle: Long = 0L, step: Long = minute): Triple<List<String>, List<DeliveryRecord>, Long> {
        val config = RotationPrefs(topicCooldownHours = 0).toPostsOnlyConfig()
        var history = startHistory
        var cycle = startCycle
        var now = 1_000_000_000L + (startHistory.firstOrNull()?.deliveredAtMs ?: 0L)
        val shown = mutableListOf<String>()
        repeat(n) { i ->
            val pick = PostCycle.select(posts, history, cycle, now, config, Random(i))!!
            cycle = pick.cycleStartMs
            val c = pick.selection.candidate
            shown += c.postId
            history = listOf(DeliveryRecord(c.postId, 1, c.topicId, c.category, now, null)) + history
            now += step
        }
        return Triple(shown, history, cycle)
    }

    @Test
    fun everyPostIsShownOnceBeforeAnyRepeatsAndCyclesContinue() {
        val posts = (0 until 30).map { post("p$it", "t${it % 3}") }
        val (shown, _, _) = runCycles(posts, 120, step = day) // one post a day
        shown.chunked(30).forEach { cycle -> assertEquals(posts.map { it.postId }.toSet(), cycle.toSet()) }
        shown.windowed(7).forEach { week -> assertEquals("no post twice in seven days", 7, week.toSet().size) }
    }

    @Test
    fun aSmallLibraryWaitsInsteadOfRepeatingWithinSevenDays() {
        val config = RotationPrefs(topicCooldownHours = 0).toPostsOnlyConfig()
        val posts = listOf(post("a", "t"), post("b", "t"))
        val now = 100 * day
        val history = listOf(
            DeliveryRecord("a", 1, "t", RotationCategory.POST, now - 2 * day, null),
            DeliveryRecord("b", 1, "t", RotationCategory.POST, now - 6 * day, null),
        )
        assertNull(PostCycle.select(posts, history, 0L, now, config, Random(1)))
        assertEquals("b", PostCycle.select(posts, history, 0L, now + day, config, Random(1))!!.selection.candidate.postId)
    }

    @Test
    fun theCycleSurvivesARestartAndANewPostJoinsTheCurrentCycle() {
        val posts = (0 until 10).map { post("p$it", "t${it % 2}") }
        // Show 4, "restart" (history and cycle start are persisted), then a new post is published.
        val (first, history, cycle) = runCycles(posts, 4)
        val withNew = posts + post("new", "t9")
        val (rest, _, _) = runCycles(withNew, 7, history, cycle)
        assertEquals(11, (first + rest).toSet().size) // the 6 unseen + the new one, no repeat
    }

    @Test
    fun noGeneralDeliveryPathReferencesSentenceOrAyahSources() {
        val root = listOf("src/main/java/com/wadhakkir", "app/src/main/java/com/wadhakkir").map(::File).first { it.isDirectory }
        val delivery = listOf(
            "feature/reminder/data/GeneralStream.kt",
            "feature/reminder/data/ReminderAlarmReceiver.kt",
            "feature/reminder/data/ReminderNotifier.kt",
            "feature/reminder/data/ReminderPresenter.kt",
            "feature/reminder/platform/OverlayPresenter.kt",
        )
        val forbidden = listOf("SentenceCatalog", "eligiblePool", "nextSentence", "sentenceCandidates", "QuranNotifyPrefs", "quranCandidates", "showReminder(")
        for (path in delivery) {
            val text = File(root, path).readText()
            for (token in forbidden) assertFalse("$path references $token", text.contains(token))
        }
    }

    @Test
    fun explicitRepostIsDeliveredNextWithoutWaitingForTheCycleOrTopicCooldown() {
        val config = RotationPrefs(topicCooldownHours = 6).toPostsOnlyConfig()
        val posts = listOf(post("a", "death"), post("b", "repentance"), post("c", "provision"))
        val now = 10 * day
        // "a" (death topic) was shown a minute ago; "b" and "c" are still unseen in this cycle.
        val history = listOf(DeliveryRecord("a", 1, "death", RotationCategory.POST, now - minute, null))
        val reposted = posts.map { if (it.postId == "a") it.copy(repostEventId = "ev1") else it }
        repeat(20) { seed ->
            val pick = PostCycle.select(reposted, history, now - day, now, config, Random(seed))!!
            assertEquals("a#ev1", pick.selection.candidate.dedupeKey)
            assertEquals(now - day, pick.cycleStartMs) // the cycle is not reset by a repost
        }
        // Once shown, the same repost event is an ordinary member of the rotation again.
        val after = listOf(DeliveryRecord("a", 1, "death", RotationCategory.POST, now, "ev1")) + history
        val next = PostCycle.select(reposted, after, now - day, now + minute, config, Random(3))!!
        assertTrue(next.selection.candidate.postId in setOf("b", "c"))
    }

    @Test
    fun plainEditIsNotRedeliveredButEveryRepostEventIs() {
        val config = RotationPrefs(topicCooldownHours = 0).toPostsOnlyConfig()
        val edited = post("a", "death").copy(revision = 2)
        val history = listOf(DeliveryRecord("a", 1, "death", RotationCategory.POST, 5 * day, null))
        val other = post("b", "repentance")
        val pick = PostCycle.select(listOf(edited, other), history, 4 * day, 5 * day + minute, config, Random(1))!!
        assertEquals("b", pick.selection.candidate.postId) // the edit keeps its key: not sent again
        val second = edited.copy(repostEventId = "ev2")
        val again = PostCycle.select(listOf(second, other), history, 4 * day, 5 * day + minute, config, Random(1))!!
        assertEquals("a#ev2", again.selection.candidate.dedupeKey)
    }

    @Test
    fun repostIsNeverDeferredByTheFreshQueueButNewPostsAre() {
        val fresh = (1..7).map { post("n$it", "t$it") } + post("old", "death").copy(repostEventId = "ev9")
        val queue = DeliveryQueue.plan(fresh, emptyMap(), emptyList(), nowMs = day, perDayBudget = 3)
        assertFalse("old#ev9" in queue)
        assertTrue(queue.values.any { it > day }) // bulk new posts are still spread over days
        val gated = DeliveryQueue.applyGates(fresh, queue)
        assertEquals(0L, gated.single { it.repostEventId != null }.notBeforeMs)
    }
}
