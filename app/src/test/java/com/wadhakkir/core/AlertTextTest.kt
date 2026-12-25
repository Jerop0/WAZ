package com.wadhakkir.core

import com.wadhakkir.core.notifications.AlertRoom
import com.wadhakkir.core.notifications.AlertText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a notification can show: whole lines only, never half a sentence. */
class AlertTextTest {
    private fun line(letters: Int) = "ك".repeat(letters)

    @Test
    fun aTextTakesWholeLines() {
        val text = listOf(line(90), line(40), line(130), line(20)).joinToString("\n") // 2 + 1 + 3 + 1 lines
        assertEquals(7, AlertText.linesOf(text, 46))
        assertEquals(1, AlertText.linesOf(line(46), 46))
        assertEquals(2, AlertText.linesOf(line(47), 46))
    }

    @Test
    fun largerTextLeavesLessRoomAndSmallerTextNoMore() {
        val room = AlertRoom.MODERN
        assertEquals(room, room.forFontScale(0.85f))
        val large = room.forFontScale(1.3f)
        assertTrue(large.lines < room.lines && large.letters < room.letters)
        assertTrue(AlertRoom.of(30, 1f).lines < AlertRoom.of(31, 1f).lines)
    }

    @Test
    fun vowelMarksDoNotCountAsLetters() {
        assertEquals(AlertText.linesOf("ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ", 21), AlertText.linesOf("الحمد لله رب العالمين", 21))
    }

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
