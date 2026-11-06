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
val Night = Color(0xFF384959)

private val LightColors = lightColorScheme(
    primary = Sky,
    onPrimary = Night,
    primaryContainer = Mist,
    onPrimaryContainer = Night,
    secondary = Slate,
    onSecondary = Color.White,
    secondaryContainer = Mist,
    onSecondaryContainer = Night,
    background = Color(0xFFF3F7FB),
    onBackground = Color(0xFF1F2B36),
    surface = Color.White,
    onSurface = Color(0xFF1F2B36),
    surfaceVariant = Color(0xFFE6EDF4),
    onSurfaceVariant = Color(0xFF52697F),
    outline = Slate,
)

private val DarkColors = darkColorScheme(
    primary = Sky,
    onPrimary = Color(0xFF14202B),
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
