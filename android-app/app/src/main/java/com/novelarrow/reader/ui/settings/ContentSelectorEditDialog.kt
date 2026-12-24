package com.novelarrow.reader.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.ContentSelectorRule
import com.novelarrow.reader.data.model.PronunciationScopeType
import com.novelarrow.reader.theme.CodeTextStyle
import com.novelarrow.reader.theme.hairlineBorder
import com.novelarrow.reader.theme.ltr
import java.util.UUID

private const val SELECTOR_EXAMPLE = ".entry-content, #chapter-content, article"
private const val DOMAIN_EXAMPLE = "wuxiaworld.com"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContentSelectorEditDialog(
    initialRule: ContentSelectorRule?,
    onDismiss: () -> Unit,
    onSave: (ContentSelectorRule) -> Unit
) {
    var selectorText by remember { mutableStateOf(initialRule?.selector ?: "") }
    var scopeType by remember { mutableStateOf(initialRule?.scopeType ?: PronunciationScopeType.GLOBAL) }
    var scopePattern by remember { mutableStateOf(initialRule?.scopePattern ?: "") }

    val isEditing = initialRule != null

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            border = hairlineBorder(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = if (isEditing) stringResource(R.string.settings_content_edit) else stringResource(R.string.settings_content_new),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                )

                OutlinedTextField(
                    value = selectorText,
                    onValueChange = { selectorText = it },
                    label = { Text(stringResource(R.string.settings_css_selector)) },
                    placeholder = { Text(SELECTOR_EXAMPLE, style = CodeTextStyle) },
                    singleLine = true,
                    textStyle = CodeTextStyle.copy(fontSize = 14.sp),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = stringResource(R.string.settings_content_scope),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )

                // Scope Radio Group
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { scopeType = PronunciationScopeType.GLOBAL }
                    ) {
                        RadioButton(
                            selected = scopeType == PronunciationScopeType.GLOBAL,
                            onClick = { scopeType = PronunciationScopeType.GLOBAL }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_content_scope_all), style = MaterialTheme.typography.bodyMedium)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { scopeType = PronunciationScopeType.URL_PATTERN }
                    ) {
                        RadioButton(
                            selected = scopeType == PronunciationScopeType.URL_PATTERN,
                            onClick = { scopeType = PronunciationScopeType.URL_PATTERN }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_content_scope_site), style = MaterialTheme.typography.bodyMedium)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { scopeType = PronunciationScopeType.FOLDER }
                    ) {
                        RadioButton(
                            selected = scopeType == PronunciationScopeType.FOLDER,
                            onClick = { scopeType = PronunciationScopeType.FOLDER }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_content_scope_folder), style = MaterialTheme.typography.bodyMedium)
                    }
                }

                if (scopeType != PronunciationScopeType.GLOBAL) {
                    OutlinedTextField(
                        value = scopePattern,
                        onValueChange = { scopePattern = it },
                        label = {
                            Text(if (scopeType == PronunciationScopeType.URL_PATTERN) stringResource(R.string.settings_content_domain, DOMAIN_EXAMPLE) else stringResource(R.string.settings_content_folder))
                        },
                        textStyle = LocalTextStyle.current.let {
                            if (scopeType == PronunciationScopeType.URL_PATTERN) it.ltr() else it
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss, shape = MaterialTheme.shapes.small) {
                        Text(stringResource(R.string.common_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (selectorText.isNotBlank()) {
                                onSave(
                                    ContentSelectorRule(
                                        id = initialRule?.id ?: UUID.randomUUID().toString(),
                                        selector = selectorText.trim(),
                                        enabled = initialRule?.enabled ?: true,
                                        scopeType = scopeType,
                                        scopePattern = scopePattern.trim()
                                    )
                                )
                            }
                        },
                        enabled = selectorText.isNotBlank(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(stringResource(R.string.common_save))
                    }
                }
            }
        }
    }
}
