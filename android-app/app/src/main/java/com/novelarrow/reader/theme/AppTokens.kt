package com.novelarrow.reader.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.FloatingActionButtonElevation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Colours the Material scheme has no role for. Read them through [LocalAppTokens]. */
@Immutable
data class AppTokens(
    val hairline: Color,
    val panelDivider: Color,
    val codeBackground: Color,
    val codeText: Color,
    val success: Color,
    val successMuted: Color,
    val warning: Color,
    val danger: Color,
    val readerHighlight: Color,
    val readerHighlightBar: Color
)

internal val DarkAppTokens = AppTokens(
    hairline = White8,
    panelDivider = White6,
    codeBackground = White7,
    codeText = DarkCodeText,
    success = DarkSuccess,
    successMuted = DarkSuccessMuted,
    warning = DarkWarning,
    danger = DarkDanger,
    readerHighlight = White7,
    readerHighlightBar = DarkAction
)

internal val LightAppTokens = AppTokens(
    hairline = Black8,
    panelDivider = Black6,
    codeBackground = Black5,
    codeText = LightCodeText,
    success = LightSuccess,
    successMuted = LightSuccessMuted,
    warning = LightWarning,
    danger = LightDanger,
    readerHighlight = Black5,
    readerHighlightBar = LightAction
)

val LocalAppTokens = staticCompositionLocalOf { DarkAppTokens }

/** The 1 dp border that separates cards and dialogs from the canvas in place of a shadow. */
@Composable
@ReadOnlyComposable
fun hairlineBorder(): BorderStroke = BorderStroke(1.dp, LocalAppTokens.current.hairline)

/** Hairline for Material dialogs, which take no border. Put it last, after any padding. */
@Composable
fun Modifier.dialogHairline(): Modifier = border(hairlineBorder(), MaterialTheme.shapes.extraLarge)

/** One hairline on the bottom edge of a top bar, or the top edge of a dock, in place of a shadow. */
@Composable
fun Modifier.panelEdge(atTop: Boolean = false): Modifier {
    val color = LocalAppTokens.current.panelDivider
    return drawWithContent {
        drawContent()
        val y = if (atTop) 0.5.dp.toPx() else size.height - 0.5.dp.toPx()
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
    }
}

/** Floating buttons sit flat on the canvas in every state. */
@Composable
fun flatFabElevation(): FloatingActionButtonElevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)

/** Off switches keep a muted thumb and border; the scheme's hairline `outline` alone would hide them. */
@Composable
fun appSwitchColors(): SwitchColors = SwitchDefaults.colors(
    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
    uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
)

/** Centres reading text and keeps lines readable on tablets and in landscape. */
fun Modifier.readingColumn(): Modifier = fillMaxWidth().wrapContentWidth().widthIn(max = 720.dp).fillMaxWidth()
