package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val RoboCarDarkColorScheme =
  darkColorScheme(
    primary = HudCyan,
    onPrimary = HudObsidian,
    primaryContainer = HudCyanContainer,
    onPrimaryContainer = HudCyan,
    secondary = HudAmber,
    onSecondary = HudObsidian,
    secondaryContainer = HudAmberContainer,
    onSecondaryContainer = HudAmber,
    tertiary = HudGreen,
    onTertiary = HudObsidian,
    tertiaryContainer = HudGreenContainer,
    onTertiaryContainer = HudGreen,
    error = HudRed,
    onError = HudTextPrimary,
    errorContainer = HudRedContainer,
    onErrorContainer = HudRed,
    background = HudObsidian,
    onBackground = HudTextPrimary,
    surface = HudSurface,
    onSurface = HudTextPrimary,
    surfaceVariant = HudSurfaceElevated,
    onSurfaceVariant = HudTextMuted,
    outline = HudOutline,
  )

@Composable
fun RoboCarHudTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = RoboCarDarkColorScheme,
    typography = AppTypography,
    content = content,
  )
}
