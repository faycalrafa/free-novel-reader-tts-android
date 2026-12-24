package com.novelarrow.reader.ui.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.R
import com.novelarrow.reader.data.export.AudioExportEngine
import com.novelarrow.reader.data.model.Paragraph
import com.novelarrow.reader.playback.AudioExportService
import com.novelarrow.reader.theme.ParagraphDirection
import com.novelarrow.reader.theme.forParagraph
import com.novelarrow.reader.theme.readingColumn
import com.novelarrow.reader.theme.LocalAppTokens
import com.novelarrow.reader.theme.hairlineBorder

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReaderContentView(
    paragraphs: List<Paragraph>,
    currentIndex: Int,
    isPlaying: Boolean,
    fontSizeSp: Float,
    autoScroll: Boolean,
    chapterTitle: String = "Chapter",
    speechRate: Float = 1.0f,
    listState: LazyListState = rememberLazyListState(),
    onOpenAudioStudio: (() -> Unit)? = null,
    onParagraphClick: (Int) -> Unit
) {
    val context = LocalContext.current
    var selectedIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    val isSelectionMode = selectedIndices.isNotEmpty()

    LaunchedEffect(paragraphs.size) {
        if (paragraphs.isNotEmpty() && currentIndex in paragraphs.indices && currentIndex > 0) {
            listState.scrollToItem(
                index = (currentIndex - 1).coerceAtLeast(0),
                scrollOffset = 0
            )
        }
    }

    LaunchedEffect(currentIndex) {
        if (autoScroll && !isSelectionMode && currentIndex in paragraphs.indices) {
            listState.animateScrollToItem(
                index = currentIndex,
                scrollOffset = -150
            )
        }
    }

    val tokens = LocalAppTokens.current

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            itemsIndexed(paragraphs, key = { index, _ -> index }) { index, paragraph ->
                val isCurrent = index == currentIndex
                val isSelected = selectedIndices.contains(index)
                // Both are read only while drawing, so the 350 ms transition recomposes nothing.
                val highlight = animateColorAsState(
                    targetValue = when {
                        isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        isCurrent -> tokens.readerHighlight
                        else -> tokens.readerHighlight.copy(alpha = 0f)
                    },
                    animationSpec = tween(HIGHLIGHT_MS),
                    label = "highlight_anim"
                )
                val marker = animateFloatAsState(
                    targetValue = if (isCurrent && !isSelected) 1f else 0f,
                    animationSpec = tween(HIGHLIGHT_MS),
                    label = "marker_anim"
                )

                val textToDisplay = paragraph.spokenText.ifBlank { paragraph.rawText }

                ParagraphDirection(textToDisplay) {
                    Box(
                        modifier = Modifier
                            .readingColumn()
                            .padding(vertical = 4.dp)
                            .clip(MaterialTheme.shapes.small)
                            .paragraphHighlight(highlight, marker, tokens.readerHighlightBar)
                            .combinedClickable(
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedIndices = if (isSelected) selectedIndices - index else selectedIndices + index
                                    } else {
                                        onParagraphClick(index)
                                    }
                                },
                                onLongClick = {
                                    selectedIndices = if (isSelected) selectedIndices - index else selectedIndices + index
                                }
                            )
                            .padding(end = 8.dp)
                    ) {
                        // The check and the marker share a gutter every row reserves, so the text never moves.
                        if (isSelected) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .size(GutterWidth)
                                    .padding(1.dp)
                            )
                        }

                        Text(
                            text = textToDisplay,
                            style = (if (paragraph.isHeading) {
                                MaterialTheme.typography.titleMedium.copy(
                                    fontSize = (fontSizeSp + 4).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = (fontSizeSp + 10).sp
                                )
                            } else {
                                MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.6f).sp
                                )
                            }).forParagraph(textToDisplay, paragraph.isHeading),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.fillMaxWidth().padding(start = GutterWidth, top = 6.dp, bottom = 6.dp)
                        )
                    }
                }
            }

            // Bottom space so dock doesn't obscure last lines
            item {
                Spacer(modifier = Modifier.height(140.dp))
            }
        }

        // Floating Selection Bar
        if (isSelectionMode) {
            Surface(
                border = hairlineBorder(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = pluralStringResource(R.plurals.reader_selected, selectedIndices.size, selectedIndices.size),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    TextButton(
                        shape = MaterialTheme.shapes.small,
                        onClick = { selectedIndices = paragraphs.indices.toSet() }
                    ) {
                        Text(stringResource(R.string.reader_select_all), fontSize = 12.sp)
                    }
                    IconButton(
                        onClick = {
                            val text = selectedIndices.sorted()
                                .mapNotNull { paragraphs.getOrNull(it)?.rawText }
                                .joinToString("\n\n")
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Paragraphs", text))
                            Toast.makeText(context, context.resources.getQuantityString(R.plurals.reader_copied, selectedIndices.size, selectedIndices.size), Toast.LENGTH_SHORT).show()
                            selectedIndices = emptySet()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.reader_copy_text), modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            val text = selectedIndices.sorted()
                                .mapNotNull { paragraphs.getOrNull(it)?.spokenText?.ifBlank { paragraphs[it].rawText } }
                                .joinToString("\n\n")
                            val exportName = "${chapterTitle}_selection"
                            AudioExportService.startExportText(
                                context = context,
                                title = exportName,
                                text = text,
                                speed = speechRate,
                                audioFormat = AudioExportEngine.AudioExportFormat.WAV,
                                directShare = true
                            )
                            Toast.makeText(context, context.resources.getQuantityString(R.plurals.reader_exporting, selectedIndices.size, selectedIndices.size), Toast.LENGTH_SHORT).show()
                            selectedIndices = emptySet()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.Audiotrack,
                            contentDescription = stringResource(R.string.reader_share_audio),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { selectedIndices = emptySet() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

internal const val HIGHLIGHT_MS = 350
private val GutterWidth = 14.dp

/** The highlight, and a marker bar on the start side that grows from its middle to the height of the paragraph. */
internal fun Modifier.paragraphHighlight(highlight: State<Color>, marker: State<Float>, bar: Color): Modifier = drawBehind {
    drawRect(highlight.value)
    val shown = marker.value
    if (shown > 0f) {
        val width = 3.dp.toPx()
        val height = (size.height - 16.dp.toPx()).coerceAtLeast(width) * shown
        drawRoundRect(
            color = bar,
            topLeft = Offset(
                if (layoutDirection == LayoutDirection.Rtl) size.width - 4.dp.toPx() - width else 4.dp.toPx(),
                (size.height - height) / 2f
            ),
            size = Size(width, height),
            cornerRadius = CornerRadius(width / 2f),
            alpha = shown
        )
    }
}
