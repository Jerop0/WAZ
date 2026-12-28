package com.wadhakkir.quran.v120

import com.wadhakkir.feature.quran.marks.MarkColour
import com.wadhakkir.feature.quran.marks.MarkKind
import com.wadhakkir.feature.quran.marks.MarkPlace
import com.wadhakkir.feature.quran.marks.MarksCopy
import com.wadhakkir.feature.quran.marks.QuranMarkEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MarksCopyTest {
    private val marks = listOf(
        QuranMarkEntity.of(MarkKind.BOOKMARK, MarkPlace.page(350), "وردي", MarkColour.BLUE, nowMs = 5),
        QuranMarkEntity.of(MarkKind.COLOUR, MarkPlace.word(24, 5, 2), colour = MarkColour.ROSE, nowMs = 6),
        QuranMarkEntity.of(MarkKind.NOTE, MarkPlace.surah(24), note = "سطر أول\nسطر ثانٍ", nowMs = 7),
        QuranMarkEntity.of(MarkKind.NOTE, MarkPlace.ayah(2, 255), note = "تعليق", nowMs = 8),
    )

    @Test
    fun aCopyComesBackWhole() = assertEquals(marks, MarksCopy.read(MarksCopy.write(marks, 9)))

    @Test
    fun anotherFileIsRefused() {
        for (other in listOf("", "hello", "{}", "[1]")) assertThrows(IllegalArgumentException::class.java) { MarksCopy.read(other) }
    }

    @Test
    fun onlyWhatIsNewerIsWritten() {
        val old = marks[3].copy(note = "أقدم", updatedAtMs = 1)
        val new = marks[2].copy(note = "أحدث", updatedAtMs = 20)
        assertEquals(listOf(new), MarksCopy.newer(marks, listOf(old, new)))
        assertEquals(marks, MarksCopy.newer(emptyList(), marks))
    }

    @Test
    fun aPlaceOutsideTheQuranIsLeftOut() =
        assertEquals(emptyList<QuranMarkEntity>(), MarksCopy.read(MarksCopy.write(listOf(QuranMarkEntity.of(MarkKind.NOTE, MarkPlace.page(605), note = "x", nowMs = 1)), 1)))
}
