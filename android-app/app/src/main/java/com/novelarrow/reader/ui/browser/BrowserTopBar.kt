package com.novelarrow.reader.ui.browser

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.BrowserNavbarShortcut
import com.novelarrow.reader.data.model.CustomToolbarButton
import com.novelarrow.reader.theme.ltr
import com.novelarrow.reader.theme.panelEdge
import com.novelarrow.reader.util.AppLogger
import java.net.URI

private const val TAG = "BrowserTopBar"

/** The built-in downloader script registers its button with a fixed English title. Null for any other button. */
@StringRes
internal fun builtInScriptButtonTitle(button: CustomToolbarButton): Int? =
    if (button.id == "multi_download" && button.title == "Batch Download Loop") R.string.browser_button_batch else null

/**
 * Top Toolbar cleanly divided into 2 well-spaced rows:
 * Row 1: App Back button, Full-width URL bar with Clear & Go
 * Row 2: Clean action row: Back, Forward, Reload, Reading Mode, Multi Download, Single Download, Auto Clicker, Start TTS + Domain Shortcuts + 3-Dot Overflow Menu
 */
@Composable
fun BrowserTopBar(
    inputUrl: String,
    isLoading: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isLiveReading: Boolean,
    isDownloading: Boolean,
    isReaderMode: Boolean,
    totalParagraphs: Int,
    currentParagraphIndex: Int,
    currentUrl: String,
    navbarShortcuts: List<BrowserNavbarShortcut>,
    onBackClicked: () -> Unit,
    onForwardClicked: () -> Unit,
    onReloadClicked: () -> Unit,
    onReadingModeClicked: () -> Unit,
    onLoopClicked: () -> Unit,
    onSaveFrozenHtmlClicked: () -> Unit,
    onNextChapterClicked: () -> Unit,
    onLiveReadClicked: () -> Unit,
    onSeekParagraph: (Int) -> Unit,
    onTriggerShortcut: (String) -> Unit,
    onInspectClickables: () -> Unit,
    onManageShortcuts: () -> Unit,
    onRawCodeClicked: () -> Unit,
    onNextSelectorClicked: (() -> Unit)? = null,
    onIgnoredSelectorsClicked: (() -> Unit)? = null,
    onExtensionsClicked: () -> Unit,
    onSettingsClicked: () -> Unit,
    onDevLogsClicked: (() -> Unit)? = null,
    onUrlChanged: (String) -> Unit,
    onUrlSubmitted: (String) -> Unit,
    onOpenDrawer: () -> Unit,
    toolbarButtonOrder: List<String> = emptyList(),
    customButtons: List<CustomToolbarButton> = emptyList(),
    onCustomButtonClicked: (String) -> Unit = {},
    onReorderButtonsClicked: () -> Unit = {},
    onHistoryClicked: () -> Unit = {},
    onDownloadsClicked: () -> Unit = {},
    preventRedirects: Boolean = true,
    onTogglePreventRedirects: () -> Unit = {}
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .panelEdge()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            // ROW 1: Full-width URL bar with Drawer Menu button and Clear/Go buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        Icons.Default.Menu,
                        contentDescription = stringResource(R.string.common_library_menu),
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            MaterialTheme.colorScheme.surfaceContainer,
                            shape = MaterialTheme.shapes.large
                        )
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))

                    TextField(
                        value = inputUrl,
                        onValueChange = onUrlChanged,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = {
                            Text(
                                stringResource(R.string.browser_address_hint),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = { onUrlSubmitted(inputUrl) }
                        ),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp).ltr()
                    )

                    if (inputUrl.isNotBlank()) {
                        IconButton(
                            onClick = { onUrlChanged("") },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.common_clear), modifier = Modifier.size(14.dp))
                        }
                    }

                    IconButton(
                        onClick = { onUrlSubmitted(inputUrl) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.browser_go),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // ROW 2: Clean action toolbar with 3-dot overflow menu for small screens & extra options
            val currentDomain = remember(currentUrl) {
                try {
                    URI(currentUrl).host.orEmpty().lowercase()
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Failed to parse URI host for $currentUrl: ${e.message}", e)
                    ""
                }
            }

            val activeShortcuts = remember(navbarShortcuts, currentDomain) {
                navbarShortcuts.filter { sc ->
                    sc.enabled && (sc.domain.isBlank() || (currentDomain.isNotBlank() && currentDomain.contains(sc.domain.trim().lowercase())))
                }
            }

            val primaryColor = MaterialTheme.colorScheme.primary
            val primaryContainerColor = MaterialTheme.colorScheme.primaryContainer
            val secondaryColor = MaterialTheme.colorScheme.secondary

            val allAvailableMap = remember(
                canGoBack,
                canGoForward,
                isReaderMode,
                isDownloading,
                isLiveReading,
                customButtons,
                activeShortcuts,
                primaryColor,
                primaryContainerColor,
                secondaryColor
            ) {
                val map = mutableMapOf<String, TopBarActionItem>()
                map["tts"] = TopBarActionItem(
                    id = "tts",
                    titleRes = R.string.browser_button_tts,
                    icon = Icons.Default.Headphones,
                    tint = if (isLiveReading) primaryColor else null,
                    background = if (isLiveReading) primaryContainerColor else Color.Transparent,
                    onClick = onLiveReadClicked
                )
                map["reader_mode"] = TopBarActionItem(
                    id = "reader_mode",
                    titleRes = if (isReaderMode) R.string.browser_button_reader_exit else R.string.browser_button_reader,
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    tint = if (isReaderMode) primaryColor else null,
                    background = if (isReaderMode) primaryContainerColor else Color.Transparent,
                    onClick = onReadingModeClicked
                )
                map["auto_clicker"] = TopBarActionItem(
                    id = "auto_clicker",
                    titleRes = R.string.browser_button_next,
                    icon = Icons.Default.Mouse,
                    onClick = onNextChapterClicked
                )
                map["multi_download"] = TopBarActionItem(
                    id = "multi_download",
                    titleRes = R.string.browser_button_batch,
                    icon = Icons.Default.CloudDownload,
                    tint = if (isDownloading) primaryColor else null,
                    background = if (isDownloading) primaryContainerColor else Color.Transparent,
                    onClick = onLoopClicked
                )
                map["loop"] = map["multi_download"]!!
                map["reload"] = TopBarActionItem(
                    id = "reload",
                    titleRes = R.string.browser_button_reload,
                    icon = Icons.Default.Refresh,
                    onClick = onReloadClicked
                )
                map["forward"] = TopBarActionItem(
                    id = "forward",
                    titleRes = R.string.browser_button_forward,
                    icon = Icons.AutoMirrored.Filled.NavigateNext,
                    enabled = canGoForward,
                    onClick = onForwardClicked
                )
                map["back"] = TopBarActionItem(
                    id = "back",
                    titleRes = R.string.browser_button_back,
                    icon = Icons.AutoMirrored.Filled.NavigateBefore,
                    enabled = canGoBack,
                    onClick = onBackClicked
                )
                map["save"] = TopBarActionItem(
                    id = "save",
                    titleRes = R.string.browser_button_save,
                    icon = Icons.Default.Save,
                    onClick = onSaveFrozenHtmlClicked
                )
                map["extensions"] = TopBarActionItem(
                    id = "extensions",
                    titleRes = R.string.browser_button_extensions,
                    icon = Icons.Default.Extension,
                    tint = primaryColor,
                    onClick = onExtensionsClicked
                )
                map["inspect_clickables"] = TopBarActionItem(
                    id = "inspect_clickables",
                    titleRes = R.string.browser_button_inspect,
                    icon = Icons.Default.FindInPage,
                    tint = primaryColor,
                    onClick = onInspectClickables
                )
                map["downloads"] = TopBarActionItem(
                    id = "downloads",
                    titleRes = R.string.browser_button_downloads,
                    icon = Icons.Default.CloudDownload,
                    tint = primaryColor,
                    onClick = onDownloadsClicked
                )

                customButtons.forEach { btn ->
                    map[btn.id] = TopBarActionItem(
                        id = btn.id,
                        titleRes = builtInScriptButtonTitle(btn),
                        title = btn.title,
                        icon = resolveToolbarIcon(btn.icon),
                        tint = primaryColor,
                        onClick = { onCustomButtonClicked(btn.id) }
                    )
                }

                activeShortcuts.forEach { sc ->
                    val scId = "shortcut_${sc.id}"
                    map[scId] = TopBarActionItem(
                        id = scId,
                        title = sc.name,
                        icon = getShortcutIcon(sc.iconName),
                        tint = secondaryColor,
                        onClick = { onTriggerShortcut(sc.selector) }
                    )
                }
                map
            }

            val effectiveOrder = remember(toolbarButtonOrder) {
                if (toolbarButtonOrder.isEmpty()) DEFAULT_TOOLBAR_BUTTON_ORDER else toolbarButtonOrder
            }

            val orderedButtons = remember(allAvailableMap, effectiveOrder) {
                val list = mutableListOf<TopBarActionItem>()
                val seen = mutableSetOf<String>()
                effectiveOrder.forEach { id ->
                    val actualId = if (id == "loop") "multi_download" else id
                    allAvailableMap[actualId]?.let {
                        if (seen.add(it.id)) list.add(it)
                    }
                }
                allAvailableMap.values.forEach { item ->
                    if (item.id != "loop" && seen.add(item.id)) list.add(item)
                }
                list
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
            ) {
                val buttonWidth = 36.dp
                val overflowMenuWidth = 38.dp
                val screenFit = ((maxWidth - overflowMenuWidth) / buttonWidth).toInt().coerceAtLeast(1)
                val maxDirectFit = minOf(8, screenFit)

                val directlyShownItems = if (orderedButtons.size <= maxDirectFit) {
                    orderedButtons
                } else {
                    orderedButtons.take(maxDirectFit)
                }

                val overflowedVisibleItems = if (orderedButtons.size <= maxDirectFit) {
                    emptyList()
                } else {
                    orderedButtons.drop(maxDirectFit)
                }

                var showMenu by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        directlyShownItems.reversed().forEach { item ->
                            IconButton(
                                onClick = item.onClick,
                                enabled = item.enabled,
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(item.background, shape = MaterialTheme.shapes.small)
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label(),
                                    tint = item.tint ?: (if (item.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.browser_more),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        BrowserOverflowMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            overflowedVisibleItems = overflowedVisibleItems,
                            onReorderButtonsClicked = onReorderButtonsClicked,
                            onHistoryClicked = onHistoryClicked,
                            onDownloadsClicked = onDownloadsClicked,
                            preventRedirects = preventRedirects,
                            onTogglePreventRedirects = onTogglePreventRedirects,
                            onInspectClickables = onInspectClickables,
                            onManageShortcuts = onManageShortcuts,
                            onRawCodeClicked = onRawCodeClicked,
                            onNextSelectorClicked = onNextSelectorClicked,
                            onIgnoredSelectorsClicked = onIgnoredSelectorsClicked,
                            onExtensionsClicked = onExtensionsClicked,
                            onSettingsClicked = onSettingsClicked,
                            onDevLogsClicked = onDevLogsClicked
                        )
                    }
                }
            }
        }
    }
}
