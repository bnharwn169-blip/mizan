package com.yazan.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.yazan.core.config.YazanThemeMode

/**
 * Exact calm minimalist color tokens matching approved yazan_ui_v2.html.
 */
object YazanColors {
    // Dark palette
    val DarkBg = Color(0xFF0D0F12)
    val DarkSurface = Color(0xFF161A20)
    val DarkSurfaceVariant = Color(0xFF1E232B)
    val DarkText = Color(0xFFF3F4F6)
    val DarkMuted = Color(0xFF8B93A1)
    val DarkAccent = Color(0xFF38BDF8)
    val DarkOk = Color(0xFF34D399)
    val DarkWarn = Color(0xFFF59E0B)
    val DarkDanger = Color(0xFFF87171)

    // Light palette
    val LightBg = Color(0xFFF6F7F9)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFECEFF3)
    val LightText = Color(0xFF111827)
    val LightMuted = Color(0xFF6B7280)
    val LightAccent = Color(0xFF0284C7)
    val LightOk = Color(0xFF059669)
    val LightWarn = Color(0xFFD97706)
    val LightDanger = Color(0xFFDC2626)
}

private val YazanDarkScheme = darkColorScheme(
    primary = YazanColors.DarkAccent,
    onPrimary = Color(0xFF06121A),
    secondary = YazanColors.DarkOk,
    background = YazanColors.DarkBg,
    onBackground = YazanColors.DarkText,
    surface = YazanColors.DarkSurface,
    onSurface = YazanColors.DarkText,
    surfaceVariant = YazanColors.DarkSurfaceVariant,
    onSurfaceVariant = YazanColors.DarkMuted,
    error = YazanColors.DarkDanger,
    tertiary = YazanColors.DarkWarn,
)

private val YazanLightScheme = lightColorScheme(
    primary = YazanColors.LightAccent,
    onPrimary = Color.White,
    secondary = YazanColors.LightOk,
    background = YazanColors.LightBg,
    onBackground = YazanColors.LightText,
    surface = YazanColors.LightSurface,
    onSurface = YazanColors.LightText,
    surfaceVariant = YazanColors.LightSurfaceVariant,
    onSurfaceVariant = YazanColors.LightMuted,
    error = YazanColors.LightDanger,
    tertiary = YazanColors.LightWarn,
)

@Composable
fun YazanTheme(
    mode: YazanThemeMode = YazanThemeMode.DARK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val isDark = when (mode) {
        YazanThemeMode.DARK -> true
        YazanThemeMode.LIGHT -> false
        YazanThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> YazanDarkScheme
        else -> YazanLightScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        content = content,
    )
}
