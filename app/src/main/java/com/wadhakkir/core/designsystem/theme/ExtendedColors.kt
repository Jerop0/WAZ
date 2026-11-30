package com.wadhakkir.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Semantic roles that Material 3's [androidx.compose.material3.ColorScheme] does
 * not cover (surface-secondary, accent, focus states, status colors). Feature
 * code reads these via `WaTheme.colors`. Never hardcode a hex in a screen.
 */
@Immutable
data class WaExtendedColors(
    val surfaceSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val accentContainer: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    val success: Color,
    val info: Color,
    val warning: Color,
    val error: Color,
    val focusActive: Color,
    val focusCompleted: Color,
)

val LocalWaExtendedColors = staticCompositionLocalOf {
    // Safe light defaults; real values are provided by WaDhakkirTheme.
    WaExtendedColors(
        surfaceSecondary = AtlanticPalette.IceBlue,
        accent = AtlanticPalette.Aqua,
        onAccent = Color.White,
        accentContainer = Color(0xFFD9F2EC),
        textPrimary = AtlanticPalette.TextPrimary,
        textSecondary = AtlanticPalette.TextSecondary,
        border = AtlanticPalette.Border,
        success = AtlanticPalette.Success,
        info = AtlanticPalette.Info,
        warning = AtlanticPalette.Warning,
        error = AtlanticPalette.Error,
        focusActive = AtlanticPalette.Aqua,
        focusCompleted = AtlanticPalette.AtlanticBlue,
    )
}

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
