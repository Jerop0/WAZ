package com.wadhakkir.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val LightScheme = lightColorScheme(
    primary = AtlanticPalette.AtlanticBlue,
    onPrimary = Color.White,
    primaryContainer = AtlanticPalette.IceBlue,
    onPrimaryContainer = AtlanticPalette.TextPrimary,
    secondary = AtlanticPalette.Aqua,
    onSecondary = Color.White,
    background = AtlanticPalette.White,
    onBackground = AtlanticPalette.TextPrimary,
    surface = AtlanticPalette.White,
    onSurface = AtlanticPalette.TextPrimary,
    surfaceVariant = AtlanticPalette.IceBlue,
    onSurfaceVariant = AtlanticPalette.TextSecondary,
    outline = AtlanticPalette.Border,
    error = AtlanticPalette.Error,
    onError = Color.White,
)

private val DarkScheme = darkColorScheme(
    primary = AtlanticPalette.DarkBlue,
    onPrimary = Color(0xFF07131F),
    primaryContainer = AtlanticPalette.DarkSurfaceSecondary,
    onPrimaryContainer = AtlanticPalette.DarkTextPrimary,
    secondary = AtlanticPalette.DarkAqua,
    onSecondary = Color(0xFF07131F),
    background = AtlanticPalette.DarkBackground,
    onBackground = AtlanticPalette.DarkTextPrimary,
    surface = AtlanticPalette.DarkSurface,
    onSurface = AtlanticPalette.DarkTextPrimary,
    surfaceVariant = AtlanticPalette.DarkSurfaceSecondary,
    onSurfaceVariant = AtlanticPalette.DarkTextSecondary,
    outline = AtlanticPalette.DarkBorder,
    error = Color(0xFFE88A96),
    onError = Color(0xFF07131F),
)

private val LightExtended = WaExtendedColors(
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

private val DarkExtended = WaExtendedColors(
    surfaceSecondary = AtlanticPalette.DarkSurfaceSecondary,
    accent = AtlanticPalette.DarkAqua,
    onAccent = Color(0xFF07131F),
    accentContainer = Color(0xFF123A33),
    textPrimary = AtlanticPalette.DarkTextPrimary,
    textSecondary = AtlanticPalette.DarkTextSecondary,
    border = AtlanticPalette.DarkBorder,
    // Dark-theme semantic colors are the designed, higher-luminance tints — preserved as-is
    // per owner directive (D3). The info tint is a complementary blue for the dark palette.
    success = Color(0xFF53C58E),
    info = Color(0xFF7AB1F5),
    warning = Color(0xFFE9B968),
    error = Color(0xFFE88A96),
    focusActive = AtlanticPalette.DarkAqua,
    focusCompleted = AtlanticPalette.DarkBlue,
)

/**
 * Root theme. Light is the default; dark is a designed scheme, not an inversion.
 * Dynamic color is intentionally disabled so the Atlantic Fresh identity is
 * consistent on every device.
 */
@Composable
fun WaDhakkirTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkScheme else LightScheme
    val extended = if (darkTheme) DarkExtended else LightExtended

    CompositionLocalProvider(
        LocalWaExtendedColors provides extended,
        LocalSpacing provides Spacing(),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WaTypography,
            shapes = WaShapes,
            content = content,
        )
    }
}
