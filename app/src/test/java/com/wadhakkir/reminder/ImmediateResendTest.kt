package com.wadhakkir.reminder

import com.wadhakkir.feature.reminder.domain.DeliveryRecord
import com.wadhakkir.feature.reminder.domain.ImmediateResend
import com.wadhakkir.feature.reminder.domain.RotationCandidate
import com.wadhakkir.feature.reminder.domain.RotationCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Explicit resend: one notification per event, unchanged posts included, retries never doubled. */
class ImmediateResendTest {
    private val hour = 60 * 60 * 1000L
    private val now = 1_000 * hour

    /** The same unchanged post (same id, same revision) with an optional resend event. */
    private fun post(eventId: String? = null, createdAt: Long? = eventId?.let { now - hour }, revision: Int = 3) =
        RotationCandidate(
            ref = "CONTENT:1", postId = "p1", revision = revision, topicId = "intention",
            category = RotationCategory.POST, title = "النية", body = "إنما الأعمال بالنيات", route = "content/1",
            repostEventId = eventId, repostCreatedAtMs = createdAt,
        )

    private fun seen(vararg c: RotationCandidate) = c.map { it.dedupeKey }.toSet()

    @Test
    fun anUnchangedAlreadyShownPostIsSentAgainByANewEvent() {
        val shownBefore = post() // delivered once at first publication
        val resend = post(eventId = "evt-A") // identical content and revision, new event
        val due = ImmediateResend.due(listOf(resend), seen(shownBefore), now)
        assertEquals(listOf("evt-A"), due.map { it.repostEventId })
    }

    @Test
    fun aRetriedSyncOfTheSameEventIsNotShownTwice() {
        val resend = post(eventId = "evt-A")
        assertTrue(ImmediateResend.due(listOf(resend), seen(resend), now).isEmpty())
        // Duplicate rows of one event in a single pass still yield one notification.
        assertEquals(1, ImmediateResend.due(listOf(resend, resend), emptySet(), now).size)
    }

    @Test
    fun twoDistinctResendEventsGiveTwoDistinctNotifications() {
        val first = post(eventId = "evt-A")
        val second = post(eventId = "evt-B")
        assertEquals(listOf("evt-B"), ImmediateResend.due(listOf(second), seen(post(), first), now).map { it.repostEventId })
        assertNotEquals(ImmediateResend.notificationIdOf("evt-A"), ImmediateResend.notificationIdOf("evt-B"))
    }

    @Test
    fun aPlainEditIsNeverDeliveredImmediately() {
        val edited = post(revision = 4) // new revision, no event
        assertTrue(ImmediateResend.due(listOf(edited), seen(post()), now).isEmpty())
    }

    @Test
    fun revisionAndNotificationIdentityStaySeparate() {
        // Same event key whatever the revision: content identity never creates a delivery.
        assertEquals(post(eventId = "evt-A", revision = 3).dedupeKey, post(eventId = "evt-A", revision = 9).dedupeKey)
        assertEquals(DeliveryRecord.keyOf("p1", "evt-A"), post(eventId = "evt-A").dedupeKey)
    }

    @Test
    fun staleEventsFromALongOfflinePeriodAreLeftToTheRotation() {
        val old = post(eventId = "evt-old", createdAt = now - ImmediateResend.MAX_AGE_MS - 1)
        val unknownTime = post(eventId = "evt-x", createdAt = null)
        assertTrue(ImmediateResend.due(listOf(old, unknownTime), emptySet(), now).isEmpty())
    }

    @Test
    fun expiredPostsAreNotResent() {
        val expired = post(eventId = "evt-A").copy(expiresAtMs = now - 1)
        assertTrue(ImmediateResend.due(listOf(expired), emptySet(), now).isEmpty())
    }

    @Test
    fun resendNotificationIdsNeverReplaceTheRotationNotification() {
        listOf("evt-A", "evt-B", "", "763e167a-8054-4f37-865f-1440c1e734de").forEach {
            val id = ImmediateResend.notificationIdOf(it)
            assertTrue(id >= 0x40000000)
            assertNotEquals(1001, id)
        }
        assertEquals(ImmediateResend.notificationIdOf("evt-A"), ImmediateResend.notificationIdOf("evt-A"))
    }
}
