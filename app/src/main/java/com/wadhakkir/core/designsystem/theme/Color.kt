package com.wadhakkir.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * ATLANTIC FRESH — raw color palette.
 *
 * Do NOT reference these raw values directly in feature UI. Use the semantic
 * roles exposed via MaterialTheme.colorScheme / [WaExtendedColors] instead.
 * This keeps a single source of truth and lets the dark theme redefine roles
 * independently rather than naively inverting.
 *
 * Distribution target across the app surface: 60% white, 30% ice blue, 10% blue/aqua.
 */
internal object AtlanticPalette {
    // 60% — Pure White family
    val White = Color(0xFFFFFFFF)
    val Canvas = Color(0xFFF8FAFC)

    // 30% — Ice Blue family
    val IceBlue = Color(0xFFEAF1F7)

    // 10% — Atlantic Blue + Aqua
    val AtlanticBlue = Color(0xFF245B91)
    val AtlanticBlueDeep = Color(0xFF1B476E)
    val Aqua = Color(0xFF19A98F)
    val AquaDeep = Color(0xFF12806D)

    // Text / lines
    val TextPrimary = Color(0xFF14263D)
    val TextSecondary = Color(0xFF657386)
    val Border = Color(0xFFE1E7EF)

    // Status — WaZaker brand kit semantic colors (wazaker.tokens.json).
    val Success = Color(0xFF22C55E)
    val Info = Color(0xFF3B82F6)
    val Warning = Color(0xFFF59E0B)
    val Error = Color(0xFFEF4444)

    // --- Dark theme family (designed, not inverted) ---
    val DarkBackground = Color(0xFF0E1620)
    val DarkSurface = Color(0xFF162231)
    val DarkSurfaceSecondary = Color(0xFF1E2E40)
    val DarkBlue = Color(0xFF4C8ECB)
    val DarkAqua = Color(0xFF3FC9AC)
    val DarkTextPrimary = Color(0xFFE7EEF6)
    val DarkTextSecondary = Color(0xFF9DB0C4)
    val DarkBorder = Color(0xFF2B3B4F)
}
