package com.novelarrow.reader.ui.browser

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.CustomToolbarButton
import com.novelarrow.reader.data.model.BrowserNavbarShortcut
import com.novelarrow.reader.theme.hairlineBorder

data class ReorderableToolbarItem(
    val id: String,
    val icon: ImageVector,
    /** Null for a button of a page or of the user, which has its own [title]. */
    @StringRes val titleRes: Int? = null,
    val title: String = "",
    val isCustom: Boolean = false
)

val DEFAULT_TOOLBAR_BUTTON_ORDER = listOf(
    "tts",
    "reader_mode",
    "auto_clicker",
    "multi_download",
    "reload",
    "forward",
    "back",
    "save",
    "extensions",
    "inspect_clickables"
)

fun resolveToolbarIcon(name: String): ImageVector {
    return when (name.lowercase().trim()) {
        "clouddownload", "cloud_download", "download", "multi_download" -> Icons.Default.CloudDownload
        "headphones", "tts", "listen" -> Icons.Default.Headphones
        "menubook", "menu_book", "reader_mode", "read" -> Icons.AutoMirrored.Filled.MenuBook
        "mouse", "auto_clicker", "clicker" -> Icons.Default.Mouse
        "refresh", "reload" -> Icons.Default.Refresh
        "chevronleft", "chevron_left", "back" -> Icons.AutoMirrored.Filled.NavigateBefore
        "chevronright", "chevron_right", "forward" -> Icons.AutoMirrored.Filled.NavigateNext
        "save", "save_chapter" -> Icons.Default.Save
        "extension", "extensions", "userscripts" -> Icons.Default.Extension
        "findinpage", "find_in_page", "inspect_clickables" -> Icons.Default.FindInPage
        else -> Icons.Default.Extension
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserReorderButtonsScreen(
    currentOrder: List<String>,
    customButtons: List<CustomToolbarButton> = emptyList(),
    shortcuts: List<BrowserNavbarShortcut> = emptyList(),
    onOrderChanged: (List<String>) -> Unit,
    onNavigateBack: () -> Unit
) {
    // Resolve full list of all available buttons
    val allStandardItems = remember {
        listOf(
            ReorderableToolbarItem("tts", Icons.Default.Headphones, R.string.browser_button_tts),
            ReorderableToolbarItem("reader_mode", Icons.AutoMirrored.Filled.MenuBook, R.string.browser_button_reader),
            ReorderableToolbarItem("auto_clicker", Icons.Default.Mouse, R.string.browser_button_next),
            ReorderableToolbarItem("multi_download", Icons.Default.CloudDownload, R.string.browser_button_batch),
            ReorderableToolbarItem("reload", Icons.Default.Refresh, R.string.browser_button_reload),
            ReorderableToolbarItem("forward", Icons.AutoMirrored.Filled.NavigateNext, R.string.browser_button_forward),
            ReorderableToolbarItem("back", Icons.AutoMirrored.Filled.NavigateBefore, R.string.browser_button_back),
            ReorderableToolbarItem("save", Icons.Default.Save, R.string.browser_button_save),
            ReorderableToolbarItem("extensions", Icons.Default.Extension, R.string.browser_button_extensions),
            ReorderableToolbarItem("inspect_clickables", Icons.Default.FindInPage, R.string.browser_button_inspect),
            ReorderableToolbarItem("downloads", Icons.Default.CloudDownload, R.string.browser_button_downloads)
        )
    }

    val dynamicCustomItems = remember(customButtons) {
        customButtons.map {
            ReorderableToolbarItem(
                id = it.id,
                titleRes = builtInScriptButtonTitle(it),
                title = it.title,
                icon = resolveToolbarIcon(it.icon),
                isCustom = true
            )
        }
    }

    val shortcutItems = remember(shortcuts) {
        shortcuts.map {
            ReorderableToolbarItem(
                id = "shortcut_${it.id}",
                title = it.name,
                icon = resolveToolbarIcon(it.iconName),
                isCustom = true
            )
        }
    }

    val allKnownItems = remember(allStandardItems, dynamicCustomItems, shortcutItems) {
        val map = (allStandardItems + dynamicCustomItems + shortcutItems).associateBy { it.id }
        map
    }

    // Build ordered list according to user's saved preferences
    var orderedList by remember(currentOrder, allKnownItems) {
        val existing = mutableListOf<ReorderableToolbarItem>()
        val seen = mutableSetOf<String>()

        // 1. Add items matching user order
        val effectiveOrder = if (currentOrder.isEmpty()) DEFAULT_TOOLBAR_BUTTON_ORDER else currentOrder
        effectiveOrder.forEach { id ->
            allKnownItems[id]?.let {
                if (seen.add(it.id)) existing.add(it)
            }
        }

        // 2. Add any remaining items not yet in order
        allKnownItems.values.forEach { item ->
            if (seen.add(item.id)) existing.add(item)
        }

        mutableStateOf(existing.toList())
    }

    val saveOrder: (List<ReorderableToolbarItem>) -> Unit = { updated ->
        orderedList = updated
        onOrderChanged(updated.map { it.id })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.browser_menu_reorder),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    TextButton(
                        shape = MaterialTheme.shapes.small,
                        onClick = {
                            val defaultOrder = DEFAULT_TOOLBAR_BUTTON_ORDER
                            val reset = mutableListOf<ReorderableToolbarItem>()
                            val seen = mutableSetOf<String>()
                            defaultOrder.forEach { id ->
                                allKnownItems[id]?.let {
                                    if (seen.add(it.id)) reset.add(it)
                                }
                            }
                            allKnownItems.values.forEach { item ->
                                if (seen.add(item.id)) reset.add(item)
                            }
                            saveOrder(reset)
                        }
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.common_reset))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            item {
                Card(
                    border = hairlineBorder(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = stringResource(R.string.reorder_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.reorder_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            item {
                Text(
                    text = stringResource(R.string.reorder_visible),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            val navBarItems = orderedList.take(8)
            val overflowItems = orderedList.drop(8)

            itemsIndexed(navBarItems) { index, item ->
                val position = index + 1
                val positionLabel = when (position) {
                    1 -> stringResource(R.string.reorder_position_first)
                    8 -> stringResource(R.string.reorder_position_last)
                    else -> stringResource(R.string.reorder_position, position)
                }

                ToolbarReorderRow(
                    item = item,
                    positionLabel = positionLabel,
                    isFirst = index == 0,
                    isLast = index == orderedList.size - 1,
                    isOverflow = false,
                    onMoveUp = {
                        if (index > 0) {
                            val mutable = orderedList.toMutableList()
                            val tmp = mutable[index]
                            mutable[index] = mutable[index - 1]
                            mutable[index - 1] = tmp
                            saveOrder(mutable)
                        }
                    },
                    onMoveDown = {
                        if (index < orderedList.size - 1) {
                            val mutable = orderedList.toMutableList()
                            val tmp = mutable[index]
                            mutable[index] = mutable[index + 1]
                            mutable[index + 1] = tmp
                            saveOrder(mutable)
                        }
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (overflowItems.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.reorder_overflow),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                itemsIndexed(overflowItems) { subIndex, item ->
                    val actualIndex = 8 + subIndex
                    val position = actualIndex + 1
                    ToolbarReorderRow(
                        item = item,
                        positionLabel = stringResource(R.string.reorder_position_menu, position),
                        isFirst = actualIndex == 0,
                        isLast = actualIndex == orderedList.size - 1,
                        isOverflow = true,
                        onMoveUp = {
                            if (actualIndex > 0) {
                                val mutable = orderedList.toMutableList()
                                val tmp = mutable[actualIndex]
                                mutable[actualIndex] = mutable[actualIndex - 1]
                                mutable[actualIndex - 1] = tmp
                                saveOrder(mutable)
                            }
                        },
                        onMoveDown = {
                            if (actualIndex < orderedList.size - 1) {
                                val mutable = orderedList.toMutableList()
                                val tmp = mutable[actualIndex]
                                mutable[actualIndex] = mutable[actualIndex + 1]
                                mutable[actualIndex + 1] = tmp
                                saveOrder(mutable)
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ToolbarReorderRow(
    item: ReorderableToolbarItem,
    positionLabel: String,
    isFirst: Boolean,
    isLast: Boolean,
    isOverflow: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Surface(
        border = hairlineBorder(),
        shape = MaterialTheme.shapes.medium,
        color = if (isOverflow) MaterialTheme.colorScheme.surface
        else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.DragHandle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (isOverflow) MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = if (isOverflow) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.titleRes?.let { stringResource(it) } ?: item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = positionLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = if (isOverflow) MaterialTheme.colorScheme.outline
                    else MaterialTheme.colorScheme.primary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = !isFirst,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.ArrowUpward,
                        contentDescription = stringResource(R.string.reorder_up),
                        tint = if (!isFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onMoveDown,
                    enabled = !isLast,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.ArrowDownward,
                        contentDescription = stringResource(R.string.reorder_down),
                        tint = if (!isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
