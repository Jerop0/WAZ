package com.wadhakkir.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/** Every Material role that a component may read, so none of them falls back to Material's own violet. */
private fun ColorScheme.with(p: WaPalette): ColorScheme = copy(
    primary = p.action, onPrimary = p.onAction, primaryContainer = p.surface, onPrimaryContainer = p.text, inversePrimary = p.action,
    // Chosen chips and tonal buttons.
    secondary = p.action, onSecondary = p.onAction, secondaryContainer = p.action, onSecondaryContainer = p.onAction,
    tertiary = p.action, onTertiary = p.onAction, tertiaryContainer = p.surface, onTertiaryContainer = p.text,
    background = p.bg, onBackground = p.text, surface = p.bg, onSurface = p.text,
    surfaceVariant = p.surface, onSurfaceVariant = p.text2, surfaceTint = p.bg,
    inverseSurface = p.text, inverseOnSurface = p.bg,
    error = p.error, onError = p.bg, errorContainer = p.surface, onErrorContainer = p.error,
    outline = p.strong, outlineVariant = p.line, scrim = ScrimColor,
    surfaceBright = p.surface, surfaceDim = p.bg, surfaceContainerLowest = p.bg, surfaceContainerLow = p.surface,
    surfaceContainer = p.surface, surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface,
)

private val LightScheme = lightColorScheme().with(LightPalette)
private val DarkScheme = darkColorScheme().with(DarkPalette)
private val LightExtended = extendedOf(LightPalette)
private val DarkExtended = extendedOf(DarkPalette)

/** Root theme. Dynamic colour is off on purpose, so the app looks the same on every phone. */
@Composable
fun WaDhakkirTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalWaExtendedColors provides if (darkTheme) DarkExtended else LightExtended,
        LocalSpacing provides Spacing(),
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = WaTypography,
            shapes = WaShapes,
            content = content,
        )
    }
}
