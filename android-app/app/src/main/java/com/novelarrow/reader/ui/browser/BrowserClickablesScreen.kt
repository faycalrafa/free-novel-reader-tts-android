package com.novelarrow.reader.ui.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.BrowserNavbarShortcut
import com.novelarrow.reader.data.model.NextChapterSelectorRule
import com.novelarrow.reader.theme.hairlineBorder
import com.novelarrow.reader.theme.ltr
import java.util.UUID

data class ClickableElement(
    val id: String = UUID.randomUUID().toString(),
    val selector: String,
    val text: String,
    val tagName: String,
    val href: String = ""
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrowserClickablesScreen(
    clickables: List<ClickableElement>,
    currentUrl: String,
    onAddNextRule: (NextChapterSelectorRule) -> Unit,
    onAddNavbarShortcut: (BrowserNavbarShortcut) -> Unit,
    onOpenShortcutsManager: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedClickable by remember { mutableStateOf<ClickableElement?>(null) }
    var showActionSheet by remember { mutableStateOf(false) }
    var showShortcutDialog by remember { mutableStateOf(false) }

    val currentDomain = remember(currentUrl) {
        try {
            java.net.URI(currentUrl).host.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    val filteredList = remember(clickables, searchQuery) {
        if (searchQuery.isBlank()) clickables
        else {
            val q = searchQuery.trim().lowercase()
            clickables.filter {
                it.text.lowercase().contains(q) ||
                        it.selector.lowercase().contains(q) ||
                        it.tagName.lowercase().contains(q) ||
                        it.href.lowercase().contains(q)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            border = hairlineBorder(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    decorationBox = { innerTextField ->
                                        Box(contentAlignment = Alignment.CenterStart) {
                                            if (searchQuery.isEmpty()) {
                                                Text(
                                                    stringResource(R.string.clickables_search),
                                                    fontSize = 13.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.common_clear), modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    IconButton(onClick = onOpenShortcutsManager) {
                        Icon(Icons.Default.Star, contentDescription = stringResource(R.string.shortcuts_manage))
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.clickables_found, filteredList.size),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.clickables_tap),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (filteredList.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank()) stringResource(R.string.clickables_no_match) else stringResource(R.string.clickables_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(filteredList, key = { it.id }) { item ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        border = hairlineBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedClickable = item
                                showActionSheet = true
                            }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = when (item.tagName) {
                                        "a" -> MaterialTheme.colorScheme.primaryContainer
                                        "button" -> MaterialTheme.colorScheme.secondaryContainer
                                        else -> MaterialTheme.colorScheme.tertiaryContainer
                                    }
                                ) {
                                    Text(
                                        text = item.tagName.uppercase(),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = item.text.ifBlank { stringResource(R.string.clickables_no_text) },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = item.selector,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                ).ltr(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (item.href.isNotBlank()) {
                                Text(
                                    text = item.href,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp).ltr(),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    // Modal Sheet: Action options for selected clickable
    if (showActionSheet && selectedClickable != null) {
        ClickableActionSheet(
            element = selectedClickable!!,
            currentDomain = currentDomain,
            onAddNextRule = onAddNextRule,
            onChooseShortcut = {
                showActionSheet = false
                showShortcutDialog = true
            },
            onDismiss = {
                showActionSheet = false
                selectedClickable = null
            }
        )
    }

    // Dialog: Configure Navbar Shortcut
    if (showShortcutDialog && selectedClickable != null) {
        NavbarShortcutDialog(
            element = selectedClickable!!,
            currentDomain = currentDomain,
            onCreate = { shortcut ->
                onAddNavbarShortcut(shortcut)
                showShortcutDialog = false
                selectedClickable = null
                onOpenShortcutsManager()
            },
            onDismiss = {
                showShortcutDialog = false
                selectedClickable = null
            }
        )
    }
}

fun getIconVectorForName(iconName: String): ImageVector {
    return when (iconName) {
        "Next" -> Icons.Default.SkipNext
        "Star" -> Icons.Default.Star
        "Play" -> Icons.Default.PlayArrow
        "Link" -> Icons.Default.Link
        "Bookmark" -> Icons.Default.Bookmark
        "Code" -> Icons.Default.Code
        else -> Icons.Default.Mouse
    }
}
