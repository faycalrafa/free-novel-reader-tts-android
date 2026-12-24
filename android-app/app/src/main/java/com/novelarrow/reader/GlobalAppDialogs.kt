package com.novelarrow.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.theme.appSwitchColors
import com.novelarrow.reader.theme.dialogHairline
import com.novelarrow.reader.theme.ltr
import com.novelarrow.reader.ui.browser.BrowserViewModel
import com.novelarrow.reader.ui.common.UnifiedAudioSettingsDialog
import com.novelarrow.reader.ui.reader.ReaderUiState
import com.novelarrow.reader.ui.reader.ReaderViewModel
import com.novelarrow.reader.util.AppErrorBus

@Composable
fun GlobalAppDialogs(
    uiState: ReaderUiState,
    viewModel: ReaderViewModel,
    browserViewModel: BrowserViewModel,
    context: Context,
    prefs: SharedPreferences,
    showCssSelectorDialog: Boolean,
    onDismissCssSelectorDialog: () -> Unit,
    showGlobalAudioSettings: Boolean,
    onDismissGlobalAudioSettings: () -> Unit,
    navigateToSubScreen: (AppScreen) -> Unit,
    onOpenDevLogs: () -> Unit
) {
    if (showCssSelectorDialog) {
        NotificationCssSelectorDialog(
            initialSelector = uiState.settings.contentSelector,
            isEnabled = uiState.settings.contentSelectorEnabled,
            onSave = { selector, enabled ->
                viewModel.updateContentSelector(selector)
                viewModel.updateContentSelectorEnabled(enabled)
                browserViewModel.updateContentSelector(selector)
                Toast.makeText(context, context.getString(R.string.dialogs_selector_updated), Toast.LENGTH_SHORT).show()
            },
            onDismiss = onDismissCssSelectorDialog
        )
    }

    if (showGlobalAudioSettings) {
        UnifiedAudioSettingsDialog(
            speechRate = uiState.settings.speechRate,
            speechPitch = uiState.settings.speechPitch,
            selectedVoiceName = uiState.settings.selectedVoiceName,
            availableVoices = uiState.availableVoices,
            sleepTimerMinutes = uiState.sleepTimerMinutes,
            sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
            pronunciationRulesEnabled = uiState.settings.pronunciationRulesEnabled,
            pronunciationRules = uiState.settings.pronunciationRules,
            skipWordsEnabled = uiState.settings.skipWordsEnabled,
            skipWords = uiState.settings.skipWords,
            headerSkipRulesEnabled = uiState.settings.headerSkipEnabled,
            headerSkipRules = uiState.settings.headerSkipRules,
            footerSkipRulesEnabled = uiState.settings.footerSkipEnabled,
            footerSkipRules = uiState.settings.footerSkipRules,
            contentSelectorEnabled = uiState.settings.contentSelectorEnabled,
            contentSelector = uiState.settings.contentSelector,
            soundCuesEnabled = uiState.settings.soundCuesEnabled,
            onSpeechRateChange = { viewModel.updateSpeechRate(it) },
            onSpeechPitchChange = { viewModel.updateSpeechPitch(it) },
            onVoiceChange = { viewModel.updateVoice(it) },
            onSleepTimerChange = { viewModel.setSleepTimer(it) },
            onSoundCuesEnabledChange = { viewModel.updateSoundCuesEnabled(it) },
            onPronunciationRulesEnabledChange = { viewModel.updatePronunciationRulesEnabled(it) },
            onAddPronunciationRule = { from, to, exact -> viewModel.addPronunciationRule(from, to, exact) },
            onRemovePronunciationRule = { viewModel.removePronunciationRule(it) },
            onSkipWordsEnabledChange = { viewModel.updateSkipWordsEnabled(it) },
            onAddSkipWord = { word, exact -> viewModel.addSkipWord(word, exact) },
            onRemoveSkipWord = { viewModel.removeSkipWord(it) },
            onHeaderSkipRulesEnabledChange = { viewModel.updateHeaderSkipEnabled(it) },
            onAddHeaderSkipRule = { text, exact -> viewModel.addHeaderSkipRule(text, exact) },
            onRemoveHeaderSkipRule = { viewModel.removeHeaderSkipRule(it) },
            onFooterSkipRulesEnabledChange = { viewModel.updateFooterSkipEnabled(it) },
            onAddFooterSkipRule = { text, exact -> viewModel.addFooterSkipRule(text, exact) },
            onRemoveFooterSkipRule = { viewModel.removeFooterSkipRule(it) },
            onContentSelectorEnabledChange = { viewModel.updateContentSelectorEnabled(it) },
            onContentSelectorChange = { viewModel.updateContentSelector(it) },
            onNavigateToPronunciationRules = {
                onDismissGlobalAudioSettings()
                navigateToSubScreen(AppScreen.SETTINGS_PRONUNCIATION)
            },
            onNavigateToSkipWords = {
                onDismissGlobalAudioSettings()
                navigateToSubScreen(AppScreen.SETTINGS_SKIP_WORDS)
            },
            onNavigateToVoiceEngine = {
                onDismissGlobalAudioSettings()
                navigateToSubScreen(AppScreen.VOICE_ENGINE)
            },
            onNavigateToHeaderFooterSkips = {
                onDismissGlobalAudioSettings()
                navigateToSubScreen(AppScreen.SETTINGS_HEADER_FOOTER_SKIPS)
            },
            onNavigateToContentSelector = {
                onDismissGlobalAudioSettings()
                navigateToSubScreen(AppScreen.SETTINGS_CONTENT_SELECTOR)
            },
            onNavigateToIgnoredSelectors = {
                onDismissGlobalAudioSettings()
                navigateToSubScreen(AppScreen.SETTINGS_BROWSER_IGNORED_SELECTORS)
            },
            onDismiss = onDismissGlobalAudioSettings
        )
    }

    if (uiState.showExistingConfigsDialog && uiState.existingConfigsReport != null) {
        val report = uiState.existingConfigsReport
        AlertDialog(
            modifier = Modifier.dialogHairline(),
            onDismissRequest = { viewModel.skipExistingConfigs() },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.dialogs_restore_title))
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.dialogs_restore_found),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            report.summaryText,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Text(
                        stringResource(R.string.dialogs_restore_question),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            prefs.edit().putBoolean("has_handled_existing_configs", true).apply()
                            viewModel.restoreExistingConfigs(report)
                        },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(stringResource(R.string.dialogs_restore_confirm))
                    }
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            prefs.edit().putBoolean("has_handled_existing_configs", true).apply()
                            viewModel.refuseAndDeleteExistingConfigs(report)
                        },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(stringResource(R.string.dialogs_restore_delete), color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            prefs.edit().putBoolean("has_handled_existing_configs", true).apply()
                            viewModel.skipExistingConfigs()
                        }
                    ) {
                        Text(stringResource(R.string.dialogs_restore_skip))
                    }
                }
            },
            dismissButton = null
        )
    }

    val currentAppError by AppErrorBus.currentError.collectAsState()
    currentAppError?.let { err ->
        AlertDialog(
            modifier = Modifier.dialogHairline(),
            onDismissRequest = { AppErrorBus.dismiss() },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = err.title,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = err.message,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (!err.stackTrace.isNullOrBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 140.dp)
                        ) {
                            SelectionContainer(modifier = Modifier.padding(8.dp)) {
                                LazyColumn {
                                    item {
                                        Text(
                                            text = err.stackTrace,
                                            style = LocalTextStyle.current.ltr(),
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText(
                                "BookReader Error Log",
                                "ERROR: ${err.title}\nMessage: ${err.message}\n\nStackTrace:\n${err.stackTrace.ifBlank { "N/A" }}"
                            )
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, context.getString(R.string.dialogs_error_copied), Toast.LENGTH_SHORT).show()
                        },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.dialogs_error_copy))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                AppErrorBus.dismiss()
                                onOpenDevLogs()
                            },
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(stringResource(R.string.dialogs_error_open_logs))
                        }
                        TextButton(
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f),
                            onClick = { AppErrorBus.dismiss() }
                        ) {
                            Text(stringResource(R.string.common_dismiss))
                        }
                    }
                }
            },
            dismissButton = null
        )
    }
}

@Composable
fun NotificationCssSelectorDialog(
    initialSelector: String,
    isEnabled: Boolean,
    onSave: (selector: String, enabled: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selectorText by remember { mutableStateOf(initialSelector) }
    var enabled by remember { mutableStateOf(isEnabled) }

    AlertDialog(
        modifier = Modifier.dialogHairline(),
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.dialogs_selector_title), fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.dialogs_selector_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.dialogs_selector_enable), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    Switch(checked = enabled, onCheckedChange = { enabled = it }, colors = appSwitchColors())
                }

                OutlinedTextField(
                    value = selectorText,
                    onValueChange = { selectorText = it },
                    textStyle = LocalTextStyle.current.ltr(),
                    label = { Text(stringResource(R.string.settings_css_selector)) },
                    placeholder = { Text(stringResource(R.string.common_example, "#chapter-content, article")) },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                )

                Text(stringResource(R.string.dialogs_selector_presets), style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("#chapter-content", ".chapter-content", "article", ".entry-content").forEach { preset ->
                        FilterChip(
                            selected = selectorText == preset,
                            onClick = { selectorText = preset },
                            label = { Text(preset, fontSize = 11.sp, style = LocalTextStyle.current.ltr()) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(selectorText.trim(), enabled)
                    onDismiss()
                },
                shape = MaterialTheme.shapes.small
            ) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = MaterialTheme.shapes.small) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
