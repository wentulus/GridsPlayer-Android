package com.example.model

import androidx.compose.ui.graphics.Color

/** 显示模式：只控制背景 / 表面色的明暗，与强调色配色解耦 */
enum class DisplayMode(val title: String) {
    DAY("日间模式"),
    NIGHT("夜间模式"),
    AUTO("随系统自动切换")
}

/**
 * 强调色配色方案：只描述主色、辅助色等强调色。
 * 背景色、表面色与对应前景色统一由 [DisplayMode] 决定，不再由配色方案改变。
 */
enum class AppThemeMode(
    val title: String,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val tertiary: Color
) {
    SKY_BLUE(
        title = "晴空蓝 (Sky Blue)",
        primary = Color(0xFF0284C7),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF0EA5E9),
        tertiary = Color(0xFFF59E0B)
    ),
    OCEAN(
        title = "碧海蓝 (Ocean Blue)",
        primary = Color(0xFF2563EB),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF38BDF8),
        tertiary = Color(0xFF22D3EE)
    ),

    NIGHT_DARK(
        title = "夜间暖橙 (Night Amber)",
        primary = Color(0xFFF59E0B),
        onPrimary = Color(0xFF1C1917),
        secondary = Color(0xFFD97706),
        tertiary = Color(0xFF10B981)
    ),
    CYBER_DARK(
        title = "极简赛博 (Cyber Dark)",
        primary = Color(0xFF00E5FF),
        onPrimary = Color(0xFF001E28),
        secondary = Color(0xFFFFB300),
        tertiary = Color(0xFFFF2A6D)
    ),
    MIDNIGHT_BLUE(
        title = "深邃夜蓝 (Midnight Blue)",
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF001F3F),
        secondary = Color(0xFF818CF8),
        tertiary = Color(0xFFA78BFA)
    ),
    EMERALD_STUDIO(
        title = "原野翡翠 (Emerald Green)",
        primary = Color(0xFF10B981),
        onPrimary = Color(0xFF002A1A),
        secondary = Color(0xFF34D399),
        tertiary = Color(0xFFFBBF24)
    ),
    SUNSET_AMBER(
        title = "落日幻境 (Sunset Amber)",
        primary = Color(0xFFFF6D00),
        onPrimary = Color(0xFF331400),
        secondary = Color(0xFFFF9E80),
        tertiary = Color(0xFFFFD54F)
    ),
    ROSE_PINK(
        title = "玫瑰粉 (Rose Pink)",
        primary = Color(0xFFE11D48),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFFFB7185),
        tertiary = Color(0xFFFBBF24)
    ),
    LAVENDER(
        title = "薰衣草 (Lavender)",
        primary = Color(0xFF8B5CF6),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFFC4B5FD),
        tertiary = Color(0xFFF472B6)
    )
}
