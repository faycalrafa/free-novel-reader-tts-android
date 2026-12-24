package com.novelarrow.reader.ui.settings

import android.speech.tts.Voice
import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.novelarrow.reader.R
import com.novelarrow.reader.playback.AudioPlaybackCoordinator
import com.novelarrow.reader.playback.SupportedLanguage
import com.novelarrow.reader.playback.VoiceGroupingHelper
import com.novelarrow.reader.theme.dialogHairline
import com.novelarrow.reader.theme.hairlineBorder
import com.novelarrow.reader.util.AppLanguage

@Composable
internal fun VoiceSelectionContent(
    availableVoices: List<Voice>,
    selectedLanguage: SupportedLanguage,
    onSelectLanguage: (SupportedLanguage) -> Unit,
    pendingVoiceEnglish: String?,
    pendingVoiceArabic: String?,
    pendingVoiceFrench: String?,
    onUpdatePendingVoice: (SupportedLanguage, String?) -> Unit,
    previewingVoiceName: String?,
    searchQuery: String,
    onPreviewVoice: (Voice) -> Unit,
    onStopPreview: () -> Unit,
    onOpenSystemTtsSettings: () -> Unit,
    onSelectEnginePackage: (String) -> Unit
) {
    val context = LocalContext.current
    var resumeCount by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeCount++ }
    val installedEngines = remember(resumeCount) { AudioPlaybackCoordinator.getInstalledTtsEngines() }
    val activeEnginePkg = AudioPlaybackCoordinator.getActiveTtsEngine() ?: AudioPlaybackCoordinator.getDefaultTtsEngine()
    val activeEngineLabel = installedEngines.firstOrNull { it.name == activeEnginePkg }?.label ?: activeEnginePkg ?: stringResource(R.string.settings_voice_builtin_engine)
    var showEngineDialog by remember { mutableStateOf(false) }

    if (showEngineDialog) {
        AlertDialog(
            modifier = Modifier.dialogHairline(),
            onDismissRequest = { showEngineDialog = false },
            title = { Text(stringResource(R.string.settings_voice_select_engine), fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    installedEngines.forEach { engine ->
                        val isCurrent = (engine.name == activeEnginePkg)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectEnginePackage(engine.name)
                                    showEngineDialog = false
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            RadioButton(
                                selected = isCurrent,
                                onClick = {
                                    onSelectEnginePackage(engine.name)
                                    showEngineDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(engine.label, fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal)
                                Text(engine.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showEngineDialog = false }, shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    val currentPendingVoice = when (selectedLanguage) {
        SupportedLanguage.ENGLISH -> pendingVoiceEnglish
        SupportedLanguage.ARABIC -> pendingVoiceArabic
        SupportedLanguage.FRENCH -> pendingVoiceFrench
    }

    // Get voices for active language
    val languageVoices = remember(availableVoices, selectedLanguage) {
        VoiceGroupingHelper.getVoicesForLanguage(availableVoices, selectedLanguage)
    }

    val languageName = stringResource(selectedLanguage.nameRes())
    val systemDefault = stringResource(R.string.settings_voice_system_default, languageName)
    val countryLocale = AppLanguage.displayLocale(LocalConfiguration.current.locales[0])

    // Filter by search query if active
    val filteredVoices = remember(languageVoices, searchQuery, countryLocale) {
        if (searchQuery.isBlank()) {
            languageVoices
        } else {
            val query = searchQuery.trim()
            languageVoices.filter { voice ->
                voice.name.contains(query, ignoreCase = true) ||
                voice.locale?.getDisplayCountry(countryLocale)?.contains(query, ignoreCase = true) == true ||
                voice.locale?.toLanguageTag()?.contains(query, ignoreCase = true) == true
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulsePreviewTransition")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // Active TTS Engine Banner Card
        if (searchQuery.isBlank()) {
            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.RecordVoiceOver,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_voice_active_engine, activeEngineLabel),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = pluralStringResource(
                                    R.plurals.settings_voice_count_available, availableVoices.size, availableVoices.size
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (installedEngines.size > 1) {
                            OutlinedButton(
                                onClick = { showEngineDialog = true },
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.settings_voice_switch_engine), fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenSystemTtsSettings,
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.settings_voice_system_settings), fontSize = 12.sp)
                        }
                    }
                }
            }

            PhononEngineCard(
                activeEnginePackage = activeEnginePkg,
                onUseEngine = onSelectEnginePackage
            )
        }

        // Supported Languages 3-Tab Row
        val languages = listOf(
            SupportedLanguage.ENGLISH,
            SupportedLanguage.ARABIC,
            SupportedLanguage.FRENCH
        )
        val selectedIndex = languages.indexOf(selectedLanguage).coerceAtLeast(0)

        TabRow(
            selectedTabIndex = selectedIndex,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            languages.forEachIndexed { index, lang ->
                Tab(
                    selected = selectedIndex == index,
                    onClick = { onSelectLanguage(lang) },
                    text = {
                        Text(
                            text = stringResource(lang.nameRes()),
                            fontWeight = if (selectedIndex == index) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // System Default Option for this language
            if (searchQuery.isBlank() || systemDefault.contains(searchQuery.trim(), ignoreCase = true)) {
                item(key = "system_default_${selectedLanguage.code}") {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (currentPendingVoice == null) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            }
                        ),
                        border = if (currentPendingVoice == null) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else hairlineBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onUpdatePendingVoice(selectedLanguage, null) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            RadioButton(
                                selected = (currentPendingVoice == null),
                                onClick = { onUpdatePendingVoice(selectedLanguage, null) }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = systemDefault,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = stringResource(R.string.settings_voice_system_default_note, languageName),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            if (filteredVoices.isEmpty()) {
                item(key = "empty_voices_${selectedLanguage.code}") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    stringResource(R.string.settings_voice_no_match, languageName, searchQuery)
                                } else {
                                    stringResource(R.string.settings_voice_none, languageName)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item(key = "header_${selectedLanguage.code}") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_voice_available, languageName.uppercase()),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            border = hairlineBorder(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = pluralStringResource(R.plurals.settings_voice_count, filteredVoices.size, filteredVoices.size),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                items(filteredVoices, key = { it.name }) { voice ->
                    val isSelected = (currentPendingVoice == voice.name)
                    val isPreviewing = (previewingVoiceName == voice.name)

                    VoiceItemRow(
                        voice = voice,
                        isSelected = isSelected,
                        isPreviewing = isPreviewing,
                        pulseAlpha = pulseAlpha,
                        onSelect = { onUpdatePendingVoice(selectedLanguage, voice.name) },
                        onTogglePreview = {
                            if (isPreviewing) {
                                onStopPreview()
                            } else {
                                onPreviewVoice(voice)
                            }
                        }
                    )
                }
            }
        }
    }
}

@StringRes
private fun SupportedLanguage.nameRes(): Int = when (this) {
    SupportedLanguage.ENGLISH -> R.string.settings_voice_language_english
    SupportedLanguage.ARABIC -> R.string.settings_voice_language_arabic
    SupportedLanguage.FRENCH -> R.string.settings_voice_language_french
}
