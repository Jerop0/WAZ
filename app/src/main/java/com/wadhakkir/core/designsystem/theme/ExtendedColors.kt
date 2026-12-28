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
    val surfaceSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    /** The edge of a control that can be tapped or filled. */
    val strong: Color,
    /** The prayer that is next, iftar, and «صحيح»; nothing else is yellow. */
    val next: Color,
    /** The drawn sun and crescent. */
    val sun: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    /** The number of an ayah, in the ring that the Hafs font draws. */
    val ring: Color,
    /** Text and icons over a full-screen picture. */
    val onScrim: Color,
)

internal fun extendedOf(p: WaPalette) = WaExtendedColors(
    surfaceSecondary = p.surface, accent = p.action, onAccent = p.onAction, textPrimary = p.text, textSecondary = p.text2,
    border = p.line, strong = p.strong, next = p.next, sun = p.sun,
    // What works has the action colour, and what needs the user has the colour of an error; an icon and words always go with it.
    success = p.action, warning = p.error, error = p.error, ring = p.ring, onScrim = OnScrimColor,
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
