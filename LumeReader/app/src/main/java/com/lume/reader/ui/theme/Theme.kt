package com.lume.reader.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val SeedColors = listOf(
    "苔绿" to Color(0xFF456B58),
    "海盐蓝" to Color(0xFF526F7C),
    "暖陶" to Color(0xFF98624D),
    "雾紫" to Color(0xFF77677F),
    "橄榄" to Color(0xFF74734F),
    "石墨蓝" to Color(0xFF536477),
)

// Global reading-friendly neutral palette. Accent colors never replace these neutrals.
private val LightBackground = Color(0xFFF5F5F5)
private val LightSurface = Color(0xFFFFFFFF)
private val LightText = Color(0xFF212121)
private val LightSecondaryText = Color(0xFF666666)

private val DarkBackground = Color(0xFF121212)
private val DarkSurface = Color(0xFF212121)
private val DarkText = Color(0xFFE0E0E0)
private val DarkSecondaryText = Color(0xFFBDBDBD)

fun schemeFor(seed: Color, dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = mix(seed, Color.White, 0.38f),
        onPrimary = Color(0xFF171717),
        primaryContainer = mix(seed, Color.Black, 0.48f),
        onPrimaryContainer = Color(0xFFE0E0E0),
        secondary = mix(seed, Color.White, 0.55f),
        onSecondary = Color(0xFF171717),
        secondaryContainer = Color(0xFF303030),
        onSecondaryContainer = Color(0xFFE0E0E0),
        tertiary = mix(seed, Color(0xFFE0B58F), 0.58f),
        onTertiary = Color(0xFF241B16),
        tertiaryContainer = Color(0xFF3A302B),
        onTertiaryContainer = Color(0xFFE8D8CC),
        background = DarkBackground,
        onBackground = DarkText,
        surface = DarkSurface,
        onSurface = DarkText,
        surfaceTint = seed,
        surfaceContainerLowest = DarkBackground,
        surfaceContainerLow = Color(0xFF191919),
        surfaceContainer = DarkSurface,
        surfaceContainerHigh = Color(0xFF292929),
        surfaceContainerHighest = Color(0xFF333333),
        surfaceVariant = Color(0xFF303030),
        onSurfaceVariant = DarkSecondaryText,
        outline = Color(0xFF8A8A8A),
        outlineVariant = Color(0xFF484848),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
    )
} else {
    lightColorScheme(
        primary = seed,
        onPrimary = Color.White,
        primaryContainer = mix(seed, Color.White, 0.86f),
        onPrimaryContainer = LightText,
        secondary = mix(seed, Color(0xFF666666), 0.35f),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFEAEAEA),
        onSecondaryContainer = LightText,
        tertiary = mix(seed, Color(0xFF805B45), 0.45f),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFF0E8E3),
        onTertiaryContainer = Color(0xFF39291F),
        background = LightBackground,
        onBackground = LightText,
        surface = LightSurface,
        onSurface = LightText,
        surfaceTint = seed,
        surfaceContainerLowest = LightSurface,
        surfaceContainerLow = Color(0xFFFAFAFA),
        surfaceContainer = Color(0xFFF0F0F0),
        surfaceContainerHigh = Color(0xFFEAEAEA),
        surfaceContainerHighest = Color(0xFFE0E0E0),
        surfaceVariant = Color(0xFFEEEEEE),
        onSurfaceVariant = LightSecondaryText,
        outline = Color(0xFF777777),
        outlineVariant = Color(0xFFD6D6D6),
        error = Color(0xFFBA1A1A),
        onError = Color.White,
    )
}

fun mix(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = a.alpha + (b.alpha - a.alpha) * t,
)

val LumeShapes = Shapes(
    extraSmall = RoundedCornerShape(5.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

val LumeTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.7).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 27.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.35).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 23.sp,
        lineHeight = 29.sp,
    ),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = 0.1.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp, letterSpacing = 0.1.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp, letterSpacing = 0.1.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.15.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 19.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.45.sp),
)

@Composable
fun lumeAccent(seedIndex: Int): Color = SeedColors[seedIndex.mod(SeedColors.size)].second


/**
 * The single application-wide theme entry point.
 * Keep this implementation in Theme.kt so every Compose screen shares one ColorScheme.
 */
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
    val seed = SeedColors[themePreset.coerceIn(0, SeedColors.lastIndex)].second
    val scheme = remember(dark, themePreset, seed) { schemeFor(seed, dark) }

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

    MaterialTheme(
        colorScheme = scheme,
        typography = LumeTypography,
        shapes = LumeShapes,
        content = content,
    )
}
