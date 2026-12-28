package com.wadhakkir.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The app's semantic colours. Screens read them as `WaTheme.colors`; a hex value never stands in a screen. */
@Immutable
data class WaExtendedColors(
    /** Behind the cards. */
    val page: Color,
    val card: Color,
    /** Behind an icon, a chosen chip and the chosen tab. */
    val soft: Color,
    val accent: Color,
    val onAccent: Color,
    /** The small title of a card. */
    val label: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    /** The edge of a control that can be tapped or filled. */
    val strong: Color,
    /** Only the drawn sun and moon. */
    val sun: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    /** The number of an ayah, in the ring that the Hafs font draws. In the Mushaf page it is gold. */
    val ring: Color,
    /** Text and icons over a full-screen picture. */
    val onScrim: Color,
)

internal fun extendedOf(p: WaPalette) = WaExtendedColors(
    page = p.bg, card = p.card, soft = p.soft, accent = p.accent, onAccent = p.onAccent, label = p.label, textPrimary = p.text, textSecondary = p.text2,
    border = p.line, strong = p.text2, sun = p.sun,
    // What works has the accent, and what needs the user has the colour of an error; an icon and words always go with it.
    success = p.accent, warning = p.error, error = p.error, ring = p.ring, onScrim = OnScrimColor,
)

val LocalWaExtendedColors = staticCompositionLocalOf { extendedOf(LightPalette) }

/** Convenience accessor, e.g. `WaTheme.colors.accent`, `WaTheme.spacing.md`. */
object WaTheme {
    val colors: WaExtendedColors
        @Composable @ReadOnlyComposable
        get() = LocalWaExtendedColors.current
    val spacing: Spacing
        @Composable @ReadOnlyComposable
        get() = LocalSpacing.current
    val material
        @Composable @ReadOnlyComposable
        get() = MaterialTheme
}
