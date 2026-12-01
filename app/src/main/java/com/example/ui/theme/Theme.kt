package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StrideDarkColorScheme = darkColorScheme(
    primary = ElectricCoral,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF47180B),
    onPrimaryContainer = ElectricCoralSoft,
    secondary = VoltCyan,
    onSecondary = DeepNavy,
    secondaryContainer = Color(0xFF0A3442),
    onSecondaryContainer = VoltCyanSoft,
    tertiary = TrophyGold,
    onTertiary = DeepNavy,
    background = DeepNavy,
    onBackground = TextPrimary,
    surface = TrackSlate,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceHighlight,
    outline = DividerSubtle,
    error = CrimsonAlert,
    onError = Color.White
)

private val StrideLightColorScheme = lightColorScheme(
    primary = ElectricCoral,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBD0),
    onPrimaryContainer = Color(0xFF3E0E00),
    secondary = Color(0xFF007B8C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC2F3FA),
    onSecondaryContainer = Color(0xFF002026),
    tertiary = Color(0xFFB27B00),
    onTertiary = Color.White,
    background = LightTrackBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    error = CrimsonAlert,
    onError = Color.White
)

val StrideShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StrideRushTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StrideDarkColorScheme else StrideLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StrideTypography,
        shapes = StrideShapes,
        content = content
    )
}
