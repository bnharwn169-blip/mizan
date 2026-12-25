package com.mizan.care.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val MizanBg = Color(0xFF0A0E14)
val MizanSurface = Color(0xFF121923)
val MizanSurfaceAlt = Color(0xFF182230)
val MizanTeal = Color(0xFF18C6B5)
val MizanTealSoft = Color(0xFF0E3B39)
val MizanAmber = Color(0xFFF5A623)
val MizanRed = Color(0xFFEF5350)
val MizanText = Color(0xFFECF2F8)
val MizanMuted = Color(0xFF8FA1B3)

private val MizanDarkColors = darkColorScheme(
    primary = MizanTeal,
    onPrimary = Color(0xFF042220),
    secondary = MizanAmber,
    background = MizanBg,
    onBackground = MizanText,
    surface = MizanSurface,
    onSurface = MizanText,
    surfaceVariant = MizanSurfaceAlt,
    onSurfaceVariant = MizanMuted,
    error = MizanRed
)

@Composable
fun MizanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MizanDarkColors,
        content = content
    )
}
