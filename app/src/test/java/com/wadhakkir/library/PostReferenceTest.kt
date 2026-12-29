package com.wadhakkir.feature.library.ui

import com.wadhakkir.core.time.WaDates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostReferenceTest {
    @Test
    fun aReferenceThatTheTextGivesIsNotWrittenAgain() {
        val body = "قال الله تعالى:\n﴿كُلُّ نَفْسٍ ذَائِقَةُ الْمَوْتِ﴾ [آل عمران: 185].\nتذكّر."
        assertTrue(saysReference(body, "آل عمران: ١٨٥"))
        assertTrue(saysReference(body, "سورة آل عمران، الآية 185"))
        assertFalse(saysReference(body, "آل عمران: ١٨"))
        assertFalse(saysReference(body, "البقرة: ١٨٥"))
        assertFalse(saysReference(null, "البقرة: ١٨٥"))
        assertFalse(saysReference(body, null))
    }

    @Test
    fun nothingDoneYetIsSaidInWords() {
        assertEquals("لم تبدأ بعد", WaDates.progress(0, 13))
        assertEquals("٨ من ٢١", WaDates.progress(8, 21))
    }
}
