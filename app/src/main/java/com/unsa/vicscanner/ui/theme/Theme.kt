package com.unsa.vicscanner.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// Paleta sobria: azul de acento sobre grises azulados
val Sky = Color(0xFF93C5FD)
val Blue = Color(0xFF2563EB)

/** Fondo de lo que siempre es oscuro (cámara y fotos o páginas a pantalla completa) y velo de sus botones. */
val Night = Color(0xFF0A101D)
val Veil = Color(0x99000000)
private val Ink = Color(0xFF0F172A)

private val LightColors = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDFEAFE),
    onPrimaryContainer = Ink,
    secondary = Color(0xFF55637A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDFEAFE),
    onSecondaryContainer = Ink,
    background = Color(0xFFF8F9FB),
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFEDF0F5),
    onSurfaceVariant = Color(0xFF55637A),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8F9FB),
    surfaceContainer = Color(0xFFF4F6F9),
    surfaceContainerHigh = Color(0xFFEFF2F6),
    surfaceContainerHighest = Color(0xFFE7EBF1),
    outline = Color(0xFF7A879B),
    outlineVariant = Color(0xFFDDE3EC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0A101D),
    primaryContainer = Color(0xFF1B2C4D),
    onPrimaryContainer = Color(0xFFDCE8FC),
    secondary = Color(0xFF9AA8BD),
    onSecondary = Color(0xFF0A101D),
    secondaryContainer = Color(0xFF1B2C4D),
    onSecondaryContainer = Color(0xFFDCE8FC),
    background = Night,
    onBackground = Color(0xFFE8EDF5),
    surface = Color(0xFF121A2B),
    onSurface = Color(0xFFE8EDF5),
    surfaceVariant = Color(0xFF1C2639),
    onSurfaceVariant = Color(0xFF9FADC2),
    surfaceContainerLowest = Color(0xFF070C16),
    surfaceContainerLow = Color(0xFF0F1626),
    surfaceContainer = Color(0xFF121A2B),
    surfaceContainerHigh = Color(0xFF182236),
    surfaceContainerHighest = Color(0xFF202C42),
    outline = Color(0xFF6B7A92),
    outlineVariant = Color(0xFF26324A),
)

/** Letra sin separación extra y con interlineado proporcional: los textos pequeños quedan compactos. */
private val AppTypography = Typography().run {
    copy(
        bodyLarge = bodyLarge.copy(letterSpacing = 0.sp, lineHeight = 1.4.em),
        bodyMedium = bodyMedium.copy(letterSpacing = 0.sp, lineHeight = 1.4.em),
        // Los campos de texto pasan de bodyLarge a bodySmall: los dos deben usar la misma unidad o la app se cierra
        bodySmall = bodySmall.copy(letterSpacing = 0.sp, lineHeight = 1.4.em),
        labelMedium = labelMedium.copy(letterSpacing = 0.sp),
    )
}

/** Esquinas: campos y menús como los botones; ventanas emergentes como el panel de abajo. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(16.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun VicScannerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
