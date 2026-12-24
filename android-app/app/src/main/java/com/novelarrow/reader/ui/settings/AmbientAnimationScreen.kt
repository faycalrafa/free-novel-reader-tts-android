package com.novelarrow.reader.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novelarrow.reader.R
import com.novelarrow.reader.ambient.AmbientStyle
import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import com.novelarrow.reader.playback.MediaCardPalettes
import com.novelarrow.reader.theme.appSwitchColors
import com.novelarrow.reader.theme.hairlineBorder
import com.novelarrow.reader.theme.panelEdge
import com.novelarrow.reader.ui.ambient.AmbientBackground
import com.novelarrow.reader.ui.ambient.rememberAmbientMotionAllowed

/** The media card's own look, so the large preview matches it. */
private val CardStyle = AmbientStyle(density = 0.8f, intensity = 0.88f, motionScale = 0.35f)
private const val CARD_WIDTH_UNITS = 300f

private val TileStyle = AmbientStyle(density = 1f, intensity = 1.25f, motionScale = 0.6f)
private const val TILE_WIDTH_UNITS = 210f

/** Picks the scene of the media card and the reader. The card is always dark, so its previews are too. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmbientAnimationScreen(
    selectedTheme: MediaCardAnimationTheme,
    onSelectTheme: (MediaCardAnimationTheme) -> Unit,
    readerAmbientEnabled: Boolean,
    onReaderAmbientEnabledChange: (Boolean) -> Unit,
    onNavigateBack: () -> Unit
) {
    val motionAllowed = rememberAmbientMotionAllowed()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_ambient_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.panelEdge()
            )
        }
    ) { paddingValues ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .selectableGroup()
        ) {
            item(key = "preview", span = { GridItemSpan(maxLineSpan) }) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                    MediaCardPreview(selectedTheme, motionAllowed)
                }
            }
            item(key = "reader", span = { GridItemSpan(maxLineSpan) }) {
                ShowInReaderRow(readerAmbientEnabled, onReaderAmbientEnabledChange)
            }
            item(key = "heading", span = { GridItemSpan(maxLineSpan) }) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_ambient_scene),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (!motionAllowed) {
                        Text(
                            text = stringResource(R.string.settings_ambient_still),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
            items(MediaCardAnimationTheme.entries, key = { it.name }) { theme ->
                SceneTile(theme, theme == selectedTheme, motionAllowed, onClick = { onSelectTheme(theme) })
            }
        }
    }
}

@Composable
private fun MediaCardPreview(theme: MediaCardAnimationTheme, motionAllowed: Boolean) {
    val palette = MediaCardPalettes.paletteFor(theme)
    val canvas by animateColorAsState(Color(palette.bgColor), tween(500), label = "preview_canvas")
    val accent by animateColorAsState(Color(palette.accentColor), tween(500), label = "preview_accent")
    val muted = Color(palette.mutedTextColor)
    val shape = RoundedCornerShape(16.dp)
    val description = stringResource(R.string.settings_ambient_preview, stringResource(theme.labelRes))
    Box(
        modifier = Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .aspectRatio(1.55f)
            .clip(shape)
            .background(canvas)
            .border(hairlineBorder(), shape)
            .clearAndSetSemantics { contentDescription = description }
    ) {
        // A new instance per theme fades in over the card.
        key(theme) {
            AmbientBackground(
                theme = theme,
                active = theme != MediaCardAnimationTheme.NONE,
                isDark = true,
                modifier = Modifier.fillMaxSize(),
                style = CardStyle,
                widthInUnits = CARD_WIDTH_UNITS,
                motionAllowed = motionAllowed
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            SampleLine(stringResource(R.string.settings_ambient_sample_before), muted, Modifier.weight(1f))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(palette.cardFillColor))
                    .border(1.dp, accent, RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_ambient_sample_current),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(palette.currentTextColor),
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SampleLine(stringResource(R.string.settings_ambient_sample_after), muted, Modifier.weight(1f))
            HorizontalDivider(color = Color(palette.dividerColor))
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                Text("¶ 4/28", style = MaterialTheme.typography.labelMedium, color = Color(palette.headerColor))
                Text(stringResource(R.string.common_speed, "1.0"), style = MaterialTheme.typography.labelMedium, color = accent)
            }
        }
    }
}

@Composable
private fun SampleLine(text: String, color: Color, modifier: Modifier) {
    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ShowInReaderRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(hairlineBorder(), shape)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.settings_ambient_in_reader), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = stringResource(R.string.settings_ambient_in_reader_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = null, colors = appSwitchColors())
    }
}

@Composable
private fun SceneTile(theme: MediaCardAnimationTheme, selected: Boolean, motionAllowed: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val palette = MediaCardPalettes.paletteFor(theme)
    val outline = if (selected) Modifier.border(1.5.dp, scheme.primary, shape) else Modifier.border(hairlineBorder(), shape)
    Column(
        modifier = Modifier
            .clip(shape)
            .background(scheme.surfaceContainer)
            .then(outline)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.5f)
                .padding(5.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(palette.bgColor))
        ) {
            if (theme == MediaCardAnimationTheme.NONE) {
                StillCardMotif(Color(palette.mutedTextColor))
            } else {
                AmbientBackground(
                    theme = theme,
                    active = true,
                    isDark = true,
                    modifier = Modifier.fillMaxSize(),
                    style = TileStyle,
                    widthInUnits = TILE_WIDTH_UNITS,
                    motionAllowed = motionAllowed
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(38.dp)
                .padding(start = 12.dp, end = 10.dp, bottom = 4.dp)
        ) {
            Text(
                text = stringResource(theme.labelRes),
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier
                        .size(20.dp)
                        .background(scheme.primary, CircleShape)
                        .padding(3.dp)
                )
            }
        }
    }
}

/** The plain card in miniature: a paragraph between two quieter ones. */
@Composable
private fun StillCardMotif(color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        MotifLine(0.42f, color.copy(alpha = 0.16f))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .height(26.dp)
                .border(1.dp, color.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
        ) { MotifLine(0.7f, color.copy(alpha = 0.45f)) }
        MotifLine(0.34f, color.copy(alpha = 0.16f))
    }
}

@Composable
private fun MotifLine(width: Float, color: Color) {
    Spacer(
        Modifier
            .fillMaxWidth(width)
            .height(4.dp)
            .background(color, CircleShape)
    )
}
