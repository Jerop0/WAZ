package com.wadhakkir

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wadhakkir.core.designsystem.component.withAyat
import com.wadhakkir.core.designsystem.theme.WaQuranFontFamily
import com.wadhakkir.feature.quran.data.QuranFile
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A fresh start: a post may be on the screen before the Quran file is read. The ayah then waits; it never shows in another font. */
@RunWith(AndroidJUnit4::class)
class AyahWaitsForItsFontTest {
    private val post = "قال الله تعالى: ﴿كُلُّ نَفْسٍ ذَائِقَةُ الْمَوْتِ﴾ [آل عمران: 185]."

    /** What covers the first letter of the ayah. */
    private fun styles(text: AnnotatedString) = (text.text.indexOf('\uFD3F') + 1).let { at -> text.spanStyles.filter { at >= it.start && at < it.end }.map { it.item } }

    @Test
    fun beforeTheFileIsReadThePlaceOfTheAyahIsEmpty() {
        val shown = withAyat(post, null, Color.Red)
        assertTrue("${styles(shown)}", styles(shown).any { it.color == Color.Transparent })
        assertTrue("the words around it are there", shown.text.startsWith("قال الله تعالى"))
    }

    @Test
    fun afterwardsItIsInTheFontOfTheMushaf() = runTest {
        val shown = withAyat(post, QuranFile.quotes(ApplicationProvider.getApplicationContext<Context>()), Color.Red)
        assertTrue(styles(shown).any { it.fontFamily == WaQuranFontFamily })
        assertEquals(0, shown.spanStyles.count { it.item.color == Color.Transparent })
    }

    /** The app reads the file by itself when it starts, before any page asks for it. */
    @Test
    fun theAppReadsTheFileWhenItStarts() {
        val end = System.currentTimeMillis() + 20_000
        while (QuranFile.quotes == null && System.currentTimeMillis() < end) Thread.sleep(100)
        assertTrue(QuranFile.quotes != null)
    }
}
