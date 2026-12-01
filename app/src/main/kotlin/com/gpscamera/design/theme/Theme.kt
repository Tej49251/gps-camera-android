package com.gpscamera.design.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = GpsCameraColors.Primary,
    onPrimary = GpsCameraColors.OnPrimary,
    primaryContainer = GpsCameraColors.PrimaryContainer,
    onPrimaryContainer = GpsCameraColors.OnPrimaryContainer,
    secondary = GpsCameraColors.Secondary,
    onSecondary = GpsCameraColors.OnSecondary,
    background = GpsCameraColors.Background,
    onBackground = GpsCameraColors.TextPrimary,
    surface = GpsCameraColors.Surface,
    onSurface = GpsCameraColors.TextPrimary,
    surfaceVariant = GpsCameraColors.SurfaceVariant,
    onSurfaceVariant = GpsCameraColors.TextSecondary,
    surfaceContainer = GpsCameraColors.SurfaceElevated,
    outline = GpsCameraColors.BorderSubtle,
    error = GpsCameraColors.Error,
    errorContainer = GpsCameraColors.ErrorContainer,
    onErrorContainer = GpsCameraColors.OnErrorContainer
)

/** Dark-first Material 3 theme tuned for low GPU overdraw and clear viewfinder contrast. */
@Composable
fun GpsCameraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = GpsCameraTypography,
        content = content
    )
}
