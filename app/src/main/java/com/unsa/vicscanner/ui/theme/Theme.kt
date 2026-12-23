package com.unsa.vicscanner.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Paleta "Stormy morning"
val Slate = Color(0xFF6A89A7)
val Mist = Color(0xFFBDDDFC)
val Sky = Color(0xFF88BDF2)
val Night = Color(0xFF2B3E50)
val Blue = Color(0xFF1976D2)
val Ink = Color(0xFF1B2A3A)

private val LightColors = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = Mist,
    onPrimaryContainer = Ink,
    secondary = Slate,
    onSecondary = Color.White,
    secondaryContainer = Mist,
    onSecondaryContainer = Ink,
    background = Color.White,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFEBEEF2),
    onSurfaceVariant = Color(0xFF55687B),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F9FB),
    surfaceContainer = Color(0xFFF3F6F9),
    surfaceContainerHigh = Color(0xFFEDF1F5),
    surfaceContainerHighest = Color(0xFFE6EBF0),
    outline = Slate,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF64B5F6),
    onPrimary = Color(0xFF0D1B2A),
    primaryContainer = Night,
    onPrimaryContainer = Mist,
    secondary = Slate,
    onSecondary = Color.White,
    secondaryContainer = Night,
    onSecondaryContainer = Mist,
    background = Color(0xFF151D26),
    onBackground = Color(0xFFE6EDF4),
    surface = Color(0xFF1E2833),
    onSurface = Color(0xFFE6EDF4),
    surfaceVariant = Color(0xFF2A3947),
    onSurfaceVariant = Color(0xFFA9BACB),
    surfaceContainerLowest = Color(0xFF111820),
    surfaceContainerLow = Color(0xFF1A232D),
    surfaceContainer = Color(0xFF1E2833),
    surfaceContainerHigh = Color(0xFF26323F),
    surfaceContainerHighest = Color(0xFF2F3D4B),
    outline = Slate,
)

@Composable
fun VicScannerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
