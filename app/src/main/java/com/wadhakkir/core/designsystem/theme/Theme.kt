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
    primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.soft, onPrimaryContainer = p.text, inversePrimary = p.accent,
    // Chosen chips, days and tonal buttons.
    secondary = p.accent, onSecondary = p.onAccent, secondaryContainer = p.soft, onSecondaryContainer = p.accent,
    tertiary = p.accent, onTertiary = p.onAccent, tertiaryContainer = p.soft, onTertiaryContainer = p.text,
    background = p.bg, onBackground = p.text, surface = p.card, onSurface = p.text,
    surfaceVariant = p.soft, onSurfaceVariant = p.text2, surfaceTint = p.card,
    inverseSurface = p.text, inverseOnSurface = p.bg,
    error = p.error, onError = p.bg, errorContainer = p.soft, onErrorContainer = p.error,
    outline = p.text2, outlineVariant = p.line, scrim = ScrimColor,
    surfaceBright = p.card, surfaceDim = p.bg, surfaceContainerLowest = p.card, surfaceContainerLow = p.card,
    surfaceContainer = p.card, surfaceContainerHigh = p.card, surfaceContainerHighest = p.soft,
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
