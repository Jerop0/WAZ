package com.wadhakkir.reminder

import com.wadhakkir.feature.reminder.domain.NotificationCandidate
import com.wadhakkir.feature.reminder.domain.NotificationContentSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationContentSelectorTest {
    private fun c(ref: String, type: String, topic: String? = null) =
        NotificationCandidate(ref, type, topic, title = ref, body = ref)

    @Test fun `empty pool yields null`() {
        assertNull(NotificationContentSelector.next(emptyList(), emptyList()))
    }

    @Test fun `avoids recently shown refs`() {
        val pool = listOf(c("A", "POST"), c("B", "HADITH"), c("C", "AYAH"))
        val pick = NotificationContentSelector.next(pool, recentRefs = listOf("A", "B"))
        assertEquals("C", pick?.ref)
    }

    @Test fun `prefers a different type than last`() {
        val pool = listOf(c("A", "POST"), c("B", "HADITH"))
        val pick = NotificationContentSelector.next(pool, recentRefs = emptyList(), lastType = "POST")
        assertEquals("HADITH", pick?.type)
    }

    @Test fun `falls back gracefully when all shown recently`() {
        val pool = listOf(c("A", "POST"), c("B", "HADITH"))
        val pick = NotificationContentSelector.next(pool, recentRefs = listOf("A", "B"))
        assertNotNull(pick)
        assertEquals("B", pick?.ref) // only the very last ("A") is blocked
    }

    @Test fun `history records most-recent-first and dedupes`() {
        var h = emptyList<String>()
        h = NotificationContentSelector.recordShown(h, "A")
        h = NotificationContentSelector.recordShown(h, "B")
        h = NotificationContentSelector.recordShown(h, "A")
        assertEquals(listOf("A", "B"), h)
        assertTrue(h.size == 2)
    }
}
