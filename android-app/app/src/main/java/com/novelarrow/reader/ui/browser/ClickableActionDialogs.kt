package com.novelarrow.reader.ui.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.novelarrow.reader.data.model.BrowserNavbarShortcut
import com.novelarrow.reader.data.model.NextChapterSelectorRule
import com.novelarrow.reader.theme.appSwitchColors
import com.novelarrow.reader.theme.hairlineBorder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClickableActionSheet(
    element: ClickableElement,
    currentDomain: String,
    onAddNextRule: (NextChapterSelectorRule) -> Unit,
    onChooseShortcut: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Configure Clickable Target",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = element.text.ifBlank { element.selector },
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = element.selector,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    )
                }
            }

            // Option 1: Add as Next Chapter Selector
            OutlinedCard(
                onClick = {
                    val newRule = NextChapterSelectorRule(
                        name = element.text.take(30).ifBlank { "Next Chapter" },
                        selector = element.selector,
                        domain = currentDomain,
                        enabled = true
                    )
                    onAddNextRule(newRule)
                    onDismiss()
                },
                border = hairlineBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Mouse,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            "Add to Next Chapter Selectors",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            "Auto-clicks this button during reading & batch scraping (bound to ${currentDomain.ifBlank { "current site" }})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Option 2: Add as Navbar Shortcut Button
            OutlinedCard(
                onClick = onChooseShortcut,
                border = hairlineBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            "Add Shortcut to Browser Navbar",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            "Places a dedicated one-tap button in top bar when visiting ${currentDomain.ifBlank { "this site" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NavbarShortcutDialog(
    element: ClickableElement,
    currentDomain: String,
    onCreate: (BrowserNavbarShortcut) -> Unit,
    onDismiss: () -> Unit
) {
    var shortcutName by remember { mutableStateOf(element.text.take(20).ifBlank { "Button" }) }
    var selectedIcon by remember { mutableStateOf("Mouse") }
    var isDomainScoped by remember { mutableStateOf(currentDomain.isNotBlank()) }

    val iconOptions = listOf(
        "Mouse" to Icons.Default.Mouse,
        "Next" to Icons.Default.SkipNext,
        "Star" to Icons.Default.Star,
        "Play" to Icons.Default.PlayArrow,
        "Link" to Icons.Default.Link,
        "Bookmark" to Icons.Default.Bookmark,
        "Code" to Icons.Default.Code
    )

    Dialog(onDismissRequest = onDismiss) {
        Card(
            border = hairlineBorder(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Create Navbar Shortcut",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )

                OutlinedTextField(
                    value = shortcutName,
                    onValueChange = { shortcutName = it },
                    label = { Text("Button Label / Tooltip") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    "Choose Navbar Icon:",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    iconOptions.forEach { (name, icon) ->
                        val isSelected = selectedIcon == name
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .width(68.dp)
                                .clickable { selectedIcon = name }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = name,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bound to this site only", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (isDomainScoped && currentDomain.isNotBlank()) "Visible on $currentDomain" else "Visible globally across all websites",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        colors = appSwitchColors(),
                        checked = isDomainScoped,
                        onCheckedChange = { isDomainScoped = it }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss, shape = MaterialTheme.shapes.small) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = {
                        val shortcut = BrowserNavbarShortcut(
                            name = shortcutName.trim().ifBlank { "Shortcut" },
                            selector = element.selector,
                            iconName = selectedIcon,
                            domain = if (isDomainScoped) currentDomain else "",
                            enabled = true
                        )
                        onCreate(shortcut)
                    }, shape = MaterialTheme.shapes.small) {
                        Text("Create & View")
                    }
                }
            }
        }
    }
}
