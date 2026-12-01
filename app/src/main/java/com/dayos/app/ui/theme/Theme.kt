package com.dayos.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalDayosColors = staticCompositionLocalOf { DarkDayosColors }

object DayosTheme {
    val colors: DayosColors
        @Composable get() = LocalDayosColors.current
}

@Composable
fun DayosTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val dayosColors = if (darkTheme) DarkDayosColors else LightDayosColors

    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = dayosColors.accent,
            onPrimary = DarkBackground,
            secondary = dayosColors.success,
            tertiary = dayosColors.warning,
            error = dayosColors.danger,
            background = dayosColors.background,
            onBackground = dayosColors.textPrimary,
            surface = dayosColors.surface,
            onSurface = dayosColors.textPrimary,
            surfaceVariant = dayosColors.surfaceElevated,
            onSurfaceVariant = dayosColors.textSecondary,
            outline = dayosColors.border
        )
    } else {
        lightColorScheme(
            primary = dayosColors.accent,
            onPrimary = LightSurface,
            secondary = dayosColors.success,
            tertiary = dayosColors.warning,
            error = dayosColors.danger,
            background = dayosColors.background,
            onBackground = dayosColors.textPrimary,
            surface = dayosColors.surface,
            onSurface = dayosColors.textPrimary,
            surfaceVariant = dayosColors.surfaceSubtle,
            onSurfaceVariant = dayosColors.textSecondary,
            outline = dayosColors.border
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.statusBarColor = dayosColors.background.toArgb()
                window.navigationBarColor = dayosColors.surface.toArgb()
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalDayosColors provides dayosColors) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = DayosTypography,
            content = content
        )
    }
}
