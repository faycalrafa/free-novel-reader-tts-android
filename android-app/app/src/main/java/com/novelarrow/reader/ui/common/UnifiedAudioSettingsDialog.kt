package com.novelarrow.reader.ui.common

import android.speech.tts.Voice
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.PronunciationRule
import com.novelarrow.reader.data.model.SkipRule
import com.novelarrow.reader.data.model.SkipWord
import com.novelarrow.reader.theme.appSwitchColors
import com.novelarrow.reader.theme.dialogHairline
import com.novelarrow.reader.theme.hairlineBorder
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UnifiedAudioSettingsDialog(
    speechRate: Float,
    speechPitch: Float,
    selectedVoiceName: String?,
    availableVoices: List<Voice> = emptyList(),
    sleepTimerMinutes: Int,
    sleepTimerRemainingSeconds: Int = 0,
    pronunciationRulesEnabled: Boolean = true,
    pronunciationRules: List<PronunciationRule> = emptyList(),
    skipWordsEnabled: Boolean = true,
    skipWords: List<SkipWord> = emptyList(),
    headerSkipRulesEnabled: Boolean = true,
    headerSkipRules: List<SkipRule> = emptyList(),
    footerSkipRulesEnabled: Boolean = true,
    footerSkipRules: List<SkipRule> = emptyList(),
    contentSelectorEnabled: Boolean = true,
    contentSelector: String = "",
    soundCuesEnabled: Boolean = true,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onVoiceChange: (String?) -> Unit = {},
    onSleepTimerChange: (Int) -> Unit,
    onSoundCuesEnabledChange: ((Boolean) -> Unit)? = null,
    onPronunciationRulesEnabledChange: ((Boolean) -> Unit)? = null,
    onAddPronunciationRule: ((String, String, Boolean) -> Unit)? = null,
    onRemovePronunciationRule: ((Int) -> Unit)? = null,
    onSkipWordsEnabledChange: ((Boolean) -> Unit)? = null,
    onAddSkipWord: ((String, Boolean) -> Unit)? = null,
    onRemoveSkipWord: ((Int) -> Unit)? = null,
    onHeaderSkipRulesEnabledChange: ((Boolean) -> Unit)? = null,
    onAddHeaderSkipRule: ((String, Boolean) -> Unit)? = null,
    onRemoveHeaderSkipRule: ((Int) -> Unit)? = null,
    onFooterSkipRulesEnabledChange: ((Boolean) -> Unit)? = null,
    onAddFooterSkipRule: ((String, Boolean) -> Unit)? = null,
    onRemoveFooterSkipRule: ((Int) -> Unit)? = null,
    onContentSelectorEnabledChange: ((Boolean) -> Unit)? = null,
    onContentSelectorChange: ((String) -> Unit)? = null,
    onNavigateToPronunciationRules: (() -> Unit)? = null,
    onNavigateToSkipWords: (() -> Unit)? = null,
    onNavigateToVoiceEngine: (() -> Unit)? = null,
    onNavigateToHeaderFooterSkips: (() -> Unit)? = null,
    onNavigateToContentSelector: (() -> Unit)? = null,
    onNavigateToIgnoredSelectors: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 24.dp)
            .dialogHairline(),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.dialogs_audio_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Speech Rate Slider
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.dialogs_audio_speed, speedText(speechRate)),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = when {
                                speechRate <= 0.52f -> stringResource(R.string.common_speed, "0.5")
                                speechRate >= 1.98f -> stringResource(R.string.common_speed, "2.0")
                                else -> ""
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }

                    Slider(
                        value = speechRate,
                        onValueChange = { newVal ->
                            val stepped = (kotlin.math.round(newVal * 20f) / 20f).coerceIn(0.5f, 2.5f)
                            onSpeechRateChange(stepped)
                        },
                        valueRange = 0.5f..2.5f,
                        steps = 39
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { rate ->
                            val isSelected = kotlin.math.abs(speechRate - rate) < 0.03f
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.clickable { onSpeechRateChange(rate) }
                            ) {
                                Text(
                                    text = stringResource(R.string.common_speed, "$rate"),
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Speech Pitch Slider
                item {
                    Text(
                        stringResource(R.string.dialogs_audio_pitch, speedText(speechPitch)),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Slider(
                        value = speechPitch,
                        onValueChange = { newVal ->
                            val stepped = (kotlin.math.round(newVal * 20f) / 20f).coerceIn(0.5f, 1.5f)
                            onSpeechPitchChange(stepped)
                        },
                        valueRange = 0.5f..1.5f,
                        steps = 19
                    )
                }

                // Sleep Timer
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.reader_sleep_timer),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        if (sleepTimerMinutes > 0 && sleepTimerRemainingSeconds > 0) {
                            val mins = sleepTimerRemainingSeconds / 60
                            val secs = sleepTimerRemainingSeconds % 60
                            Text(
                                text = stringResource(R.string.dialogs_sleep_left, mins, secs),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0, 15, 30, 45, 60).forEach { mins ->
                            val label = if (mins == 0) stringResource(R.string.reader_off) else stringResource(R.string.reader_minutes_short, mins)
                            val isSelected = sleepTimerMinutes == mins
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.clickable { onSleepTimerChange(mins) }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Audio Cues / Sound Feedback
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSoundCuesEnabledChange?.invoke(!soundCuesEnabled) }
                            .padding(vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    stringResource(R.string.dialogs_audio_cues),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    stringResource(R.string.dialogs_audio_cues_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                )
                            }
                        }
                        Switch(
                            colors = appSwitchColors(),
                            checked = soundCuesEnabled,
                            onCheckedChange = { onSoundCuesEnabledChange?.invoke(it) }
                        )
                    }
                }

                // Section: 1-Tap Direct Full Routes
                item {
                    Text(
                        text = stringResource(R.string.dialogs_audio_advanced),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                // Voice Engine Button
                item {
                    SettingsNavigationRow(
                        icon = Icons.Default.RecordVoiceOver,
                        title = stringResource(R.string.dialogs_audio_voice),
                        subtitle = stringResource(R.string.dialogs_audio_voice_note),
                        onClick = {
                            onDismiss()
                            onNavigateToVoiceEngine?.invoke()
                        }
                    )
                }

                // Pronunciation Rules Button
                item {
                    SettingsNavigationRow(
                        icon = Icons.Default.Translate,
                        title = stringResource(R.string.settings_pronunciation_title),
                        subtitle = stringResource(R.string.dialogs_audio_pronunciation_note),
                        badge = if (pronunciationRules.isNotEmpty()) "${pronunciationRules.size}" else null,
                        onClick = {
                            onDismiss()
                            onNavigateToPronunciationRules?.invoke()
                        }
                    )
                }

                // Skip Words Button
                item {
                    SettingsNavigationRow(
                        icon = Icons.Default.FilterList,
                        title = stringResource(R.string.dialogs_audio_skip_words),
                        subtitle = stringResource(R.string.dialogs_audio_skip_words_note),
                        badge = if (skipWords.isNotEmpty()) "${skipWords.size}" else null,
                        onClick = {
                            onDismiss()
                            onNavigateToSkipWords?.invoke()
                        }
                    )
                }

                // Header & Footer Skips Button
                item {
                    SettingsNavigationRow(
                        icon = Icons.Default.FilterList,
                        title = stringResource(R.string.settings_skips_title),
                        subtitle = stringResource(R.string.settings_skips_entry_note),
                        badge = if (headerSkipRules.isNotEmpty() || footerSkipRules.isNotEmpty()) "${headerSkipRules.size + footerSkipRules.size}" else null,
                        onClick = {
                            onDismiss()
                            onNavigateToHeaderFooterSkips?.invoke()
                        }
                    )
                }

                // CSS Content Selectors Button
                item {
                    SettingsNavigationRow(
                        icon = Icons.Default.Code,
                        title = stringResource(R.string.settings_content_title),
                        subtitle = stringResource(R.string.settings_content_entry_note),
                        onClick = {
                            onDismiss()
                            onNavigateToContentSelector?.invoke()
                        }
                    )
                }

                // Ignored Elements Selectors Button
                item {
                    SettingsNavigationRow(
                        icon = Icons.Default.FilterList,
                        title = stringResource(R.string.dialogs_audio_ignored),
                        subtitle = stringResource(R.string.dialogs_audio_ignored_note),
                        onClick = {
                            onDismiss()
                            onNavigateToIgnoredSelectors?.invoke()
                        }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.small
            ) {
                Text(stringResource(R.string.common_done))
            }
        }
    )
}

/** A speed or pitch with two decimals, such as "1.25x". */
@Composable
internal fun speedText(rate: Float): String = stringResource(R.string.common_speed, "%.2f".format(Locale.US, rate))

@Composable
private fun SettingsNavigationRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    onClick: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = hairlineBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (badge != null) {
                Surface(
                    border = hairlineBorder(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    modifier = Modifier.padding(horizontal = 6.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
