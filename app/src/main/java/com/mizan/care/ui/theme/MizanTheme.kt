package com.mizan.care.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Shared semantic accents tuned for contrast in both Dark & Light modes
val MizanTealDark = Color(0xFF18C6B5)
val MizanTealSoftDark = Color(0xFF0E3B39)
val MizanTealLight = Color(0xFF0D9488)
val MizanTealSoftLight = Color(0xFFD9F3F0)

val MizanAmber = Color(0xFFE09112)
val MizanRed = Color(0xFFD94444)

private val MizanDarkColors = darkColorScheme(
    primary = MizanTealDark,
    onPrimary = Color(0xFF042220),
    primaryContainer = MizanTealSoftDark,
    onPrimaryContainer = MizanTealDark,
    secondary = Color(0xFFF5A623),
    background = Color(0xFF0A0E14),
    onBackground = Color(0xFFECF2F8),
    surface = Color(0xFF121923),
    onSurface = Color(0xFFECF2F8),
    surfaceVariant = Color(0xFF1A2433),
    onSurfaceVariant = Color(0xFF93A5B8),
    error = Color(0xFFEF5350),
    errorContainer = Color(0xFF3A1E20),
    onErrorContainer = Color(0xFFFFB4B4),
    outline = Color(0xFF263345)
)

private val MizanLightColors = lightColorScheme(
    primary = MizanTealLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = MizanTealSoftLight,
    onPrimaryContainer = Color(0xFF085C54),
    secondary = Color(0xFFB4690E),
    background = Color(0xFFF3F6FA),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE6ECF3),
    onSurfaceVariant = Color(0xFF526378),
    error = Color(0xFFC62828),
    errorContainer = Color(0xFFFDECEA),
    onErrorContainer = Color(0xFF8E1B1B),
    outline = Color(0xFFD1DBE6)
)

@Composable
fun MizanTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) MizanDarkColors else MizanLightColors,
        content = content
    )
}
