package com.novelarrow.reader.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.PronunciationRule
import com.novelarrow.reader.data.model.PronunciationScopeType
import com.novelarrow.reader.theme.appSwitchColors
import com.novelarrow.reader.theme.hairlineBorder
import com.novelarrow.reader.theme.ltr

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PronunciationRuleDialog(
    initialRule: PronunciationRule? = null,
    onDismiss: () -> Unit,
    onSave: (PronunciationRule) -> Unit
) {
    var fromText by remember { mutableStateOf(initialRule?.from ?: "") }
    var toText by remember { mutableStateOf(initialRule?.to ?: "") }
    var exactMatch by remember { mutableStateOf(initialRule?.exactMatch ?: true) }
    var scopeType by remember { mutableStateOf(initialRule?.scopeType ?: PronunciationScopeType.GLOBAL) }
    var scopePattern by remember { mutableStateOf(initialRule?.scopePattern ?: "") }
    var scopeDropdownExpanded by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            border = hairlineBorder(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    text = if (initialRule == null) stringResource(R.string.settings_pronunciation_new) else stringResource(R.string.settings_pronunciation_edit),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Original Text (From)
                OutlinedTextField(
                    value = fromText,
                    onValueChange = { fromText = it },
                    label = { Text(stringResource(R.string.settings_pronunciation_from)) },
                    placeholder = { Text(stringResource(R.string.settings_pronunciation_from_example)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Replacement Text (To)
                OutlinedTextField(
                    value = toText,
                    onValueChange = { toText = it },
                    label = { Text(stringResource(R.string.settings_pronunciation_to)) },
                    placeholder = { Text(stringResource(R.string.settings_pronunciation_to_example)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Match mode: Exact Word vs Substring
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_exact_boundary), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            if (exactMatch) stringResource(R.string.settings_pronunciation_exact_on) else stringResource(R.string.settings_pronunciation_exact_off),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        colors = appSwitchColors(),
                        checked = exactMatch,
                        onCheckedChange = { exactMatch = it }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Scope Selector
                Text(stringResource(R.string.settings_pronunciation_scope), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                Spacer(modifier = Modifier.height(6.dp))

                ExposedDropdownMenuBox(
                    expanded = scopeDropdownExpanded,
                    onExpandedChange = { scopeDropdownExpanded = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = when (scopeType) {
                            PronunciationScopeType.GLOBAL -> stringResource(R.string.settings_pronunciation_global)
                            PronunciationScopeType.FOLDER -> stringResource(R.string.settings_pronunciation_folder)
                            PronunciationScopeType.URL_PATTERN -> stringResource(R.string.settings_pronunciation_url)
                        },
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = scopeDropdownExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    )

                    ExposedDropdownMenu(
                        border = hairlineBorder(),
                        shadowElevation = 0.dp,
                        expanded = scopeDropdownExpanded,
                        onDismissRequest = { scopeDropdownExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings_pronunciation_global_option)) },
                            onClick = {
                                scopeType = PronunciationScopeType.GLOBAL
                                scopeDropdownExpanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings_pronunciation_folder_option)) },
                            onClick = {
                                scopeType = PronunciationScopeType.FOLDER
                                scopeDropdownExpanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings_pronunciation_url_option)) },
                            onClick = {
                                scopeType = PronunciationScopeType.URL_PATTERN
                                scopeDropdownExpanded = false
                            }
                        )
                    }
                }

                // Scope pattern input field (visible only if FOLDER or URL_PATTERN)
                if (scopeType != PronunciationScopeType.GLOBAL) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = scopePattern,
                        onValueChange = { scopePattern = it },
                        label = {
                            Text(
                                if (scopeType == PronunciationScopeType.FOLDER) stringResource(R.string.settings_pronunciation_folder_pattern)
                                else stringResource(R.string.settings_pronunciation_url_pattern)
                            )
                        },
                        placeholder = {
                            Text(
                                stringResource(
                                    R.string.common_example,
                                    if (scopeType == PronunciationScopeType.FOLDER) "/Novels/*" else "*wuxiaworld.com*"
                                )
                            )
                        },
                        textStyle = LocalTextStyle.current.let {
                            if (scopeType == PronunciationScopeType.URL_PATTERN) it.ltr() else it
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Actions wrapped in FlowRow to prevent squashing on small screens
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onDismiss, shape = MaterialTheme.shapes.small) {
                        Text(stringResource(R.string.common_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (fromText.isNotBlank() && toText.isNotBlank()) {
                                val newOrUpdated = (initialRule ?: PronunciationRule(
                                    from = fromText.trim(),
                                    to = toText.trim()
                                )).copy(
                                    from = fromText.trim(),
                                    to = toText.trim(),
                                    exactMatch = exactMatch,
                                    scopeType = scopeType,
                                    scopePattern = if (scopeType == PronunciationScopeType.GLOBAL) "" else scopePattern.trim()
                                )
                                onSave(newOrUpdated)
                            }
                        },
                        enabled = fromText.isNotBlank() && toText.isNotBlank(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(stringResource(R.string.settings_pronunciation_save))
                    }
                }
            }
        }
    }
}
