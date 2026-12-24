package com.novelarrow.reader.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.R
import com.novelarrow.reader.data.export.AudioExportEngine
import com.novelarrow.reader.data.export.FileFusionManager
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.theme.dialogHairline
import com.novelarrow.reader.theme.hairlineBorder

@Composable
fun NovelFolderShareDialog(
    novel: Novel,
    chapters: List<Chapter>,
    onDismiss: () -> Unit,
    onFuseAndShare: () -> Unit,
    onZipAndShare: () -> Unit,
    onAudifyAndShare: (startChap: Int, endChap: Int, speed: Float, splitMode: AudioExportEngine.SplitMode) -> Unit
) {
    var showAudifyRangePicker by remember { mutableStateOf(false) }
    var startChap by remember { mutableIntStateOf(0) }
    var endChap by remember { mutableIntStateOf((chapters.size - 1).coerceAtLeast(0)) }
    var speechRate by remember { mutableFloatStateOf(1.0f) }
    var splitMode by remember { mutableStateOf(AudioExportEngine.SplitMode.BY_CHAPTER) }

    val fusionType = remember(chapters) { FileFusionManager.detectFusionType(chapters) }
    val fusionLabel = when (fusionType) {
        FileFusionManager.FusionType.HTML -> stringResource(R.string.dialogs_share_fuse_html)
        FileFusionManager.FusionType.TXT -> stringResource(R.string.dialogs_share_fuse_text)
        FileFusionManager.FusionType.MD -> stringResource(R.string.dialogs_share_fuse_markdown)
        FileFusionManager.FusionType.MIXED -> stringResource(R.string.dialogs_share_fuse_mixed)
    }

    AlertDialog(
        modifier = Modifier.dialogHairline(),
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (showAudifyRangePicker) stringResource(R.string.dialogs_share_range_title) else stringResource(R.string.dialogs_share_novel_title, novel.title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        },
        text = {
            if (!showAudifyRangePicker) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = pluralStringResource(R.plurals.dialogs_share_novel_question, chapters.size, chapters.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        border = hairlineBorder(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        onClick = {
                            onDismiss()
                            onFuseAndShare()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(text = fusionLabel, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(stringResource(R.string.dialogs_share_fuse_note), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Surface(
                        border = hairlineBorder(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        onClick = {
                            onDismiss()
                            onZipAndShare()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.FolderZip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(text = stringResource(R.string.dialogs_share_zip), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(stringResource(R.string.dialogs_share_zip_note), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Surface(
                        border = hairlineBorder(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        onClick = { showAudifyRangePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Audiotrack, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(text = stringResource(R.string.dialogs_share_novel_audio), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(stringResource(R.string.dialogs_share_novel_audio_note), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = pluralStringResource(R.plurals.dialogs_share_range, endChap - startChap + 1, endChap - startChap + 1),
                        style = MaterialTheme.typography.bodySmall
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.dialogs_share_from, startChap + 1), style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = startChap.toFloat(),
                                onValueChange = { startChap = it.toInt().coerceAtMost(endChap) },
                                valueRange = 0f..(chapters.size - 1).coerceAtLeast(0).toFloat()
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.dialogs_share_to, endChap + 1), style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = endChap.toFloat(),
                                onValueChange = { endChap = it.toInt().coerceAtLeast(startChap) },
                                valueRange = 0f..(chapters.size - 1).coerceAtLeast(0).toFloat()
                            )
                        }
                    }

                    HorizontalDivider()

                    Text(stringResource(R.string.dialogs_speed_reading, speedText(speechRate)), style = MaterialTheme.typography.labelSmall)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { r ->
                            FilterChip(
                                selected = kotlin.math.abs(speechRate - r) < 0.05f,
                                onClick = { speechRate = r },
                                label = { Text(stringResource(R.string.common_speed, "$r"), fontSize = 11.sp) }
                            )
                        }
                    }

                    HorizontalDivider()

                    Text(stringResource(R.string.dialogs_share_format), style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = splitMode == AudioExportEngine.SplitMode.BY_CHAPTER,
                            onClick = { splitMode = AudioExportEngine.SplitMode.BY_CHAPTER },
                            label = { Text(stringResource(R.string.dialogs_share_by_chapter), fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = splitMode == AudioExportEngine.SplitMode.SINGLE_FILE,
                            onClick = { splitMode = AudioExportEngine.SplitMode.SINGLE_FILE },
                            label = { Text(stringResource(R.string.dialogs_share_single), fontSize = 11.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (showAudifyRangePicker) {
                Button(
                    shape = MaterialTheme.shapes.small,
                    onClick = {
                        onDismiss()
                        onAudifyAndShare(startChap, endChap, speechRate, splitMode)
                    }
                ) {
                    Text(stringResource(R.string.dialogs_share_start))
                }
            }
        },
        dismissButton = {
            if (showAudifyRangePicker) {
                TextButton(onClick = { showAudifyRangePicker = false }, shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.common_back))
                }
            } else {
                TextButton(onClick = onDismiss, shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        }
    )
}

@Composable
fun ChapterShareDialog(
    chapter: Chapter,
    onDismiss: () -> Unit,
    onShareDirectly: () -> Unit,
    onAudifyAndShare: (speed: Float) -> Unit
) {
    var showSpeedPicker by remember { mutableStateOf(false) }
    var speechRate by remember { mutableFloatStateOf(1.0f) }

    AlertDialog(
        modifier = Modifier.dialogHairline(),
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.reader_share_chapter),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        },
        text = {
            if (!showSpeedPicker) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = chapter.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content)
                    )

                    Surface(
                        border = hairlineBorder(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        onClick = {
                            onDismiss()
                            onShareDirectly()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(stringResource(R.string.dialogs_share_file), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(stringResource(R.string.dialogs_share_file_note), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Surface(
                        border = hairlineBorder(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        onClick = { showSpeedPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Audiotrack, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(stringResource(R.string.dialogs_share_chapter_audio), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(stringResource(R.string.dialogs_share_chapter_audio_note), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.dialogs_speed_select, speedText(speechRate)), style = MaterialTheme.typography.bodySmall)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { r ->
                            FilterChip(
                                selected = kotlin.math.abs(speechRate - r) < 0.05f,
                                onClick = { speechRate = r },
                                label = { Text(stringResource(R.string.common_speed, "$r")) }
                            )
                        }
                    }
                    Slider(
                        value = speechRate,
                        onValueChange = { speechRate = it },
                        valueRange = 0.5f..3.0f,
                        steps = 24
                    )
                }
            }
        },
        confirmButton = {
            if (showSpeedPicker) {
                Button(
                    shape = MaterialTheme.shapes.small,
                    onClick = {
                        onDismiss()
                        onAudifyAndShare(speechRate)
                    }
                ) {
                    Text(stringResource(R.string.dialogs_audify))
                }
            }
        },
        dismissButton = {
            if (showSpeedPicker) {
                TextButton(onClick = { showSpeedPicker = false }, shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.common_back))
                }
            } else {
                TextButton(onClick = onDismiss, shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        }
    )
}
