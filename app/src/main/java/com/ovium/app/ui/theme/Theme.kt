package com.ovium.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Tema claro verde y blanco, igual que la web. No usamos color dinámico (Android 12+)
// para que la app no tome los colores del fondo de pantalla del teléfono.
private val OviumColorScheme = lightColorScheme(
    primary = OviumPrimario,
    onPrimary = Color.White,
    primaryContainer = OviumPrimarioClaro,
    onPrimaryContainer = OviumPrimarioOscuro,
    inversePrimary = OviumPrimarioClaro,
    secondary = OviumPrimarioOscuro,
    onSecondary = Color.White,
    secondaryContainer = OviumPrimarioClaro,
    onSecondaryContainer = OviumPrimarioOscuro,
    tertiary = OviumPrimarioOscuro,
    onTertiary = Color.White,
    tertiaryContainer = OviumPrimarioClaro,
    onTertiaryContainer = OviumPrimarioOscuro,
    background = OviumFondo,
    onBackground = OviumTexto,
    surface = OviumSuperficie,
    onSurface = OviumTexto,
    surfaceVariant = OviumGris2,
    onSurfaceVariant = OviumSuave,
    surfaceTint = OviumPrimario,
    surfaceBright = OviumSuperficie,
    surfaceDim = OviumGris3,
    surfaceContainerLowest = OviumSuperficie,
    surfaceContainerLow = OviumSuperficie,
    surfaceContainer = OviumGris1,
    surfaceContainerHigh = OviumGris2,
    surfaceContainerHighest = OviumGris3,
    inverseSurface = OviumTexto,
    inverseOnSurface = OviumFondo,
    outline = OviumSuave,
    outlineVariant = OviumBorde,
    error = OviumError,
    onError = Color.White,
    errorContainer = OviumErrorClaro,
    onErrorContainer = OviumError,
    scrim = Color.Black
)

@Composable
fun OviumTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OviumColorScheme,
        typography = Typography,
        content = content
    )
}
