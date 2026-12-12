package com.lume.reader.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 主题种子色（书库主色，阅读页配色独立） */
val SeedColors = listOf(
    "靛蓝" to Color(0xFF5A57D9),
    "松绿" to Color(0xFF1D7A6B),
    "陶土" to Color(0xFFB0563A),
    "玫瑰" to Color(0xFFB23A63),
)

fun mix(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = a.alpha + (b.alpha - a.alpha) * t,
)

private val Neutral = Color(0xFF7A757F)
private val Paper = Color(0xFFFFFBFE)

fun schemeFor(seed: Color, dark: Boolean): ColorScheme {
    return if (dark) {
        darkColorScheme(
            primary = mix(seed, Color.White, 0.62f),
            onPrimary = mix(seed, Color.Black, 0.72f),
            primaryContainer = mix(seed, Color.Black, 0.52f),
            onPrimaryContainer = mix(seed, Color.White, 0.90f),
            secondary = mix(seed, Color(0xFFCCC2DC), 0.70f),
            onSecondary = Color(0xFF1C1B1F),
            secondaryContainer = mix(seed, Color(0xFF2B2930), 0.62f),
            onSecondaryContainer = mix(seed, Color.White, 0.84f),
            tertiary = mix(seed, Color(0xFFEFB8C8), 0.72f),
            onTertiary = Color(0xFF1C1B1F),
            tertiaryContainer = mix(seed, Color(0xFF3B2A30), 0.70f),
            onTertiaryContainer = mix(seed, Color.White, 0.88f),
            background = mix(seed, Color(0xFF111318), 0.965f),
            onBackground = mix(seed, Color(0xFFE3E2E8), 0.94f),
            surface = mix(seed, Color(0xFF111318), 0.965f),
            onSurface = mix(seed, Color(0xFFE3E2E8), 0.94f),
            surfaceVariant = mix(seed, Color(0xFF23252C), 0.93f),
            onSurfaceVariant = mix(seed, Color(0xFFC8C5D0), 0.88f),
            surfaceContainer = mix(seed, Color(0xFF181A20), 0.95f),
            surfaceContainerHigh = mix(seed, Color(0xFF22252C), 0.93f),
            outline = mix(seed, Color(0xFF8E8A96), 0.80f),
            outlineVariant = mix(seed, Color(0xFF3A3C45), 0.90f),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
        )
    } else {
        lightColorScheme(
            primary = seed,
            onPrimary = Color.White,
            primaryContainer = mix(seed, Color.White, 0.87f),
            onPrimaryContainer = mix(seed, Color.Black, 0.52f),
            secondary = mix(seed, Neutral, 0.66f),
            onSecondary = Color.White,
            secondaryContainer = mix(seed, Color(0xFFF3EDF7), 0.84f),
            onSecondaryContainer = mix(seed, Color.Black, 0.45f),
            tertiary = mix(seed, Color(0xFF9A4E68), 0.64f),
            onTertiary = Color.White,
            tertiaryContainer = mix(seed, Color(0xFFFBE7EE), 0.84f),
            onTertiaryContainer = mix(seed, Color.Black, 0.42f),
            background = mix(seed, Paper, 0.975f),
            onBackground = mix(seed, Color(0xFF1B1B1F), 0.95f),
            surface = mix(seed, Paper, 0.975f),
            onSurface = mix(seed, Color(0xFF1B1B1F), 0.95f),
            surfaceVariant = mix(seed, Color(0xFFEFEAF2), 0.93f),
            onSurfaceVariant = mix(seed, Color(0xFF48454E), 0.90f),
            surfaceContainer = mix(seed, Color(0xFFF7F2FA), 0.95f),
            surfaceContainerHigh = mix(seed, Color(0xFFF2ECF5), 0.93f),
            outline = mix(seed, Neutral, 0.90f),
            outlineVariant = mix(seed, Color(0xFFCAC4CF), 0.93f),
            error = Color(0xFFB3261E),
            onError = Color.White,
        )
    }
}

val LumeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

val LumeTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.6).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.15.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.5.sp),
)

@Composable
fun lumeAccent(seedIndex: Int): Color = SeedColors[seedIndex.mod(SeedColors.size)].second
