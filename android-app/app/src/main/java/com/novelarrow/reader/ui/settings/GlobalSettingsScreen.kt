package com.novelarrow.reader.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.clip
import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import com.novelarrow.reader.data.model.ThemeMode
import com.novelarrow.reader.theme.dialogHairline
import com.novelarrow.reader.theme.hairlineBorder
import com.novelarrow.reader.ui.settings.ThemeModeSelector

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
                        "Settings",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Default.Menu, contentDescription = "Library Menu")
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
            Text(
                text = "APPEARANCE",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "App Theme",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Select reading and application theme",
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
                    title = "Ambient animation",
                    subtitle = currentMediaCardTheme.label,
                    onClick = onNavigateToAmbientAnimation
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "AUDIO & HARDWARE",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column {
                    SettingsNavigationItem(
                        icon = Icons.Default.NotificationsActive,
                        title = "Toolbar (Notification)",
                        subtitle = "Persistent notification toolbar, speed toggle & quick resume",
                        onClick = onNavigateToToolbarSettings
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        title = "Hardware Buttons",
                        subtitle = "Map volume keys, double press, long press & screen on/off actions",
                        onClick = onNavigateToHardwareButtons
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.Default.RecordVoiceOver,
                        title = "Voice Engine & Voices",
                        subtitle = "Select speech engine, favorite voices for EN, AR, FR & preview samples",
                        onClick = onNavigateToVoiceEngine
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "READING & TEXT FILTERS",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column {
                    SettingsNavigationItem(
                        icon = Icons.Default.Translate,
                        title = "Pronunciation Rules",
                        subtitle = "Phonetic overrides, whole-word/regex replacement & folder/URL scopes",
                        onClick = onNavigateToPronunciationRules
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.Default.FilterAlt,
                        title = "Auto Skip Words",
                        subtitle = "Silence and strip unwanted words, emojis and symbols",
                        onClick = onNavigateToSkipWords
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.Default.FilterList,
                        title = "Header & Footer Skips",
                        subtitle = "Automatically skip author notes, translator messages, and boilerplate",
                        onClick = onNavigateToHeaderFooterSkips
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.Default.Code,
                        title = "CSS Content Selectors",
                        subtitle = "Configure prioritized multiple CSS selectors per site or folder",
                        onClick = onNavigateToContentSelector
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.Default.FilterList,
                        title = "Ignore Elements Selector",
                        subtitle = "Strip ads, comments, and boilerplate from novel extractions (library & web)",
                        onClick = onNavigateToBrowserIgnoredSelectors
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavigationItem(
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        title = "Browser Next Chapter Selector",
                        subtitle = "Configure CSS selector used to detect and click next chapter links",
                        onClick = onNavigateToBrowserNextSelector
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "DATA MANAGEMENT",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f))
            ) {
                SettingsNavigationItem(
                    icon = Icons.Default.Delete,
                    title = "Clear All Library & Progress",
                    subtitle = "Delete all stored novels, chapters, reading history and audio files",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { showClearConfirmation = true }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "ABOUT & UPDATES",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                SettingsNavigationItem(
                    icon = Icons.Default.Info,
                    title = "About BookReader",
                    subtitle = "App info, license, changelog and software updates",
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
                Text("Clear Entire Library?")
            },
            text = {
                Text("Are you sure you want to delete all novels, chapters, downloaded files, and reading progress? This action is permanent and cannot be undone.")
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
                    Text("Clear All Data", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }, shape = MaterialTheme.shapes.small) {
                    Text("Cancel")
                }
            }
        )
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
                    ),
                    lineHeight = 16.sp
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
            Triple(ThemeMode.LIGHT, "Light", Icons.Outlined.LightMode),
            Triple(ThemeMode.DARK, "Dark", Icons.Outlined.DarkMode)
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
