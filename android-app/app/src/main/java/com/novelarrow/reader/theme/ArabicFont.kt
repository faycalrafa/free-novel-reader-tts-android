package com.novelarrow.reader.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.R
import com.novelarrow.reader.util.isRtl
import com.novelarrow.reader.util.mostlyArabic

// Latin letters are not in this font and fall back to the system font.
val ArabicFontFamily = FontFamily(
    Font(R.font.noto_kufi_arabic_regular, FontWeight.Normal),
    Font(R.font.noto_kufi_arabic_bold, FontWeight.Medium),
    Font(R.font.noto_kufi_arabic_bold, FontWeight.SemiBold),
    Font(R.font.noto_kufi_arabic_bold, FontWeight.Bold),
)

private const val ARABIC_LINE = 1.9f

/** The style of a reading paragraph: its own direction, and the Arabic font for Arabic text. */
fun TextStyle.forParagraph(text: String, isHeading: Boolean): TextStyle {
    val own = copy(textDirection = TextDirection.Content)
    if (!mostlyArabic(text)) return own
    // Arabic letters join, so they take no letter spacing, and their marks need taller lines.
    return own.copy(
        fontFamily = ArabicFontFamily,
        fontWeight = if (isHeading) FontWeight.Bold else fontWeight,
        lineHeight = (fontSize.value * ARABIC_LINE).sp,
        letterSpacing = 0.sp
    )
}

/** Lays out [content] from the side where [text] starts, whatever the language of the interface. */
@Composable
fun ParagraphDirection(text: String, content: @Composable () -> Unit) {
    val direction = if (isRtl(text)) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction, content = content)
}
