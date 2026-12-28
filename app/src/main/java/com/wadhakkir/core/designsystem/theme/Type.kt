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

/**
 * All text of the app except ayat: WaZaker Naskh, made from the Madina mushaf font with a wider word space, and with the
 * numbers, punctuation and Latin letters of Scheherazade New. It has one weight and the app uses no other: importance is
 * shown with size, colour and space. Licences: assets/licenses.
 */
val WaUiFontFamily: FontFamily = FontFamily(Font(R.font.wazaker_naskh, FontWeight.Normal))

/** Ayat only: the Hafs font of the King Fahd Complex, unmodified, with the Complex's own text for it (QuranFile). */
val WaQuranFontFamily: FontFamily = FontFamily(Font(R.font.hafs_20, FontWeight.Normal))

/** Half of the extra height above and half below, and never cut at the first or last line, so no vowel mark is lost. */
private val EvenLines = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** [line] is the height of a line beside the size of its letters. It is not in sp, so it grows with the phone's text size. */
@Suppress("DEPRECATION")
private fun naskh(size: Int, line: Double, family: FontFamily = WaUiFontFamily) = TextStyle(
    fontFamily = family, fontWeight = FontWeight.Normal, fontSize = size.sp, lineHeight = line.em, letterSpacing = 0.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = EvenLines,
)

/** The sizes of design 1.1.0. Nothing is smaller than 16 sp. */
val WaTypography = Typography(
    displayLarge = naskh(72, 1.15),
    displayMedium = naskh(56, 1.15),
    displaySmall = naskh(50, 1.35),
    headlineLarge = naskh(36, 1.4),
    headlineMedium = naskh(34, 1.35),
    headlineSmall = naskh(29, 1.4),
    titleLarge = naskh(24, 1.6),
    titleMedium = naskh(21, 1.55),
    titleSmall = naskh(20, 1.55),
    bodyLarge = naskh(20, 1.55),
    bodyMedium = naskh(19, 1.55),
    bodySmall = naskh(18, 1.5),
    labelLarge = naskh(20, 1.5),
    labelMedium = naskh(18, 1.5),
    labelSmall = naskh(17, 1.5),
)

/** Long text with vowel marks: the lines are far enough apart for the marks above one and the tails of the other. */
val WaReadingStyle: TextStyle = naskh(22, 1.8)

/** A hadith or a dhikr that is alone on the page. */
val WaFocusReadingStyle: TextStyle = naskh(31, 1.8)

/** An ayah. */
val WaQuranReadingStyle: TextStyle = naskh(30, 1.95, WaQuranFontFamily)
