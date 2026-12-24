package com.novelarrow.reader.ui.browser

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.novelarrow.reader.R
import com.novelarrow.reader.theme.hairlineBorder

@Composable
fun BrowserOverflowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    overflowedVisibleItems: List<TopBarActionItem>,
    onReorderButtonsClicked: () -> Unit,
    onHistoryClicked: () -> Unit,
    onDownloadsClicked: () -> Unit = {},
    preventRedirects: Boolean = true,
    onTogglePreventRedirects: () -> Unit = {},
    onInspectClickables: () -> Unit,
    onManageShortcuts: () -> Unit,
    onRawCodeClicked: () -> Unit,
    onNextSelectorClicked: (() -> Unit)? = null,
    onIgnoredSelectorsClicked: (() -> Unit)? = null,
    onExtensionsClicked: () -> Unit,
    onSettingsClicked: () -> Unit,
    onDevLogsClicked: (() -> Unit)? = null
) {
    DropdownMenu(
        border = hairlineBorder(),
        shadowElevation = 0.dp,
        expanded = expanded,
        onDismissRequest = onDismissRequest
    ) {
        // Overflowed primary buttons (positions 9+)
        if (overflowedVisibleItems.isNotEmpty()) {
            overflowedVisibleItems.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.label()) },
                    leadingIcon = {
                        Icon(
                            item.icon,
                            contentDescription = null,
                            tint = item.tint ?: MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        onDismissRequest()
                        item.onClick()
                    }
                )
            }
            HorizontalDivider()
        }

        // Dedicated Reorder Buttons option
        DropdownMenuItem(
            text = { Text(stringResource(R.string.browser_menu_reorder)) },
            leadingIcon = {
                Icon(
                    Icons.Default.DragHandle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            },
            onClick = {
                onDismissRequest()
                onReorderButtonsClicked()
            }
        )

        // History option
        DropdownMenuItem(
            text = { Text(stringResource(R.string.reader_browsing_history)) },
            leadingIcon = {
                Icon(
                    Icons.Default.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            },
            onClick = {
                onDismissRequest()
                onHistoryClicked()
            }
        )

        // Downloads option
        DropdownMenuItem(
            text = { Text(stringResource(R.string.browser_menu_downloads)) },
            leadingIcon = {
                Icon(
                    Icons.Default.CloudDownload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            },
            onClick = {
                onDismissRequest()
                onDownloadsClicked()
            }
        )

        DropdownMenuItem(
            text = { Text(if (preventRedirects) stringResource(R.string.browser_menu_redirects_on) else stringResource(R.string.browser_menu_redirects_off)) },
            leadingIcon = {
                Icon(
                    Icons.Default.Security,
                    contentDescription = null,
                    tint = if (preventRedirects) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(20.dp)
                )
            },
            onClick = {
                onDismissRequest()
                onTogglePreventRedirects()
            }
        )

        HorizontalDivider()

        // Secondary browser features
        DropdownMenuItem(
            text = { Text(stringResource(R.string.browser_button_inspect)) },
            leadingIcon = {
                Icon(
                    Icons.Default.FindInPage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            },
            onClick = {
                onDismissRequest()
                onInspectClickables()
            }
        )

        DropdownMenuItem(
            text = { Text(stringResource(R.string.browser_menu_shortcuts)) },
            leadingIcon = {
                Icon(
                    Icons.Default.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
            },
            onClick = {
                onDismissRequest()
                onManageShortcuts()
            }
        )

        DropdownMenuItem(
            text = { Text(stringResource(R.string.browser_menu_html)) },
            leadingIcon = {
                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(20.dp))
            },
            onClick = {
                onDismissRequest()
                onRawCodeClicked()
            }
        )

        if (onNextSelectorClicked != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.browser_menu_next)) },
                leadingIcon = {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(20.dp))
                },
                onClick = {
                    onDismissRequest()
                    onNextSelectorClicked()
                }
            )
        }

        if (onIgnoredSelectorsClicked != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.browser_menu_ignored)) },
                leadingIcon = {
                    Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(20.dp))
                },
                onClick = {
                    onDismissRequest()
                    onIgnoredSelectorsClicked()
                }
            )
        }

        DropdownMenuItem(
            text = { Text(stringResource(R.string.browser_button_extensions)) },
            leadingIcon = {
                Icon(
                    Icons.Default.Extension,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            },
            onClick = {
                onDismissRequest()
                onExtensionsClicked()
            }
        )

        DropdownMenuItem(
            text = { Text(stringResource(R.string.browser_settings)) },
            leadingIcon = {
                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(20.dp))
            },
            onClick = {
                onDismissRequest()
                onSettingsClicked()
            }
        )

        if (onDevLogsClicked != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.reader_dev_logs)) },
                leadingIcon = {
                    Icon(
                        Icons.Default.BugReport,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                },
                onClick = {
                    onDismissRequest()
                    onDevLogsClicked()
                }
            )
        }
    }
}
