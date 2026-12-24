package com.novelarrow.reader.ui.settings

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.clip
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import com.novelarrow.reader.data.model.ThemeMode
import com.novelarrow.reader.theme.dialogHairline
import com.novelarrow.reader.theme.hairlineBorder
import com.novelarrow.reader.ui.settings.ThemeModeSelector
import com.novelarrow.reader.util.AppLanguage
import com.novelarrow.reader.util.UiLanguage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSettingsScreen(
    currentTheme: ThemeMode = ThemeMode.DARK,
    onThemeChange: (ThemeMode) -> Unit = {},
    currentMediaCardTheme: MediaCardAnimationTheme = MediaCardAnimationTheme.RAIN_THUNDER,
    onNavigateToAmbientAnimation: () -> Unit = {},
    onOpenDrawer: () -> Unit,
    onNavigateToToolbarSettings: () -> Unit,
    onNavigateToHardwareButtons: () -> Unit,
    onOpenAudioSettings: () -> Unit,
    onNavigateToVoiceEngine: () -> Unit = {},
    onNavigateToPronunciationRules: () -> Unit = {},
    onNavigateToSkipWords: () -> Unit = {},
    onNavigateToHeaderFooterSkips: () -> Unit = {},
    onNavigateToContentSelector: () -> Unit = {},
    onNavigateToBrowserIgnoredSelectors: () -> Unit = {},
    onNavigateToBrowserNextSelector: () -> Unit = {},
    onClearAllData: () -> Unit = {},
    onNavigateToAbout: () -> Unit
) {
    var showClearConfirmation by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.common_settings),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.common_library_menu))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SectionTitle(stringResource(R.string.settings_section_appearance))

            LanguageCard()

            Spacer(modifier = Modifier.height(12.dp))

            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.settings_app_theme),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_app_theme_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    ThemeModeSelector(selected = currentTheme, onSelect = onThemeChange)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                SettingsNavigationItem(
                    icon = Icons.Outlined.AutoAwesome,
                    title = stringResource(R.string.settings_ambient_title),
                    subtitle = stringResource(currentMediaCardTheme.labelRes),
                    onClick = onNavigateToAmbientAnimation
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            SectionTitle(stringResource(R.string.settings_section_audio))

            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column {
                    SettingsNavigationItem(
                        icon = Icons.Default.NotificationsActive,
                        title = stringResource(R.string.settings_toolbar_entry),
                        subtitle = stringResource(R.string.settings_toolbar_entry_note),
                        onClick = onNavigateToToolbarSettings
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        title = stringResource(R.string.settings_buttons_title),
                        subtitle = stringResource(R.string.settings_buttons_entry_note),
                        onClick = onNavigateToHardwareButtons
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.Default.RecordVoiceOver,
                        title = stringResource(R.string.settings_voice_entry),
                        subtitle = stringResource(R.string.settings_voice_entry_note),
                        onClick = onNavigateToVoiceEngine
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            SectionTitle(stringResource(R.string.settings_section_filters))

            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column {
                    SettingsNavigationItem(
                        icon = Icons.Default.Translate,
                        title = stringResource(R.string.settings_pronunciation_title),
                        subtitle = stringResource(R.string.settings_pronunciation_entry_note),
                        onClick = onNavigateToPronunciationRules
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.Default.FilterAlt,
                        title = stringResource(R.string.settings_skip_words_title),
                        subtitle = stringResource(R.string.settings_skip_words_entry_note),
                        onClick = onNavigateToSkipWords
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.Default.FilterList,
                        title = stringResource(R.string.settings_skips_title),
                        subtitle = stringResource(R.string.settings_skips_entry_note),
                        onClick = onNavigateToHeaderFooterSkips
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.Default.Code,
                        title = stringResource(R.string.settings_content_title),
                        subtitle = stringResource(R.string.settings_content_entry_note),
                        onClick = onNavigateToContentSelector
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.Default.FilterList,
                        title = stringResource(R.string.settings_ignored_title),
                        subtitle = stringResource(R.string.settings_ignored_entry_note),
                        onClick = onNavigateToBrowserIgnoredSelectors
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        title = stringResource(R.string.settings_next_entry),
                        subtitle = stringResource(R.string.settings_next_entry_note),
                        onClick = onNavigateToBrowserNextSelector
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            SectionTitle(stringResource(R.string.settings_section_data))

            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f))
            ) {
                SettingsNavigationItem(
                    icon = Icons.Default.Delete,
                    title = stringResource(R.string.settings_clear_title),
                    subtitle = stringResource(R.string.settings_clear_note),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { showClearConfirmation = true }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            SectionTitle(stringResource(R.string.settings_section_about))

            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                SettingsNavigationItem(
                    icon = Icons.Default.Info,
                    title = stringResource(R.string.settings_about_title),
                    subtitle = stringResource(R.string.settings_about_note),
                    onClick = onNavigateToAbout
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showClearConfirmation) {
        AlertDialog(
            modifier = Modifier.dialogHairline(),
            onDismissRequest = { showClearConfirmation = false },
            title = {
                Text(stringResource(R.string.settings_clear_question))
            },
            text = {
                Text(stringResource(R.string.settings_clear_warning))
            },
            confirmButton = {
                TextButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = {
                        showClearConfirmation = false
                        onClearAllData()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.settings_clear_confirm), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }, shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = Modifier.padding(vertical = 8.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageCard() {
    val context = LocalContext.current
    val chosen = remember { AppLanguage.get(context) }
    Card(
        border = hairlineBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.settings_language),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UiLanguage.entries.forEach { language ->
                    val label = when (language) {
                        UiLanguage.SYSTEM -> R.string.settings_language_system
                        UiLanguage.ENGLISH -> R.string.settings_language_english
                        UiLanguage.ARABIC -> R.string.settings_language_arabic
                    }
                    FilterChip(
                        selected = language == chosen,
                        onClick = {
                            if (language != chosen) {
                                AppLanguage.set(context, language)
                                (context as? Activity)?.recreate()
                            }
                        },
                        label = { Text(stringResource(label)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsNavigationItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint ?: MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = tint ?: MaterialTheme.colorScheme.onSurface
                    )
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** The two-option theme control shared by the settings screen and the reader's settings dialog. */
@Composable
fun ThemeModeSelector(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.background)
            .border(hairlineBorder(), MaterialTheme.shapes.medium)
            .padding(4.dp)
            .selectableGroup()
    ) {
        listOf(
            Triple(ThemeMode.LIGHT, stringResource(R.string.settings_theme_light), Icons.Outlined.LightMode),
            Triple(ThemeMode.DARK, stringResource(R.string.settings_theme_dark), Icons.Outlined.DarkMode)
        ).forEach { (mode, label, icon) ->
            val isSelected = mode == selected
            val contentColor = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(mode) })
                    .heightIn(min = 48.dp)
            ) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = contentColor)
            }
        }
    }
}
