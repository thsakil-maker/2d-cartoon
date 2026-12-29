package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AnimaxDarkColorScheme = darkColorScheme(
    primary = CinemaAmber,
    onPrimary = InkOnAmber,
    primaryContainer = CinemaAmberDim,
    onPrimaryContainer = CinemaAmberBright,
    secondary = TelemetryCyan,
    onSecondary = InkOnCyan,
    secondaryContainer = TelemetryCyanDim,
    onSecondaryContainer = TelemetryCyan,
    tertiary = SignalEmerald,
    onTertiary = InkOnCyan,
    tertiaryContainer = SignalEmeraldDim,
    onTertiaryContainer = SignalEmerald,
    background = ObsidianCanvas,
    onBackground = InkPrimary,
    surface = StudioSurface,
    onSurface = InkPrimary,
    surfaceVariant = StudioPanel,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioPanel,
    surfaceContainerHigh = StudioPanelElevated,
    surfaceContainerHighest = StudioBorder,
    outline = StudioBorder,
    outlineVariant = StudioBorderSubtle,
    error = SignalCrimson,
    onError = InkPrimary,
    errorContainer = SignalCrimsonDim,
    onErrorContainer = SignalCrimson,
)

val AnimaxShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AnimaxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AnimaxDarkColorScheme,
        typography = AnimaxTypography,
        shapes = AnimaxShapes,
        content = content
    )
}
