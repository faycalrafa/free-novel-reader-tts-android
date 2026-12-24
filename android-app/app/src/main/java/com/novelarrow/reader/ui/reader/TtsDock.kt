package com.novelarrow.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.RuleImpact
import com.novelarrow.reader.theme.LocalAppTokens
import com.novelarrow.reader.theme.hairlineBorder
import com.novelarrow.reader.theme.ltr
import com.novelarrow.reader.ui.reader.components.ActiveFiltersDialog
import java.util.Locale

@Composable
private fun formatTimeSeconds(millis: Long): String {
    val totalSec = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSec / 60
    val seconds = totalSec % 60
    return if (minutes >= 60) {
        val hours = minutes / 60
        val remMins = minutes % 60
        "%d:%02d:%02d".format(Locale.US, hours, remMins, seconds)
    } else {
        "%02d:%02d".format(Locale.US, minutes, seconds)
    }
}

@Composable
fun TtsDock(
    currentParagraph: Int,
    totalParagraphs: Int,
    currentChapterIndex: Int = 0,
    totalChapters: Int = 0,
    isPlaying: Boolean,
    speechRate: Float = 1.0f,
    sleepTimerMinutes: Int = 0,
    sleepTimerRemainingSeconds: Int = 0,
    onPlayPauseClick: () -> Unit,
    onPrevChapterClick: () -> Unit,
    onNextChapterClick: () -> Unit,
    onSleepTimerClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onSeekParagraph: (Int) -> Unit,
    isBrowserMode: Boolean = false,
    onOpenAudioSettings: () -> Unit = {},
    isAudioFileMode: Boolean = false,
    audioFilePositionMs: Long = 0L,
    audioFileDurationMs: Long = 0L,
    onSeekAudioPosition: (Long) -> Unit = {},
    onCloseClick: () -> Unit = {},
    activeRuleImpacts: List<RuleImpact> = emptyList(),
    onToggleRule: (RuleImpact, Boolean) -> Unit = { _, _ -> },
    flashHandleRed: Boolean = false,
    onResetFlashHandle: () -> Unit = {}
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragParaIndex by remember(currentParagraph) { mutableFloatStateOf(currentParagraph.toFloat()) }
    var dragAudioMs by remember(audioFilePositionMs) { mutableFloatStateOf(audioFilePositionMs.toFloat()) }
    var showActiveFiltersDialog by remember { mutableStateOf(false) }

    val hasActiveRules = activeRuleImpacts.isNotEmpty()

    val tokens = LocalAppTokens.current
    val infiniteTransition = rememberInfiniteTransition(label = "flashRedTransition")
    val redFlashColor by infiniteTransition.animateColor(
        initialValue = tokens.danger,
        targetValue = tokens.danger.copy(alpha = 0.45f),
        animationSpec = infiniteRepeatable(
            animation = tween(400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "handleFlashColor"
    )

    val heartbeatTransition = rememberInfiniteTransition(label = "filterHeartbeat")
    val heartbeatScale by heartbeatTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heartbeatScale"
    )
    val heartbeatColor by heartbeatTransition.animateColor(
        initialValue = tokens.warning,
        targetValue = tokens.warning.copy(alpha = 0.6f),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heartbeatColor"
    )

    val maxAudioDuration = audioFileDurationMs.coerceAtLeast(1000L).toFloat()

    val displayPara = if (isDragging) {
        dragParaIndex.toInt().coerceIn(0, (totalParagraphs - 1).coerceAtLeast(0))
    } else {
        currentParagraph.coerceIn(0, (totalParagraphs - 1).coerceAtLeast(0))
    }

    val displayAudioMs = if (isDragging) {
        dragAudioMs.toLong().coerceIn(0L, audioFileDurationMs)
    } else {
        audioFilePositionMs.coerceIn(0L, audioFileDurationMs)
    }

    val progressPercent = if (totalParagraphs > 0) {
        ((displayPara + 1).toFloat() / totalParagraphs.toFloat() * 100).toInt()
    } else 0

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = hairlineBorder(),
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Slider row with Active Filters, Settings gear & Close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Slider(
                    value = if (isAudioFileMode) {
                        displayAudioMs.toFloat()
                    } else {
                        displayPara.toFloat()
                    },
                    onValueChange = { newVal ->
                        isDragging = true
                        if (isAudioFileMode) {
                            dragAudioMs = newVal
                        } else {
                            dragParaIndex = newVal
                        }
                    },
                    onValueChangeFinished = {
                        isDragging = false
                        if (isAudioFileMode) {
                            onSeekAudioPosition(dragAudioMs.toLong().coerceIn(0L, audioFileDurationMs))
                        } else {
                            val target = dragParaIndex.toInt().coerceIn(0, (totalParagraphs - 1).coerceAtLeast(0))
                            onSeekParagraph(target)
                        }
                    },
                    valueRange = if (isAudioFileMode) 0f..maxAudioDuration else 0f..(totalParagraphs - 1).coerceAtLeast(1).toFloat(),
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                )

                Spacer(modifier = Modifier.width(6.dp))

                // Dedicated Active Filters button immediately right of the progress bar
                IconButton(
                    onClick = {
                        showActiveFiltersDialog = true
                        if (flashHandleRed) onResetFlashHandle()
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .graphicsLayer {
                            val scale = if (hasActiveRules || flashHandleRed) heartbeatScale else 1.0f
                            scaleX = scale
                            scaleY = scale
                        }
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterAlt,
                        contentDescription = stringResource(R.string.reader_active_rules),
                        tint = if (flashHandleRed) redFlashColor else if (hasActiveRules) heartbeatColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Settings gear button
                IconButton(
                    onClick = onOpenAudioSettings,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.reader_audio_settings),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Close button to close media bar and stop ongoing playback
                IconButton(
                    onClick = onCloseClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.reader_close_dock),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Metadata row
            if (isAudioFileMode) {
                val curMs = displayAudioMs
                val curFormatted = formatTimeSeconds(curMs)
                val totalFormatted = formatTimeSeconds(audioFileDurationMs)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isDragging) {
                            stringResource(R.string.reader_release_to_time, curFormatted)
                        } else if (totalChapters > 0) {
                            stringResource(R.string.reader_chapter_short, currentChapterIndex + 1, totalChapters)
                        } else {
                            stringResource(R.string.reader_audio_studio)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$curFormatted / $totalFormatted",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold).ltr(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = if (isBrowserMode) {
                                if (totalParagraphs > 0) {
                                    stringResource(R.string.reader_paragraph_short, displayPara + 1, totalParagraphs)
                                } else {
                                    stringResource(R.string.reader_live_web)
                                }
                            } else if (totalChapters > 0) {
                                stringResource(R.string.reader_chapter_short, currentChapterIndex + 1, totalChapters)
                            } else "",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isDragging) {
                            Text(
                                text = stringResource(R.string.reader_release_to_paragraph, displayPara + 1, progressPercent),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }

                    Text(
                        text = "¶ ${displayPara + 1} / $totalParagraphs ($progressPercent%)",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp).ltr(),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Control buttons row: [Sleep Timer] [Prev] [Play/Pause] [Next] [Speed]
            // They stay in this order in Arabic too, as media controls do.
            CompositionLocalProvider(
                LocalMinimumInteractiveComponentSize provides 0.dp,
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Sleep Timer button on the left
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (sleepTimerMinutes > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onSleepTimerClick() }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = stringResource(R.string.reader_sleep_timer),
                                tint = if (sleepTimerMinutes > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            val timerLabel = if (sleepTimerMinutes <= 0) {
                                stringResource(R.string.reader_off)
                            } else if (sleepTimerRemainingSeconds > 0) {
                                val mins = sleepTimerRemainingSeconds / 60
                                val secs = sleepTimerRemainingSeconds % 60
                                "$mins:${secs.toString().padStart(2, '0')}"
                            } else {
                                stringResource(R.string.reader_minutes_short, sleepTimerMinutes)
                            }
                            Text(
                                text = timerLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = if (sleepTimerMinutes > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            )
                        }
                    }

                    // Prev button directly next to Play/Pause on the left
                    IconButton(
                        onClick = onPrevChapterClick,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            Icons.Default.SkipPrevious,
                            contentDescription = if (isBrowserMode) stringResource(R.string.model_button_previous_paragraph) else stringResource(R.string.model_button_previous_chapter),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Play/Pause button, the one high-contrast action
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(if (flashHandleRed) redFlashColor else MaterialTheme.colorScheme.primary)
                            .clickable {
                                if (flashHandleRed) onResetFlashHandle()
                                onPlayPauseClick()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.model_button_play_pause),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    // Next button directly next to Play/Pause on the right
                    IconButton(
                        onClick = onNextChapterClick,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            Icons.Default.SkipNext,
                            contentDescription = if (isBrowserMode) stringResource(R.string.model_button_next_paragraph) else stringResource(R.string.model_button_next_chapter),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Speed button on the right
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onSpeedClick() }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.common_speed, "%.2f".format(Locale.US, speechRate).trimEnd('0').trimEnd('.')),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    if (showActiveFiltersDialog) {
        ActiveFiltersDialog(
            rules = activeRuleImpacts,
            onToggleRule = onToggleRule,
            onDismiss = { showActiveFiltersDialog = false }
        )
    }
}
