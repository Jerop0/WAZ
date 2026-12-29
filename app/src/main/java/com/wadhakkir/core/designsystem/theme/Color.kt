package com.wadhakkir.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * The colours the owner approved for 1.1.0 (look/colors.json), one set for the dark and one for the light theme. These raw
 * values are read only by the theme; a screen uses `WaTheme.colors` or `MaterialTheme.colorScheme` and never writes a colour.
 */
internal class WaPalette(
    val bg: Color,
    val card: Color,
    /** The edge of a card, the lines between rows, and the empty part of a progress line. */
    val line: Color,
    val text: Color,
    val text2: Color,
    /** Buttons, links, the chosen tab, progress. The only accent. */
    val accent: Color,
    val onAccent: Color,
    /** The small title of a card. */
    val label: Color,
    /** Only the drawn sun and moon. */
    val sun: Color,
    /** Behind an icon, a chosen chip and the chosen tab. */
    val soft: Color,
    /** The number of an ayah outside the Mushaf page, where it is gold. */
    val ring: Color,
    val error: Color,
)

internal val DarkPalette = WaPalette(
    bg = Color(0xFF0F171E), card = Color(0xFF172231), line = Color(0xFF2A3A4E), text = Color(0xFFEEF2F6), text2 = Color(0xFF9FB0C2),
    accent = Color(0xFF6AA9E9), onAccent = Color(0xFF0B1622), label = Color(0xFF4CC3A2), sun = Color(0xFFF2B544),
    soft = Color(0xFF1E3044), ring = Color(0xFF9FB0C2), error = Color(0xFFFF9B8A),
)

internal val LightPalette = WaPalette(
    bg = Color(0xFFF6F5F1), card = Color(0xFFFFFFFF), line = Color(0xFFE3E0D8), text = Color(0xFF1D2528), text2 = Color(0xFF5E686B),
    accent = Color(0xFF0E6B5E), onAccent = Color(0xFFFFFFFF), label = Color(0xFF0E6B5E), sun = Color(0xFFD9930B),
    soft = Color(0xFFE9EFEC), ring = Color(0xFF5E686B), error = Color(0xFFB3261E),
)

/** Behind a full-screen picture or video, in both themes. */
internal val ScrimColor = Color(0xFF000000)
internal val OnScrimColor = Color(0xFFFFFFFF)

/** Behind the mark of the logo, as on the launcher: white in both themes. */
val LogoPaper = Color(0xFFFFFFFF)
