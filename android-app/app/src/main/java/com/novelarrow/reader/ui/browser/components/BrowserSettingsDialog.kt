package com.novelarrow.reader.ui.browser.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.WebBrowserSettings
import com.novelarrow.reader.theme.appSwitchColors
import com.novelarrow.reader.theme.dialogHairline
import com.novelarrow.reader.theme.hairlineBorder

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun BrowserSettingsDialog(
    settings: WebBrowserSettings,
    onToggleAutoReadNextChapter: (Boolean) -> Unit = {},
    onToggleTtsAutoScroll: (Boolean) -> Unit,
    onToggleTtsAutoStart: (Boolean) -> Unit,
    onToggleAutoClickOnScroll: (Boolean) -> Unit,
    onToggleAutoNextOnFinishedPage: (Boolean) -> Unit = {},
    onToggleDefaultPreventRedirects: (Boolean) -> Unit = {},
    onUpdateLoopCount: (Int) -> Unit,
    onUpdateDelay: (Long) -> Unit,
    onNavigateToContentSelector: (() -> Unit)? = null,
    onNavigateToNextSelector: (() -> Unit)? = null,
    onNavigateToIgnoredSelectors: (() -> Unit)? = null,
    onNavigateToReorderButtons: (() -> Unit)? = null,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.96f)
            .padding(vertical = 16.dp)
            .dialogHairline(),
        title = {
            Text(
                stringResource(R.string.browser_settings),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.browser_settings_section_selectors),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )

                // Content Container Selector Button
                BrowserSettingsNavCard(
                    icon = Icons.Default.Code,
                    title = stringResource(R.string.browser_settings_content),
                    subtitle = if (settings.contentSelector.isBlank()) stringResource(R.string.browser_settings_content_auto) else settings.contentSelector,
                    onClick = {
                        onDismiss()
                        onNavigateToContentSelector?.invoke()
                    }
                )

                // Next Chapter Selector Button
                BrowserSettingsNavCard(
                    icon = Icons.Default.SkipNext,
                    title = stringResource(R.string.browser_settings_next),
                    subtitle = if (settings.nextSelector.isBlank()) stringResource(R.string.browser_settings_next_default) else settings.nextSelector,
                    onClick = {
                        onDismiss()
                        onNavigateToNextSelector?.invoke()
                    }
                )

                // Ignored Elements (Filter) Button
                BrowserSettingsNavCard(
                    icon = Icons.Default.FilterList,
                    title = stringResource(R.string.browser_settings_ignored),
                    subtitle = if (settings.ignoredSelectors.isEmpty()) stringResource(R.string.browser_settings_ignored_none) else pluralStringResource(
                        R.plurals.browser_settings_ignored_count, settings.ignoredSelectors.size, settings.ignoredSelectors.size
                    ),
                    badge = if (settings.ignoredSelectors.isNotEmpty()) "${settings.ignoredSelectors.size}" else null,
                    onClick = {
                        onDismiss()
                        onNavigateToIgnoredSelectors?.invoke()
                    }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = stringResource(R.string.browser_settings_section_batch),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )

                Text(
                    text = stringResource(R.string.browser_settings_loop_count, settings.loopCount),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(10, 25, 50, 100, 200).forEach { preset ->
                        FilterChip(
                            selected = settings.loopCount == preset,
                            onClick = { onUpdateLoopCount(preset) },
                            label = { Text("$preset") }
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.browser_settings_delay, (settings.countdownDelayMs / 1000f).toString()),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(500L, 1000L, 1500L, 2000L, 3000L).forEach { ms ->
                        FilterChip(
                            selected = settings.countdownDelayMs == ms,
                            onClick = { onUpdateDelay(ms) },
                            label = { Text(stringResource(R.string.browser_seconds, (ms / 1000f).toString())) }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = stringResource(R.string.browser_settings_section_reading),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )

                // Auto-scroll switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.browser_settings_scroll), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(stringResource(R.string.browser_settings_scroll_note), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                    Switch(
                        colors = appSwitchColors(),
                        checked = settings.ttsAutoScroll,
                        onCheckedChange = onToggleTtsAutoScroll
                    )
                }

                // Auto-read when next chapter loads switch (default Off)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.browser_settings_read_next), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(stringResource(R.string.browser_settings_read_next_note), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                    Switch(
                        colors = appSwitchColors(),
                        checked = settings.autoReadNextChapter,
                        onCheckedChange = onToggleAutoReadNextChapter
                    )
                }

                // Auto-start TTS switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.browser_settings_auto_start), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(stringResource(R.string.browser_settings_auto_start_note), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                    Switch(
                        colors = appSwitchColors(),
                        checked = settings.ttsAutoStart,
                        onCheckedChange = onToggleTtsAutoStart
                    )
                }

                // Auto-next on scroll bottom
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.browser_settings_next_scroll),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = stringResource(R.string.browser_settings_next_scroll_note),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                    Switch(
                        colors = appSwitchColors(),
                        checked = settings.autoClickOnScroll,
                        onCheckedChange = onToggleAutoClickOnScroll
                    )
                }

                // Auto-next on finishing last paragraph switch (default On)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.browser_settings_next_finished),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = stringResource(R.string.browser_settings_next_finished_note),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                    Switch(
                        colors = appSwitchColors(),
                        checked = settings.autoNextOnFinishedPage,
                        onCheckedChange = onToggleAutoNextOnFinishedPage
                    )
                }

                // Prevent redirects by default
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.browser_settings_redirects),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = stringResource(R.string.browser_settings_redirects_note),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                    Switch(
                        colors = appSwitchColors(),
                        checked = settings.defaultPreventRedirects,
                        onCheckedChange = onToggleDefaultPreventRedirects
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = stringResource(R.string.browser_settings_section_toolbar),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )

                BrowserSettingsNavCard(
                    icon = Icons.Default.DragHandle,
                    title = stringResource(R.string.browser_settings_reorder),
                    subtitle = stringResource(R.string.browser_settings_reorder_note),
                    onClick = {
                        onDismiss()
                        onNavigateToReorderButtons?.invoke()
                    }
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = MaterialTheme.shapes.small) {
                Text(stringResource(R.string.common_done))
            }
        },
        dismissButton = {
            TextButton(onClick = onResetDefaults, shape = MaterialTheme.shapes.small) {
                Text(stringResource(R.string.common_reset_defaults), color = MaterialTheme.colorScheme.error)
            }
        }
    )
}

@Composable
fun BrowserSettingsNavCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    onClick: () -> Unit
) {
    Surface(
        border = hairlineBorder(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (badge != null) {
                Surface(
                    border = hairlineBorder(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    modifier = Modifier.padding(horizontal = 6.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
