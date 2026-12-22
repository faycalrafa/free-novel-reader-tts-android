package com.novelarrow.reader.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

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

/** Code chips, ids, selectors and logs. */
val CodeTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 17.sp
)
