package com.raycut.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0D0F14)
val SurfaceDark = Color(0xFF161A22)
val SurfaceElevated = Color(0xFF1F2532)
val AccentCyan = Color(0xFF00D8FF)
val AccentViolet = Color(0xFF7C4DFF)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)
val StatusGreen = Color(0xFF22C55E)
val StatusAmber = Color(0xFFF59E0B)
val StatusRed = Color(0xFFEF4444)

private val RayCutColorScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = Color(0xFF00141A),
    secondary = AccentViolet,
    onSecondary = Color.White,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    error = StatusRed,
    onError = Color.White
)

@Composable
fun RayCutTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RayCutColorScheme,
        content = content
    )
}
