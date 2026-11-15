package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val CameraDarkColorScheme =
  darkColorScheme(
    primary = FocusAmber,
    onPrimary = CameraBlack,
    secondary = ShutterWhite,
    onSecondary = CameraBlack,
    tertiary = NightMoonBlue,
    background = CameraBlack,
    onBackground = TextPrimary,
    surface = CameraSurface,
    onSurface = TextPrimary,
    surfaceVariant = CameraSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = CameraOutline,
    error = ErrorCrimson,
    onError = CameraBlack,
  )

@Composable
fun CameraMinimalTheme(content: @Composable () -> Unit) {
  // Camera viewfinders are always rendered in true dark mode for accurate color/exposure framing
  MaterialTheme(colorScheme = CameraDarkColorScheme, typography = Typography, content = content)
}
