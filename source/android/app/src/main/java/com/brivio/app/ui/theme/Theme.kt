package com.brivio.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brivio.app.R

/*
 * Gaya visual Brivio: bersih ala iOS (latar abu-abu muda, kartu putih membulat tanpa bayangan,
 * judul besar tebal) dengan aksen indigo–ungu–pink yang lebih muda dan cerah.
 * Warna tetap (tanpa dynamic color) agar tampilan sama di semua HP responden.
 */

val Inter = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold),
    Font(R.font.inter_700, FontWeight.Bold),
    Font(R.font.inter_800, FontWeight.ExtraBold),
)

/** Warna aksen tambahan yang tidak ada di ColorScheme Material. */
@Immutable
data class BrivioColors(
    val success: Color,
    val warning: Color,
    val danger: Color,
    val heroStart: Color,
    val heroEnd: Color,
    /** Latar lembut untuk ikon emoji, dipilih bergiliran per aktivitas. */
    val tints: List<Color>,
) {
    val hero: Brush get() = Brush.linearGradient(listOf(heroStart, heroEnd))
}

private val LightExtra = BrivioColors(
    success = Color(0xFF34C759),
    warning = Color(0xFFFF9500),
    danger = Color(0xFFFF3B5C),
    heroStart = Color(0xFF6C5CE7),
    heroEnd = Color(0xFFE056FD),
    tints = listOf(
        Color(0xFFEDEBFF), Color(0xFFFFEBF3), Color(0xFFE6F7EE),
        Color(0xFFFFF2E0), Color(0xFFE5F3FF), Color(0xFFF5E9FF),
    ),
)

private val DarkExtra = BrivioColors(
    success = Color(0xFF30D158),
    warning = Color(0xFFFF9F0A),
    danger = Color(0xFFFF4D6D),
    heroStart = Color(0xFF5B4BDB),
    heroEnd = Color(0xFFC03FE0),
    tints = listOf(
        Color(0xFF2B2752), Color(0xFF4A2335), Color(0xFF1F3A2B),
        Color(0xFF45341A), Color(0xFF1B3148), Color(0xFF3A2950),
    ),
)

val LocalBrivioColors = staticCompositionLocalOf { LightExtra }

object Brivio {
    val colors: BrivioColors
        @Composable get() = LocalBrivioColors.current
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF5B4FE9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFECEAFF),
    onPrimaryContainer = Color(0xFF2A2177),
    inversePrimary = Color(0xFFC4BFFF),
    secondary = Color(0xFFE0438C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECEAFF),
    onSecondaryContainer = Color(0xFF2A2177),
    tertiary = Color(0xFFFF8A00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFF1DE),
    onTertiaryContainer = Color(0xFF4A2800),
    background = Color(0xFFF2F2F7),
    onBackground = Color(0xFF1C1C1E),
    surface = Color(0xFFF2F2F7),
    onSurface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFFE9E9EF),
    onSurfaceVariant = Color(0xFF6E6E73),
    surfaceTint = Color.Transparent,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFE5E5EA),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Color(0xFFC7C7CC),
    outlineVariant = Color(0xFFE5E5EA),
    error = Color(0xFFFF3B30),
    errorContainer = Color(0xFFFFE5E3),
    onErrorContainer = Color(0xFF5C0A05),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8E84FF),
    onPrimary = Color(0xFF15104A),
    primaryContainer = Color(0xFF2E2873),
    onPrimaryContainer = Color(0xFFE3E0FF),
    inversePrimary = Color(0xFF5B4FE9),
    secondary = Color(0xFFFF6FAE),
    onSecondary = Color(0xFF3D0020),
    secondaryContainer = Color(0xFF2E2873),
    onSecondaryContainer = Color(0xFFE3E0FF),
    tertiary = Color(0xFFFFA733),
    onTertiary = Color(0xFF3A1F00),
    tertiaryContainer = Color(0xFF4A3010),
    onTertiaryContainer = Color(0xFFFFE2BF),
    background = Color.Black,
    onBackground = Color(0xFFF2F2F7),
    surface = Color.Black,
    onSurface = Color(0xFFF2F2F7),
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFF98989F),
    surfaceTint = Color.Transparent,
    surfaceBright = Color(0xFF2C2C2E),
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color(0xFF1C1C1E),
    surfaceContainerLow = Color(0xFF1C1C1E),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    surfaceContainerHighest = Color(0xFF1C1C1E),
    outline = Color(0xFF48484A),
    outlineVariant = Color(0xFF38383A),
    error = Color(0xFFFF453A),
    errorContainer = Color(0xFF5C1712),
    onErrorContainer = Color(0xFFFFDAD6),
)

private fun t(size: Int, weight: FontWeight, line: Int, spacing: Double = 0.0) = TextStyle(
    fontFamily = Inter,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp,
)

private val BrivioTypography = Typography(
    displayLarge = t(48, FontWeight.ExtraBold, 54, -1.2),
    displayMedium = t(40, FontWeight.ExtraBold, 46, -1.0),
    displaySmall = t(34, FontWeight.Bold, 40, -0.8),
    headlineLarge = t(32, FontWeight.ExtraBold, 38, -0.8),
    headlineMedium = t(28, FontWeight.Bold, 34, -0.6),
    headlineSmall = t(24, FontWeight.Bold, 30, -0.5),
    titleLarge = t(22, FontWeight.Bold, 28, -0.4),
    titleMedium = t(17, FontWeight.SemiBold, 22, -0.2),
    titleSmall = t(15, FontWeight.SemiBold, 20, -0.1),
    bodyLarge = t(17, FontWeight.Normal, 24, -0.2),
    bodyMedium = t(15, FontWeight.Normal, 21, -0.1),
    bodySmall = t(13, FontWeight.Normal, 18),
    labelLarge = t(15, FontWeight.SemiBold, 20, -0.1),
    labelMedium = t(13, FontWeight.Medium, 18),
    labelSmall = t(12, FontWeight.Medium, 16),
)

private val BrivioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun BrivioTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    androidx.compose.runtime.CompositionLocalProvider(LocalBrivioColors provides if (dark) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = BrivioTypography,
            shapes = BrivioShapes,
            content = content,
        )
    }
}
