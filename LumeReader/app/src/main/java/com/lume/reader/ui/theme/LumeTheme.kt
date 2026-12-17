package com.lume.reader.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun LumeTheme(
    themeMode: Int = 0,
    themePreset: Int = 0,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        1 -> false
        2 -> true
        else -> systemDark
    }

    // Keep the selected accent, but always use the app's WCAG-oriented neutral palette.
    // The "dynamic" preset falls back to the standard accent instead of replacing all UI colors.
    val seed = SeedColors[themePreset.coerceIn(0, SeedColors.lastIndex)].second
    val scheme = remember(dark, themePreset, seed) {
        schemeFor(seed, dark)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            window.statusBarColor = android.graphics.Color.TRANSPARENT
        }
    }
    MaterialTheme(colorScheme = scheme, typography = LumeTypography, shapes = LumeShapes, content = content)
}
