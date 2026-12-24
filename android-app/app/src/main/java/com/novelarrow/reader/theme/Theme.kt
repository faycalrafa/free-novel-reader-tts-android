package com.novelarrow.reader.theme

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import com.novelarrow.reader.data.model.ThemeMode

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

/** For screens built from Views, which cannot read [MaterialTheme]. */
fun appColorScheme(themeMode: ThemeMode): ColorScheme =
    if (themeMode == ThemeMode.DARK) DarkColorScheme else LightColorScheme

@Composable
fun BookReaderTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = themeMode == ThemeMode.DARK
    val isArabic = LocalConfiguration.current.locales[0].language == "ar"
    CompositionLocalProvider(LocalAppTokens provides if (isDark) DarkAppTokens else LightAppTokens) {
        MaterialTheme(
            colorScheme = appColorScheme(themeMode),
            shapes = AppShapes,
            typography = if (isArabic) ArabicTypography else Typography,
            content = content
        )
    }
}

@Composable
fun NovelArrowReaderTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) = BookReaderTheme(themeMode = themeMode, content = content)

/** Light icons on Dark, dark icons on Light, whatever the phone's own theme is. */
fun ComponentActivity.applyThemedSystemBars(themeMode: ThemeMode) {
    val transparent = android.graphics.Color.TRANSPARENT
    val style = if (themeMode == ThemeMode.DARK) {
        SystemBarStyle.dark(transparent)
    } else {
        SystemBarStyle.light(transparent, transparent)
    }
    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
}
