package com.busmovie.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object BusMovieColors {
    val Background = Color(0xFF0A0D14)
    val Surface = Color(0xFF131824)
    val SurfaceElevated = Color(0xFF1C2333)
    val SurfaceFocus = Color(0xFF283552)

    val Primary = Color(0xFF1D4ED8)
    val PrimaryHover = Color(0xFF2563EB)
    val BrandCyan = Color(0xFF38BDF8)
    val BrandViolet = Color(0xFF7C3AED)

    val AccentGold = Color(0xFFFCD34D)
    val SuccessGreen = Color(0xFF34D399)
    val ErrorRed = Color(0xFFF87171)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFCBD5E1)
    val Outline = Color(0xFF3B4A66)
    val FocusBorder = Color(0xFFFFFFFF)
    val GlassSurface = Color(0xCC0A0D14)
}

object BusMovieBrushes {
    // Rich dark-to-vivid gradient so white CTA button text always retains >5:1 contrast.
    val BrandGradient = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF0284C7),
            Color(0xFF1D4ED8),
            Color(0xFF7C3AED)
        )
    )

    val BrandAccentBar = Brush.horizontalGradient(
        colors = listOf(
            BusMovieColors.BrandCyan,
            BusMovieColors.PrimaryHover,
            Color(0xFFA855F7)
        )
    )

    val HeroBottomScrim = Brush.verticalGradient(
        colors = listOf(
            Color.Transparent,
            BusMovieColors.Background.copy(alpha = 0.58f),
            BusMovieColors.Background.copy(alpha = 0.92f),
            BusMovieColors.Background
        )
    )

    val HeroSideScrim = Brush.horizontalGradient(
        colors = listOf(
            BusMovieColors.Background.copy(alpha = 0.96f),
            BusMovieColors.Background.copy(alpha = 0.80f),
            BusMovieColors.Background.copy(alpha = 0.15f)
        )
    )

    val PlayerTopScrim = Brush.verticalGradient(
        colors = listOf(
            Color.Black.copy(alpha = 0.90f),
            Color.Black.copy(alpha = 0.45f),
            Color.Transparent
        )
    )

    val PlayerBottomScrim = Brush.verticalGradient(
        colors = listOf(
            Color.Transparent,
            Color.Black.copy(alpha = 0.55f),
            Color.Black.copy(alpha = 0.94f)
        )
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = BusMovieColors.BrandCyan,
    onPrimary = Color(0xFF060918),
    secondary = BusMovieColors.Primary,
    onSecondary = Color.White,
    tertiary = BusMovieColors.BrandViolet,
    onTertiary = Color.White,
    background = BusMovieColors.Background,
    onBackground = BusMovieColors.TextPrimary,
    surface = BusMovieColors.Surface,
    onSurface = BusMovieColors.TextPrimary,
    surfaceVariant = BusMovieColors.SurfaceElevated,
    onSurfaceVariant = BusMovieColors.TextSecondary,
    outline = BusMovieColors.Outline,
    error = BusMovieColors.ErrorRed,
    onError = Color.Black
)

@Composable
fun BusMovieTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
