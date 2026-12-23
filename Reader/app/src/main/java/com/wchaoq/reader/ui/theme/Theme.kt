package com.wchaoq.reader.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val SeedColors = listOf(
    "苔绿" to Color(0xFF456B58),
    "海盐蓝" to Color(0xFF526F7C),
    "暖陶" to Color(0xFF98624D),
    "雾紫" to Color(0xFF77677F),
    "橄榄" to Color(0xFF74734F),
    "石墨蓝" to Color(0xFF536477),
)

private val LightBackground = Color(0xFFF5F5F5)
private val LightSurface = Color(0xFFFFFFFF)
private val LightText = Color(0xFF212121)
private val LightSecondaryText = Color(0xFF666666)
private val DarkBackground = Color(0xFF121212)
private val DarkSurface = Color(0xFF212121)
private val DarkText = Color(0xFFE0E0E0)
private val DarkSecondaryText = Color(0xFFBDBDBD)

/** One shared Material 3 color scheme for every application screen. */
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

val ReaderShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

val ReaderTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 57.sp, lineHeight = 64.sp, letterSpacing = (-0.25).sp),
    displayMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 45.sp, lineHeight = 52.sp),
    displaySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 36.sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.15.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.5.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.25.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp),
)

fun readerAccent(seedIndex: Int): Color = SeedColors[seedIndex.mod(SeedColors.size)].second
