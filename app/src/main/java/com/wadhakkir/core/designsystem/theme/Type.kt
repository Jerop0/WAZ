package com.wadhakkir.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.wadhakkir.R

/**
 * Typography — IBM Plex Sans Arabic (SIL Open Font License 1.1; license shipped in
 * assets/licenses/IBMPlexSansArabic-OFL.txt). Every text style routes through
 * [WaUiFontFamily], so screens never pick fonts themselves.
 *
 * Quranic text must NOT use this UI font; it uses [WaQuranFontFamily] in the Quran reader.
 */
val WaUiFontFamily: FontFamily = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold),
)

/**
 * Quran typeface: Amiri Quran (SIL Open Font License 1.1; license in assets/licenses/AmiriQuran-OFL.txt).
 * It carries the Uthmani glyph set of the bundled Hafs text. Used ONLY for Quran text in the reader.
 */
val WaQuranFontFamily: FontFamily = FontFamily(
    Font(R.font.amiri_quran_regular, FontWeight.Normal),
)

/**
 * Quran reading style. Generous line height plus the font's own padding so the high Uthmani marks
 * (shadda + vowel, small alef, sajda/waqf signs) are never clipped on the first or last line.
 */
@Suppress("DEPRECATION")
val WaQuranReadingStyle: TextStyle = TextStyle(
    fontFamily = WaQuranFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 26.sp,
    lineHeight = 54.sp,
    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = true),
)

/**
 * Latin brand typography — Inter (SIL OFL 1.1; license at assets/licenses/Inter-OFL.txt).
 * Used specifically for the Latin WaZaker wordmark, tagline and any English brand surface.
 * Arabic UI text continues to use [WaUiFontFamily]; this is not a global font swap.
 */
val WaLatinFontFamily: FontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** Brand wordmark style used on splash / onboarding / about screens for the Latin "WaZaker". */
val WaLatinWordmark: TextStyle = TextStyle(
    fontFamily = WaLatinFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 28.sp,
    lineHeight = 34.sp,
    letterSpacing = 2.sp,
)

/** Brand tagline style for the Latin "Remember your purpose, and protect your time." */
val WaLatinTagline: TextStyle = TextStyle(
    fontFamily = WaLatinFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.4.sp,
)

val WaTypography = Typography(
    displayLarge = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 52.sp),
    headlineLarge = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 30.sp),
    titleMedium = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 26.sp),
    titleSmall = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 22.sp),
    labelSmall = TextStyle(fontFamily = WaUiFontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 22.sp),
)

val WaReadingStyle = TextStyle(
    fontFamily = WaUiFontFamily, fontWeight = FontWeight.Normal,
    fontSize = 21.sp, lineHeight = 38.sp,
)
