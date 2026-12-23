package com.novelarrow.reader.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.novelarrow.reader.data.model.NextChapterSelectorRule
import com.novelarrow.reader.theme.LocalAppTokens
import com.novelarrow.reader.theme.appSwitchColors
import com.novelarrow.reader.theme.hairlineBorder
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NextSelectorRuleDialog(
    initialRule: NextChapterSelectorRule?,
    onDismiss: () -> Unit,
    onSave: (NextChapterSelectorRule) -> Unit
) {
    var name by remember { mutableStateOf(initialRule?.name ?: "") }
    var selector by remember { mutableStateOf(initialRule?.selector ?: "") }
    var domain by remember { mutableStateOf(initialRule?.domain ?: "") }
    var enabled by remember { mutableStateOf(initialRule?.enabled ?: true) }

    val presets = remember {
        listOf(
            "button[title*=\"Next Chapter\"], a[title*=\"Next Chapter\"]",
            "button[title*=\"Next chapter\"], a[title*=\"Next chapter\"]",
            "#next_chap, .next-chap, .next-chapter",
            ".btn-next, a.next, a[rel=\"next\"]",
            ".chapter-next a, #next-chapter, .nav-next a",
            ".nav-links .nav-next a, .next a"
        )
    }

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
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (initialRule != null) "Edit Next Selector Rule" else "New Next Selector Rule",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Rule Name / Label") },
                    placeholder = { Text("e.g. NovelBin Next Button") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = selector,
                    onValueChange = { selector = it },
                    label = { Text("CSS Selector") },
                    placeholder = { Text("e.g. #next_chap, .btn-next") },
                    minLines = 2,
                    maxLines = 4,
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Presets (tap to insert):",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = LocalAppTokens.current.codeBackground,
                            modifier = Modifier.clickable { selector = preset }
                        ) {
                            Text(
                                text = preset.take(24) + "...",
                                color = LocalAppTokens.current.codeText,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = it.trim() },
                    label = { Text("Domain / Hostname (Empty = Global)") },
                    placeholder = { Text("e.g. novelbin.me or wuxiaworld.eu") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enabled", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = enabled, onCheckedChange = { enabled = it }, colors = appSwitchColors())
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss, shape = MaterialTheme.shapes.small) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        shape = MaterialTheme.shapes.small,
                        onClick = {
                            if (selector.isNotBlank()) {
                                onSave(
                                    NextChapterSelectorRule(
                                        id = initialRule?.id ?: UUID.randomUUID().toString(),
                                        name = name.trim().ifBlank { selector.trim().take(30) },
                                        selector = selector.trim(),
                                        domain = domain.trim(),
                                        enabled = enabled
                                    )
                                )
                            }
                        },
                        enabled = selector.isNotBlank()
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }
}
