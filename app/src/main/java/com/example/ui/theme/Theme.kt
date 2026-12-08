package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.model.AppThemeMode
import com.example.model.DisplayMode

// 背景 / 表面色只跟随显示模式的明暗，配色方案只负责强调色
private val DayBackground = Color(0xFFFFFFFF)
private val DayOnBackground = Color(0xFF000000)
private val DaySurface = Color(0xFFFFFFFF)
private val DayOnSurface = Color(0xFF171717)
private val DaySurfaceVariant = Color(0xFFD6DEE8)
private val DayOnSurfaceVariant = Color(0xFF475569)

private val NightBackground = Color(0xFF000000)
private val NightOnBackground = Color(0xFFFFFFFF)
private val NightSurface = Color(0xFF121212)
private val NightOnSurface = Color(0xFFF2F2F2)
private val NightSurfaceVariant = Color(0xFF4A4A4A)
private val NightOnSurfaceVariant = Color(0xFFD4D4D4)

@Composable
fun GridsPlayerTheme(
    themeMode: AppThemeMode = AppThemeMode.SKY_BLUE,
    displayMode: DisplayMode = DisplayMode.DAY,
    content: @Composable () -> Unit
) {
    val dark = when (displayMode) {
        DisplayMode.DAY -> false
        DisplayMode.NIGHT -> true
        DisplayMode.AUTO -> isSystemInDarkTheme()
    }

    val colorScheme = if (dark) {
        darkColorScheme(
            primary = themeMode.primary,
            onPrimary = themeMode.onPrimary,
            secondary = themeMode.secondary,
            tertiary = themeMode.tertiary,
            background = NightBackground,
            onBackground = NightOnBackground,
            surface = NightSurface,
            onSurface = NightOnSurface,
            surfaceVariant = NightSurfaceVariant,
            onSurfaceVariant = NightOnSurfaceVariant
        )
    } else {
        lightColorScheme(
            primary = themeMode.primary,
            onPrimary = themeMode.onPrimary,
            secondary = themeMode.secondary,
            tertiary = themeMode.tertiary,
            background = DayBackground,
            onBackground = DayOnBackground,
            surface = DaySurface,
            onSurface = DayOnSurface,
            surfaceVariant = DaySurfaceVariant,
            onSurfaceVariant = DayOnSurfaceVariant
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
