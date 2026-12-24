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
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.R
import com.novelarrow.reader.theme.dialogHairline
import com.novelarrow.reader.theme.hairlineBorder
import com.novelarrow.reader.theme.ltr

@Composable
fun IncomingLinkShareDialog(
    url: String,
    onDismiss: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onSaveFrozenHtml: (String) -> Unit,
    onSaveAsMp3: (url: String, speed: Float) -> Unit
) {
    var showSpeedPickerForMp3 by remember { mutableStateOf(false) }
    var speechRate by remember { mutableFloatStateOf(1.0f) }

    AlertDialog(
        modifier = Modifier.dialogHairline(),
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (showSpeedPickerForMp3) stringResource(R.string.dialogs_link_audio_title) else stringResource(R.string.dialogs_link_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        },
        text = {
            if (!showSpeedPickerForMp3) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = url,
                        style = MaterialTheme.typography.bodySmall.ltr(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Surface(
                        border = hairlineBorder(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        onClick = {
                            onDismiss()
                            onOpenInBrowser(url)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(stringResource(R.string.dialogs_link_open), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(stringResource(R.string.dialogs_link_open_note), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Surface(
                        border = hairlineBorder(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        onClick = {
                            onDismiss()
                            onSaveFrozenHtml(url)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(stringResource(R.string.dialogs_link_save), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(stringResource(R.string.dialogs_link_save_note), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Surface(
                        border = hairlineBorder(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        onClick = { showSpeedPickerForMp3 = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Audiotrack, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(stringResource(R.string.dialogs_link_audio), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(stringResource(R.string.dialogs_link_audio_note), style = MaterialTheme.typography.bodySmall)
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
            if (showSpeedPickerForMp3) {
                Button(
                    shape = MaterialTheme.shapes.small,
                    onClick = {
                        onDismiss()
                        onSaveAsMp3(url, speechRate)
                    }
                ) {
                    Text(stringResource(R.string.dialogs_audify))
                }
            }
        },
        dismissButton = {
            if (showSpeedPickerForMp3) {
                TextButton(onClick = { showSpeedPickerForMp3 = false }, shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.common_back))
                }
            } else {
                TextButton(onClick = onDismiss, shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.common_dismiss))
                }
            }
        }
    )
}

@Composable
fun IncomingTextShareDialog(
    text: String,
    onDismiss: () -> Unit,
    onSaveAsMp3: (text: String, speed: Float) -> Unit
) {
    var speechRate by remember { mutableFloatStateOf(1.0f) }

    AlertDialog(
        modifier = Modifier.dialogHairline(),
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Audiotrack, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.dialogs_text_audio_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "\"${text.take(150)}${if (text.length > 150) "…" else ""}\"",
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))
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
        },
        confirmButton = {
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = {
                    onDismiss()
                    onSaveAsMp3(text, speechRate)
                }
            ) {
                Text(stringResource(R.string.dialogs_text_audio_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = MaterialTheme.shapes.small) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
