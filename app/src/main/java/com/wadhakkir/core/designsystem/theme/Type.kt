package com.wadhakkir.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.wadhakkir.R

/** Titles, buttons, lists, settings, posts and explanations: IBM Plex Sans Arabic, regular and medium. Nothing is bolder. */
val WaUiFontFamily: FontFamily = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal), Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
)

/**
 * Hadith, adhkar and the name on a page of أسماء الله: WaZaker Naskh, made from the Madina mushaf font with a wider word
 * space, and with the numbers, punctuation and Latin letters of Scheherazade New. Licences: assets/licenses.
 */
val WaNaskhFontFamily: FontFamily = FontFamily(Font(R.font.wazaker_naskh, FontWeight.Normal))

/** Ayat only: the Hafs font of the King Fahd Complex, unmodified, with the Complex's own text for it (QuranFile). */
val WaQuranFontFamily: FontFamily = FontFamily(Font(R.font.hafs_20, FontWeight.Normal))

/** Half of the extra height above and half below, and never cut at the first or last line, so no vowel mark is lost. */
private val EvenLines = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** [line] is the height of a line beside the size of its letters. It is not in sp, so it grows with the phone's text size. */
@Suppress("DEPRECATION")
private fun text(size: Double, line: Double, family: FontFamily = WaUiFontFamily, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = line.em, letterSpacing = 0.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = EvenLines,
)

private fun title(size: Double, line: Double) = text(size, line, weight = FontWeight.Medium)

/** The sizes of the approved pictures. Nothing is under 14 sp and nothing above weight 500. */
val WaTypography = Typography(
    // The number in the ring; the days until Ramadan; the next prayer.
    displayLarge = title(48.2, 1.25),
    displayMedium = title(39.6, 1.4),
    displaySmall = title(34.4, 1.45),
    // The title of a tab.
    headlineLarge = title(24.1, 1.35),
    headlineMedium = title(24.1, 1.35),
    // The title of any other page, and of a post.
    headlineSmall = title(20.6, 1.4),
    titleLarge = title(18.9, 1.45),
    titleMedium = title(17.2, 1.4),
    // The small title of a card.
    titleSmall = text(14.6, 1.5),
    bodyLarge = text(16.3, 1.5),
    bodyMedium = text(15.5, 1.55),
    bodySmall = text(14.6, 1.6),
    labelLarge = title(15.5, 1.4),
    labelMedium = text(14.6, 1.5),
    labelSmall = text(14.0, 1.5),
)

/** Posts, meanings and explanations. */
val WaReadingStyle: TextStyle = text(16.3, 1.8)

/** A hadith or a dhikr. */
val WaNaskhStyle: TextStyle = text(24.0, 1.8, WaNaskhFontFamily)

/** The virtue of a dhikr, and a hadith in a list. */
val WaNaskhSmallStyle: TextStyle = text(20.0, 1.75, WaNaskhFontFamily)

/** A hadith that is alone on its page. */
val WaNaskhFocusStyle: TextStyle = text(28.0, 1.85, WaNaskhFontFamily)

/** The dhikr that is being counted. */
val WaDhikrStyle: TextStyle = text(34.0, 1.7, WaNaskhFontFamily)

/** One of the names of Allah on its page. */
val WaNameStyle: TextStyle = text(54.0, 1.55, WaNaskhFontFamily)

/** An ayah. */
val WaQuranReadingStyle: TextStyle = text(24.0, 1.9, WaQuranFontFamily)
