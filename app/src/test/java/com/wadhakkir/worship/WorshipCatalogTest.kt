package com.wadhakkir.worship

import com.wadhakkir.feature.worship.data.WorshipCatalog
import com.wadhakkir.feature.hadith.domain.HadithLibrary
import org.junit.Assert.*
import org.junit.Test

class WorshipCatalogTest {
    private val id = "00000000-0000-4000-8000-000000000010"
    private val empty = """{"schema":1,"names":[],"intentions":[],"slots":[],"hadith":[]}"""

    @Test fun validEmptyIsDifferentFromCorruptOrUnknownSchema() {
        assertTrue(WorshipCatalog.parse(empty).hadith.isEmpty())
        assertTrue(runCatching { WorshipCatalog.parse("{}") }.isFailure)
        assertTrue(runCatching { WorshipCatalog.parse(empty.replace("1", "2")) }.isFailure)
    }

    @Test fun publishedGradeIsNotEvidenceAndMappingsAreExplicit() {
        val remote = WorshipCatalog.parse("""
            {"schema":1,
             "names":[{"label":"example","detail":"meaning","reference":"reference","context":"daily","posts":["$id"]}],
             "intentions":[{"label":"work","detail":"sample","context":"work","posts":[]}],
             "slots":[{"label":"evening","context":"21:00","posts":["$id"]}],
             "hadith":[{"hadithId":"$id","text":"example","collection":"test","grade":"claimed"}]}
        """)
        assertEquals("claimed", HadithLibrary.gradeOf(remote.hadith.single())) // the words of the row, never «صحيح» of the app
        assertEquals(listOf(id), remote.postPool("21:00"))
        assertNull(remote.name("other", 0))
        assertEquals("meaning", remote.name(id, 0)?.detail)
        assertEquals("sample", remote.intention(setOf("work"), 0))
        assertNull(remote.intention(setOf("prayer"), 0))
    }

    @Test fun oneFixedOrRotatingWithoutRepeats() {
        assertNull(WorshipCatalog.dailyPick(emptyList(), 1))
        assertEquals(id, WorshipCatalog.dailyPick(listOf(id), 2))
        val items = listOf("a", "b", "c", "c")
        val picks = (1L..3L).map { WorshipCatalog.dailyPick(items, it) }
        assertEquals(items.toSet(), picks.toSet())
        assertEquals(picks.first(), WorshipCatalog.dailyPick(items.reversed(), 4))
    }
}
