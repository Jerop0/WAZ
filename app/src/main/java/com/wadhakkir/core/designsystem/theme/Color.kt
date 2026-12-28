package com.wadhakkir.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * The colours of version 1.1.0, one set for the dark and one for the light theme (docs/DESIGN_SYSTEM.md). These raw values
 * are read only by the theme; a screen uses `WaTheme.colors` or `MaterialTheme.colorScheme` and never writes a colour.
 */
internal class WaPalette(
    val bg: Color,
    val surface: Color,
    /** Thin lines between rows, and the empty part of a progress line. */
    val line: Color,
    /** The edge of a control: a text field, an empty check box, a switch that is off. */
    val strong: Color,
    val text: Color,
    val text2: Color,
    val action: Color,
    val onAction: Color,
    /** Only for the prayer that is next, for iftar, and for «صحيح». */
    val next: Color,
    /** Only for the drawn sun and crescent. */
    val sun: Color,
    val error: Color,
    /** The ring and the digits of an ayah number. */
    val ring: Color,
)

internal val DarkPalette = WaPalette(
    bg = Color(0xFF0B1A22), surface = Color(0xFF12262F), line = Color(0xFF1E3540), strong = Color(0xFF6D8B96),
    text = Color(0xFFE9F1F2), text2 = Color(0xFFA9BEC4), action = Color(0xFF7FD1C1), onAction = Color(0xFF06222C),
    next = Color(0xFFFFC96B), sun = Color(0xFFFFC145), error = Color(0xFFFF9B8A), ring = Color(0xFFD6B25E),
)

internal val LightPalette = WaPalette(
    bg = Color(0xFFFBFCFA), surface = Color(0xFFEFF5F3), line = Color(0xFFDAE5E2), strong = Color(0xFF6B858C),
    text = Color(0xFF0B2A36), text2 = Color(0xFF48636D), action = Color(0xFF0F6F64), onAction = Color(0xFFFFFFFF),
    next = Color(0xFF8A5A00), sun = Color(0xFFF2A900), error = Color(0xFFB3261E), ring = Color(0xFFB08A3C),
)

/** Behind a full-screen picture or video, in both themes. */
internal val ScrimColor = Color(0xFF000000)
internal val OnScrimColor = Color(0xFFFFFFFF)
