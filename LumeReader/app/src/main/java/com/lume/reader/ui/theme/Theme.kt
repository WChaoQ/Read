package com.lume.reader.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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

fun mix(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = a.alpha + (b.alpha - a.alpha) * t,
)

private val LightBackground = Color(0xFFF6F7F5)
private val LightSurface = Color(0xFFFFFFFF)
private val DarkBackground = Color(0xFF111318)
private val DarkSurface = Color(0xFF1A1D23)

fun schemeFor(seed: Color, dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = mix(seed, Color.White, 0.42f),
        onPrimary = Color(0xFF101A14),
        primaryContainer = mix(seed, Color.Black, 0.52f),
        onPrimaryContainer = mix(seed, Color.White, 0.78f),
        secondary = mix(seed, Color.White, 0.62f),
        onSecondary = mix(seed, Color.Black, 0.72f),
        secondaryContainer = mix(seed, Color.Black, 0.72f),
        onSecondaryContainer = mix(seed, Color.White, 0.78f),
        tertiary = mix(seed, Color(0xFFE0B58F), 0.58f),
        onTertiary = Color(0xFF241B16),
        tertiaryContainer = mix(seed, Color(0xFF694D3C), 0.55f),
        onTertiaryContainer = Color(0xFFF7E6D8),
        background = DarkBackground,
        onBackground = Color(0xFFE5EAE4),
        surface = DarkSurface,
        onSurface = Color(0xFFE5EAE4),
        surfaceTint = seed,
        surfaceContainerLowest = Color(0xFF0D0F13),
        surfaceContainerLow = Color(0xFF171A20),
        surfaceContainer = Color(0xFF20242B),
        surfaceContainerHigh = Color(0xFF292E36),
        surfaceContainerHighest = Color(0xFF333842),
        surfaceVariant = Color(0xFF30343B),
        onSurfaceVariant = Color(0xFFBEC9C0),
        surfaceContainer = Color(0xFF20242B),
        surfaceContainerHigh = Color(0xFF292E36),
        outline = Color(0xFF84958A),
        outlineVariant = Color(0xFF3B414A),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
    )
} else {
    lightColorScheme(
        primary = seed,
        onPrimary = Color.White,
        primaryContainer = mix(seed, Color.White, 0.88f),
        onPrimaryContainer = Color(0xFF203A2B),
        secondary = Color(0xFF58615A),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE6EAE5),
        onSecondaryContainer = Color(0xFF27352B),
        tertiary = Color(0xFF805B45),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFF2E2D6),
        onTertiaryContainer = Color(0xFF39291F),
        background = LightBackground,
        onBackground = Color(0xFF202720),
        surface = LightSurface,
        onSurface = Color(0xFF202720),
        surfaceTint = seed,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF9FAF8),
        surfaceContainer = Color(0xFFEFF1EE),
        surfaceContainerHigh = Color(0xFFE6EAE6),
        surfaceContainerHighest = Color(0xFFDDE3DC),
        surfaceVariant = Color(0xFFE9ECE9),
        onSurfaceVariant = Color(0xFF58635A),
        surfaceContainer = Color(0xFFEFF1EE),
        surfaceContainerHigh = Color(0xFFE6EAE6),
        outline = Color(0xFF778278),
        outlineVariant = Color(0xFFD3DBD1),
        error = Color(0xFFBA1A1A),
        onError = Color.White,
    )
}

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
        fontFamily = FontFamily.Serif,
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
