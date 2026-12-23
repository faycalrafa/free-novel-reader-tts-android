package com.novelarrow.reader.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.novelarrow.reader.playback.AudioPlaybackCoordinator
import com.novelarrow.reader.theme.appSwitchColors
import com.novelarrow.reader.theme.hairlineBorder

/** Switch for reading with the voice set in Android's own text-to-speech settings. */
@Composable
internal fun SystemVoiceCard(isOn: Boolean, onChange: (Boolean) -> Unit, onOpenSystemSettings: () -> Unit) {
    // Read again when the user comes back from Android's settings.
    var visits by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { visits++ }
    val voice = remember(visits, isOn) { AudioPlaybackCoordinator.getSystemVoice() }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = hairlineBorder(),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!isOn) }.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Use the phone's default voice", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Follows Android's text-to-speech settings" + (voice?.let { ": ${it.locale.displayName}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = isOn, onCheckedChange = null, colors = appSwitchColors())
            }
            TextButton(onClick = onOpenSystemSettings, modifier = Modifier.padding(start = 4.dp)) { Text("Change it in Android settings") }
        }
    }
}
