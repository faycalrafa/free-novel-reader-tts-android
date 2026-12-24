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
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.SkipRule
import com.novelarrow.reader.theme.hairlineBorder
import java.util.UUID

@Composable
internal fun SkipRuleEditDialog(
    initialRule: SkipRule?,
    section: SkipTargetSection,
    onDismiss: () -> Unit,
    onSave: (SkipRule) -> Unit
) {
    var textValue by remember { mutableStateOf(initialRule?.text ?: "") }
    var exactMatch by remember { mutableStateOf(initialRule?.exactMatch ?: false) }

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
                    text = stringResource(
                        when {
                            section == SkipTargetSection.HEADER && isEditing -> R.string.settings_skips_header_edit
                            section == SkipTargetSection.HEADER -> R.string.settings_skips_header_new
                            isEditing -> R.string.settings_skips_footer_edit
                            else -> R.string.settings_skips_footer_new
                        }
                    ),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                )

                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it },
                    label = { Text(stringResource(R.string.settings_skips_phrase)) },
                    placeholder = {
                        Text(
                            if (section == SkipTargetSection.HEADER) stringResource(R.string.settings_skips_header_example)
                            else stringResource(R.string.settings_skips_footer_example)
                        )
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = exactMatch,
                        onCheckedChange = { exactMatch = it }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(stringResource(R.string.settings_exact_boundary), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            stringResource(R.string.settings_skips_exact_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                            if (textValue.isNotBlank()) {
                                onSave(
                                    SkipRule(
                                        id = initialRule?.id ?: UUID.randomUUID().toString(),
                                        text = textValue.trim(),
                                        exactMatch = exactMatch,
                                        enabled = initialRule?.enabled ?: true
                                    )
                                )
                            }
                        },
                        enabled = textValue.isNotBlank(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(stringResource(R.string.common_save))
                    }
                }
            }
        }
    }
}
