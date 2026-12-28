package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val FaruDarkColorScheme = darkColorScheme(
    primary = NeonPink,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF4F134F),
    onPrimaryContainer = SoftRose,
    secondary = ElectricViolet,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF2B1254),
    onSecondaryContainer = GlowingLavender,
    tertiary = CyberBlue,
    onTertiary = Color(0xFF041A29),
    background = VoidObsidian,
    onBackground = TextPrimary,
    surface = DeepPlum,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidObsidian,
    surfaceContainerLow = DeepPlum,
    surfaceContainer = SurfaceCard,
    surfaceContainerHigh = SurfaceCardElevated,
    surfaceContainerHighest = Color(0xFF2D174D),
    outline = OutlineGlow,
    outlineVariant = OutlineSubtle,
    error = ErrorCrimson,
    onError = Color(0xFF2D0414),
    errorContainer = Color(0xFF4D1227),
    onErrorContainer = Color(0xFFFFD9E3),
)

val FaruShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

object FaruGradients {
    val screenBackground = Brush.verticalGradient(
        colors = listOf(Color(0xFF14052B), DeepPlum, VoidObsidian)
    )
    val neonPrimary = Brush.horizontalGradient(
        colors = listOf(HotMagenta, ElectricViolet)
    )
    val neonPinkToPurple = Brush.linearGradient(
        colors = listOf(NeonPink, HotMagenta, ElectricViolet)
    )
    val heroBanner = Brush.horizontalGradient(
        colors = listOf(Color(0xFF3A106E), Color(0xFF6B157A), Color(0xFF270A4D))
    )
    val userBubble = Brush.horizontalGradient(
        colors = listOf(Color(0xFF7B2FF7), Color(0xFF9F2CF5))
    )
    val micOrb = Brush.linearGradient(
        colors = listOf(NeonPink, ElectricViolet)
    )
    val cardBorderGlow = Brush.linearGradient(
        colors = listOf(OutlinePinkGlow, OutlineGlow, Color(0x4438BDF8))
    )
    val tileSurface = Brush.verticalGradient(
        colors = listOf(Color(0xFF22113C), Color(0xFF140926))
    )
}

@Composable
fun FaruAiTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FaruDarkColorScheme,
        typography = AppTypography,
        shapes = FaruShapes,
        content = content
    )
}
