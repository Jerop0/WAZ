package com.wadhakkir.reminder

import com.wadhakkir.feature.reminder.data.RotationPrefs
import com.wadhakkir.feature.reminder.domain.ContentRotation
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

    private fun runCycles(posts: List<RotationCandidate>, n: Int, startHistory: List<DeliveryRecord> = emptyList(), startCycle: Long = 0L): Triple<List<String>, List<DeliveryRecord>, Long> {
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
            now += minute
        }
        return Triple(shown, history, cycle)
    }

    @Test
    fun everyPostIsShownOnceBeforeAnyRepeatsAndCyclesContinue() {
        val posts = (0 until 30).map { post("p$it", "t${it % 3}") }
        val (shown, _, _) = runCycles(posts, 24 * 60)
        assertEquals(24 * 60, shown.size) // never silent at a one-minute cadence
        shown.chunked(30).forEach { cycle -> assertEquals(posts.map { it.postId }.toSet(), cycle.toSet()) }
        // No post twice in a row across a cycle boundary either.
        shown.zipWithNext().forEach { (a, b) -> assertTrue(a != b) }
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
}
