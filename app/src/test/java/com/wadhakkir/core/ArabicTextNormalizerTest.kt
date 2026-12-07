package com.wadhakkir.core

import com.wadhakkir.core.text.ArabicTextNormalizer
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArabicTextNormalizerTest {
    private fun n(s: String) = ArabicTextNormalizer.normalize(s)

    @Test
    fun brVariantsBecomeLineBreaks() {
        assertEquals("أ\nب\nج\nد", n("أ<br>ب<br/>ج<BR />د"))
        assertEquals("أ\nب", n("أ< br >ب"))
    }

    @Test
    fun paragraphsBecomeOneBlankLine() {
        assertEquals("الأول\n\nالثاني", n("<p>الأول</p><p>الثاني</p>"))
        assertEquals("أ\n\nب", n("أ\n\n\n\n\nب"))
    }

    @Test
    fun entitiesAreDecodedAndOtherTagsRemoved() {
        assertEquals("قال: «إنما الأعمال بالنيات»", n("قال:&nbsp;&laquo;إنما <b>الأعمال</b> بالنيات&raquo;"))
        assertEquals("A & B", n("A &amp; B"))
        assertEquals("é", n("&#233;"))
        assertEquals("é", n("&#xE9;"))
        assertEquals("&unknown;", n("&unknown;"))
    }

    @Test
    fun aLiteralLessThanSignIsNotMistakenForATag() {
        assertEquals("أ < ب > ج", n("أ < ب > ج"))
        assertEquals("3 < 5", n("3 < 5"))
    }

    @Test
    fun lineEndingsControlCharactersAndSpacesAreTidied() {
        assertEquals("أ\nب\nج", n("أ\r\nب\rج"))
        assertEquals("أب", n("أ\u0000﻿ب"))
        assertEquals("كلمة كلمة", n("  كلمة \t  كلمة  "))
    }

    @Test
    fun arabicMarksAndBidiControlsAreKept() {
        val quranic = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ ۝ صَلَّى اللهُ عَلَيْهِ وَسَلَّمَ"
        assertEquals(quranic, n(quranic))
        val withMarks = "‏نص‌‍، ؛ ؟"
        assertEquals(withMarks, n(withMarks))
    }

    @Test
    fun isIdempotentIncludingEncodedMarkup() {
        val samples = listOf("أ<br>ب", "&lt;br&gt;نص", "<p>أ</p>\r\n<p>ب</p>", "عادي", "&amp;lt;b&amp;gt;x")
        for (s in samples) assertEquals(s, n(n(s)), n(s))
        assertFalse(n("&lt;br&gt;نص").contains("<"))
    }

    @Test
    fun everyBundledHadithLosesItsMarkupAndKeepsEveryLetterAndHaraka() {
        val file = listOf("src/main/assets/hadith/hadith.json", "app/src/main/assets/hadith/hadith.json").map(::File).first { it.isFile }
        val arr = JSONArray(file.readText())
        var hadMarkup = 0
        for (i in 0 until arr.length()) {
            val raw = arr.getJSONObject(i).getString("textAr")
            val clean = n(raw)
            if (raw.contains("<br", ignoreCase = true)) hadMarkup++
            assertFalse("tag left in hadith $i", Regex("<[/!]?[A-Za-z][^<>]*>").containsMatchIn(clean))
            assertFalse("entity left in hadith $i", Regex("&[a-zA-Z#0-9]+;").containsMatchIn(clean))
            // Only markup and whitespace may change: all other characters stay, in order.
            val expected = raw.replace(Regex("(?i)<\\s*br\\s*/?\\s*>"), "").filterNot { it.isWhitespace() }
            assertEquals("wording changed in hadith $i", expected, clean.filterNot { it.isWhitespace() })
            assertEquals(clean, n(clean))
        }
        assertTrue("the asset is known to contain <br>", hadMarkup > 0)
    }
}
