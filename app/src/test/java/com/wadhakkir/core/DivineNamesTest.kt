package com.wadhakkir.core

import com.wadhakkir.core.notifications.DivineNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DivineNamesTest {
    @Test fun livelihoodPostsKeepTheirBodyAndReference() {
        val body = "نص المنشور"
        val expanded = DivineNames.append(body, "الرِّزْقُ بيد الله", 1L)
        assertTrue(expanded.startsWith(body + "\n\n"))
        assertTrue(expanded.contains("الرزّاق"))
        assertTrue(expanded.contains("الذاريات ٥٨"))
    }

    @Test fun meaningIsSeparateAndRotatesAcrossSlots() {
        assertEquals(8, (0L..7L).map { DivineNames.line("الصلاة", it) }.toSet().size)
        assertTrue(DivineNames.line("استغفر الله", 0L).contains("الغفور"))
        assertTrue(DivineNames.line("دُعَاء", -1L).contains("القريب"))
        assertTrue(DivineNames.line("جدّد نيّتك", 2L).contains("العليم"))
    }
}
