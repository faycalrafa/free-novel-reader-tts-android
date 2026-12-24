package com.novelarrow.reader.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.HardwareButtonAction
import com.novelarrow.reader.data.model.HardwareButtonSettings
import com.novelarrow.reader.theme.appSwitchColors
import com.novelarrow.reader.theme.dialogHairline
import com.novelarrow.reader.theme.hairlineBorder

private enum class EditingButtonSlot {
    VOL_UP_SINGLE,
    VOL_UP_DOUBLE,
    VOL_UP_LONG,
    VOL_DOWN_SINGLE,
    VOL_DOWN_DOUBLE,
    VOL_DOWN_LONG
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HardwareButtonsScreen(
    settings: HardwareButtonSettings,
    onUpdateSettings: (HardwareButtonSettings) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenDrawer: () -> Unit
) {
    var editingSlot by remember { mutableStateOf<EditingButtonSlot?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.settings_buttons_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                },
                navigationIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onOpenDrawer) {
                            Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.common_library_menu))
                        }
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_buttons_back))
                        }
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Master Enable Card
            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(
                    containerColor = if (settings.enabled)
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else
                        MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_buttons_enable),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.settings_buttons_enable_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        colors = appSwitchColors(),
                        checked = settings.enabled,
                        onCheckedChange = { onUpdateSettings(settings.copy(enabled = it)) }
                    )
                }
            }

            // Haptic Feedback Card
            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Vibration,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_buttons_vibration),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.settings_buttons_vibration_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        colors = appSwitchColors(),
                        checked = settings.hapticFeedback,
                        onCheckedChange = { onUpdateSettings(settings.copy(hapticFeedback = it)) }
                    )
                }
            }

            // Volume Up (+) Mappings
            ButtonMappingGroupCard(
                title = stringResource(R.string.settings_buttons_volume_up),
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                singlePressAction = settings.volUpSinglePress,
                doublePressAction = settings.volUpDoublePress,
                longPressAction = settings.volUpLongPress,
                onEditSingle = { editingSlot = EditingButtonSlot.VOL_UP_SINGLE },
                onEditDouble = { editingSlot = EditingButtonSlot.VOL_UP_DOUBLE },
                onEditLong = { editingSlot = EditingButtonSlot.VOL_UP_LONG }
            )

            // Volume Down (-) Mappings
            ButtonMappingGroupCard(
                title = stringResource(R.string.settings_buttons_volume_down),
                icon = Icons.AutoMirrored.Filled.VolumeDown,
                singlePressAction = settings.volDownSinglePress,
                doublePressAction = settings.volDownDoublePress,
                longPressAction = settings.volDownLongPress,
                onEditSingle = { editingSlot = EditingButtonSlot.VOL_DOWN_SINGLE },
                onEditDouble = { editingSlot = EditingButtonSlot.VOL_DOWN_DOUBLE },
                onEditLong = { editingSlot = EditingButtonSlot.VOL_DOWN_LONG }
            )

            // Explanatory Tips Card
            Card(
                border = hairlineBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.settings_buttons_help),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.settings_buttons_help_text),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Action Selection Dialog
    editingSlot?.let { slot ->
        val currentAction = when (slot) {
            EditingButtonSlot.VOL_UP_SINGLE -> settings.volUpSinglePress
            EditingButtonSlot.VOL_UP_DOUBLE -> settings.volUpDoublePress
            EditingButtonSlot.VOL_UP_LONG -> settings.volUpLongPress
            EditingButtonSlot.VOL_DOWN_SINGLE -> settings.volDownSinglePress
            EditingButtonSlot.VOL_DOWN_DOUBLE -> settings.volDownDoublePress
            EditingButtonSlot.VOL_DOWN_LONG -> settings.volDownLongPress
        }

        val dialogTitle = when (slot) {
            EditingButtonSlot.VOL_UP_SINGLE -> stringResource(R.string.settings_buttons_up_single)
            EditingButtonSlot.VOL_UP_DOUBLE -> stringResource(R.string.settings_buttons_up_double)
            EditingButtonSlot.VOL_UP_LONG -> stringResource(R.string.settings_buttons_up_long)
            EditingButtonSlot.VOL_DOWN_SINGLE -> stringResource(R.string.settings_buttons_down_single)
            EditingButtonSlot.VOL_DOWN_DOUBLE -> stringResource(R.string.settings_buttons_down_double)
            EditingButtonSlot.VOL_DOWN_LONG -> stringResource(R.string.settings_buttons_down_long)
        }

        ActionPickerDialog(
            title = dialogTitle,
            currentAction = currentAction,
            onSelectAction = { selected ->
                val updated = when (slot) {
                    EditingButtonSlot.VOL_UP_SINGLE -> settings.copy(volUpSinglePress = selected)
                    EditingButtonSlot.VOL_UP_DOUBLE -> settings.copy(volUpDoublePress = selected)
                    EditingButtonSlot.VOL_UP_LONG -> settings.copy(volUpLongPress = selected)
                    EditingButtonSlot.VOL_DOWN_SINGLE -> settings.copy(volDownSinglePress = selected)
                    EditingButtonSlot.VOL_DOWN_DOUBLE -> settings.copy(volDownDoublePress = selected)
                    EditingButtonSlot.VOL_DOWN_LONG -> settings.copy(volDownLongPress = selected)
                }
                onUpdateSettings(updated)
                editingSlot = null
            },
            onDismiss = { editingSlot = null }
        )
    }
}

@Composable
private fun ButtonMappingGroupCard(
    title: String,
    icon: ImageVector,
    singlePressAction: HardwareButtonAction,
    doublePressAction: HardwareButtonAction,
    longPressAction: HardwareButtonAction,
    onEditSingle: () -> Unit,
    onEditDouble: () -> Unit,
    onEditLong: () -> Unit
) {
    Card(
        border = hairlineBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            ActionSlotRow(
                gesture = stringResource(R.string.settings_buttons_single),
                action = singlePressAction,
                onClick = onEditSingle
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            ActionSlotRow(
                gesture = stringResource(R.string.settings_buttons_double),
                action = doublePressAction,
                onClick = onEditDouble
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            ActionSlotRow(
                gesture = stringResource(R.string.settings_buttons_long),
                action = longPressAction,
                onClick = onEditLong
            )
        }
    }
}

@Composable
private fun ActionSlotRow(
    gesture: String,
    action: HardwareButtonAction,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = gesture,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(action.labelRes),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        ) {
            Text(
                text = stringResource(R.string.settings_buttons_change),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun ActionPickerDialog(
    title: String,
    currentAction: HardwareButtonAction,
    onSelectAction: (HardwareButtonAction) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        modifier = Modifier.dialogHairline(),
        onDismissRequest = onDismiss,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HardwareButtonAction.entries.forEach { action ->
                    val isSelected = (action == currentAction)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectAction(action) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelectAction(action) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(action.labelRes),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, shape = MaterialTheme.shapes.small) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
