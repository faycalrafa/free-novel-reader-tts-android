package com.novelarrow.phonon.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The look is kept equal to BookReader's (its theme/Theme.kt, Shape.kt, Type.kt and AppTokens.kt).
// Every role is set, so no default Material purple can show.
private val DarkColorScheme = darkColorScheme(
    primary = DarkAction,
    onPrimary = DarkCanvas,
    primaryContainer = DarkActive,
    onPrimaryContainer = DarkText,
    inversePrimary = LightAction,
    secondary = DarkMuted,
    onSecondary = DarkCanvas,
    secondaryContainer = DarkActive,
    onSecondaryContainer = DarkText,
    tertiary = DarkMuted,
    onTertiary = DarkCanvas,
    tertiaryContainer = DarkActive,
    onTertiaryContainer = DarkText,
    background = DarkCanvas,
    onBackground = DarkText,
    surface = DarkBar,
    onSurface = DarkText,
    surfaceVariant = DarkCardHigh,
    onSurfaceVariant = DarkMuted,
    surfaceTint = Color.Transparent,
    inverseSurface = DarkAction,
    inverseOnSurface = DarkCanvas,
    error = DarkError,
    onError = DarkCanvas,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkError,
    outline = White14,
    outlineVariant = White8,
    scrim = Color.Black,
    surfaceBright = DarkActive,
    surfaceDim = DarkCanvas,
    surfaceContainerLowest = DarkCanvas,
    surfaceContainerLow = DarkCard,
    surfaceContainer = DarkCard,
    surfaceContainerHigh = DarkCardHigh,
    surfaceContainerHighest = DarkCardHigh,
    primaryFixed = DarkActive,
    primaryFixedDim = DarkActive,
    secondaryFixed = DarkActive,
    secondaryFixedDim = DarkActive,
    tertiaryFixed = DarkActive,
    tertiaryFixedDim = DarkActive,
    onPrimaryFixed = DarkText,
    onPrimaryFixedVariant = DarkMuted,
    onSecondaryFixed = DarkText,
    onSecondaryFixedVariant = DarkMuted,
    onTertiaryFixed = DarkText,
    onTertiaryFixedVariant = DarkMuted
)

private val LightColorScheme = lightColorScheme(
    primary = LightAction,
    onPrimary = LightSurface,
    primaryContainer = LightActive,
    onPrimaryContainer = LightText,
    inversePrimary = DarkAction,
    secondary = LightMuted,
    onSecondary = LightSurface,
    secondaryContainer = LightActive,
    onSecondaryContainer = LightText,
    tertiary = LightMuted,
    onTertiary = LightSurface,
    tertiaryContainer = LightActive,
    onTertiaryContainer = LightText,
    background = LightCanvas,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightCardHigh,
    onSurfaceVariant = LightMuted,
    surfaceTint = Color.Transparent,
    inverseSurface = LightAction,
    inverseOnSurface = LightSurface,
    error = LightError,
    onError = LightSurface,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightError,
    outline = Black14,
    outlineVariant = Black8,
    scrim = Color.Black,
    surfaceBright = LightSurface,
    surfaceDim = LightCanvas,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurface,
    surfaceContainerHighest = LightCardHigh,
    primaryFixed = LightActive,
    primaryFixedDim = LightActive,
    secondaryFixed = LightActive,
    secondaryFixedDim = LightActive,
    tertiaryFixed = LightActive,
    tertiaryFixedDim = LightActive,
    onPrimaryFixed = LightText,
    onPrimaryFixedVariant = LightMuted,
    onSecondaryFixed = LightText,
    onSecondaryFixedVariant = LightMuted,
    onTertiaryFixed = LightText,
    onTertiaryFixedVariant = LightMuted
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(12.dp)
)

private fun sans(weight: FontWeight, size: Int, line: Int, spacing: Double = 0.0) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp
)

/** System sans in weights 400, 500 and 600, with tighter titles. */
val Typography = Typography(
    displayLarge = sans(FontWeight.SemiBold, 52, 60, -1.0),
    displayMedium = sans(FontWeight.SemiBold, 42, 50, -0.8),
    displaySmall = sans(FontWeight.SemiBold, 34, 42, -0.6),
    headlineLarge = sans(FontWeight.SemiBold, 30, 38, -0.5),
    headlineMedium = sans(FontWeight.SemiBold, 26, 34, -0.4),
    headlineSmall = sans(FontWeight.SemiBold, 22, 30, -0.3),
    titleLarge = sans(FontWeight.SemiBold, 20, 26, -0.3),
    titleMedium = sans(FontWeight.SemiBold, 16, 22, -0.15),
    titleSmall = sans(FontWeight.Medium, 14, 20, -0.1),
    bodyLarge = sans(FontWeight.Normal, 16, 24),
    bodyMedium = sans(FontWeight.Normal, 14, 20),
    bodySmall = sans(FontWeight.Normal, 12, 16, 0.1),
    labelLarge = sans(FontWeight.Medium, 14, 20),
    labelMedium = sans(FontWeight.Medium, 12, 16, 0.2),
    labelSmall = sans(FontWeight.Medium, 11, 16, 0.2)
)

/** The 1 dp border that separates cards and dialogs from the canvas in place of a shadow. */
@Composable
@ReadOnlyComposable
fun hairlineBorder(): BorderStroke = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

@Composable
fun PhononTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColorScheme else LightColorScheme,
        shapes = AppShapes,
        typography = Typography,
        content = content
    )
}
