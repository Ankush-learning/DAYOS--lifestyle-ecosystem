package com.dayos.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Deep Obsidian Dark Palette (Linear / Things / Nothing OS inspired)
val DarkBackground = Color(0xFF0B0C0F)
val DarkSurface = Color(0xFF121419)
val DarkSurfaceElevated = Color(0xFF181B22)
val DarkSurfaceSubtle = Color(0xFF1E222B)
val DarkBorder = Color(0xFF242934)
val DarkTextPrimary = Color(0xFFF2F4F8)
val DarkTextSecondary = Color(0xFF9AA3B2)
val DarkTextTertiary = Color(0xFF636B7B)

// Clean Alabaster Light Palette (Apple Calendar / Things 3 inspired)
val LightBackground = Color(0xFFF6F6F4)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceElevated = Color(0xFFFFFFFF)
val LightSurfaceSubtle = Color(0xFFECECE8)
val LightBorder = Color(0xFFE2E2DC)
val LightTextPrimary = Color(0xFF111317)
val LightTextSecondary = Color(0xFF5A616E)
val LightTextTertiary = Color(0xFF8A919E)

// Restrained Semantic Accents
val AccentCobaltDark = Color(0xFF5B8DEF)
val AccentCobaltLight = Color(0xFF285FD1)

val AccentEmeraldDark = Color(0xFF34C77B)
val AccentEmeraldLight = Color(0xFF1B8A4E)

val AccentAmberDark = Color(0xFFE8A23C)
val AccentAmberLight = Color(0xFFC27910)

val AccentCoralDark = Color(0xFFE55959)
val AccentCoralLight = Color(0xFFC93B3B)

val AccentVioletDark = Color(0xFF9B7EF2)
val AccentVioletLight = Color(0xFF6E4ED6)

@Immutable
data class DayosColors(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSubtle: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentMuted: Color,
    val success: Color,
    val successMuted: Color,
    val warning: Color,
    val warningMuted: Color,
    val danger: Color,
    val dangerMuted: Color,
    val fixedEvent: Color,
    val isDark: Boolean
)

val DarkDayosColors = DayosColors(
    background = DarkBackground,
    surface = DarkSurface,
    surfaceElevated = DarkSurfaceElevated,
    surfaceSubtle = DarkSurfaceSubtle,
    border = DarkBorder,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textTertiary = DarkTextTertiary,
    accent = AccentCobaltDark,
    accentMuted = AccentCobaltDark.copy(alpha = 0.14f),
    success = AccentEmeraldDark,
    successMuted = AccentEmeraldDark.copy(alpha = 0.14f),
    warning = AccentAmberDark,
    warningMuted = AccentAmberDark.copy(alpha = 0.14f),
    danger = AccentCoralDark,
    dangerMuted = AccentCoralDark.copy(alpha = 0.14f),
    fixedEvent = AccentVioletDark,
    isDark = true
)

val LightDayosColors = DayosColors(
    background = LightBackground,
    surface = LightSurface,
    surfaceElevated = LightSurfaceElevated,
    surfaceSubtle = LightSurfaceSubtle,
    border = LightBorder,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textTertiary = LightTextTertiary,
    accent = AccentCobaltLight,
    accentMuted = AccentCobaltLight.copy(alpha = 0.10f),
    success = AccentEmeraldLight,
    successMuted = AccentEmeraldLight.copy(alpha = 0.10f),
    warning = AccentAmberLight,
    warningMuted = AccentAmberLight.copy(alpha = 0.10f),
    danger = AccentCoralLight,
    dangerMuted = AccentCoralLight.copy(alpha = 0.10f),
    fixedEvent = AccentVioletLight,
    isDark = false
)
