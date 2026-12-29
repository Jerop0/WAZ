package com.wadhakkir.core

import com.wadhakkir.core.notifications.AlertText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The opening of a post in the lists of the app: whole sentences, and never half an ayah. */
class AlertTextTest {
    private fun line(letters: Int) = "ك".repeat(letters)

    @Test
    fun aSummaryEndsAtASentence() {
        val post = "كل نفس ذائقة الموت. ومحدش يعرف عمره هينتهي إمتى! " + line(200) + "."
        assertEquals("كل نفس ذائقة الموت. ومحدش يعرف عمره هينتهي إمتى!", AlertText.summary(post, 160))
        assertEquals("نص قصير بلا نقطة", AlertText.summary("  نص قصير\n بلا نقطة ", 160))
    }

    @Test
    fun anAyahIsNeverCutInTheMiddle() {
        val post = "قال الله تعالى: ﴿" + "كلمة ".repeat(60) + "﴾"
        val short = AlertText.summary(post, 80)
        assertEquals("قال الله تعالى…", short)
        assertFalse(short.contains('﴿'))
        assertTrue(AlertText.summary("كلمة ".repeat(60), 80).endsWith("كلمة…"))
    }
}
