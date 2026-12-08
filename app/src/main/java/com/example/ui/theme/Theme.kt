package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val FrameCraftDarkColorScheme =
  darkColorScheme(
    primary = StudioCoral,
    onPrimary = Color(0xFF140705),
    primaryContainer = Color(0xFF4A1D13),
    onPrimaryContainer = StudioCoralSoft,
    secondary = StudioCyan,
    onSecondary = Color(0xFF031A24),
    secondaryContainer = StudioCyanDark,
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = StudioViolet,
    onTertiary = Color(0xFF1A112E),
    tertiaryContainer = StudioVioletDark,
    onTertiaryContainer = Color(0xFFE9D5FF),
    background = StudioObsidian,
    onBackground = StudioTextPrimary,
    surface = StudioCharcoal,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioElevated,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = Color(0xFF0A0C0F),
    surfaceContainerLow = StudioCharcoal,
    surfaceContainer = StudioElevated,
    surfaceContainerHigh = StudioElevatedHigh,
    outline = StudioBorder,
    outlineVariant = Color(0xFF232936),
    error = StudioRed,
    onError = Color.White,
  )

val StudioShapes =
  Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun FrameCraftTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = FrameCraftDarkColorScheme,
    typography = StudioTypography,
    shapes = StudioShapes,
    content = content,
  )
}
