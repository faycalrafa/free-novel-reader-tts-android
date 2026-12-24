package com.novelarrow.phonon.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.novelarrow.phonon.R
import com.novelarrow.phonon.engine.PhononVoice
import com.novelarrow.phonon.studio.AudioFormat
import com.novelarrow.phonon.theme.hairlineBorder
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun TextCard(text: String, onChange: (String) -> Unit) {
    val context = LocalContext.current
    PhononCard {
        OutlinedTextField(
            value = text,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 280.dp),
            placeholder = { Text(stringResource(R.string.studio_hint)) },
            // An Arabic text reads from the right also in an English interface, and the reverse.
            textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                pluralStringResource(R.plurals.studio_characters, text.length, text.length),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = {
                val pasted = clipboardText(context)
                if (pasted.isNotEmpty()) onChange(if (text.isEmpty()) pasted else "$text\n$pasted")
            }) { Text(stringResource(R.string.studio_paste)) }
            TextButton(onClick = { onChange("") }, enabled = text.isNotEmpty()) {
                Text(stringResource(R.string.studio_clear))
            }
        }
    }
}

private fun clipboardText(context: Context): String {
    val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip ?: return ""
    return if (clip.itemCount == 0) "" else clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
}

@Composable
internal fun VoiceCard(voices: List<PhononVoice>, chosen: PhononVoice?, onChoose: (PhononVoice) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    PhononCard {
        Text(stringResource(R.string.studio_voice), style = MaterialTheme.typography.titleMedium)
        OutlinedButton(
            onClick = { choosing = true },
            enabled = chosen != null,
            modifier = Modifier.fillMaxWidth(),
            colors = outlinedLabelColors(),
        ) {
            Text(chosen?.let { voiceLabel(it) }.orEmpty())
        }
    }
    if (!choosing) return
    var query by remember { mutableStateOf("") }
    val shown = voices.filter { voice ->
        listOf(voice.name, voice.description, voice.descriptionAr).any { it.contains(query.trim(), ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = { choosing = false },
        modifier = Modifier.border(hairlineBorder(), MaterialTheme.shapes.extraLarge),
        title = { Text(stringResource(R.string.studio_voice)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.search_voices)) },
                    singleLine = true,
                )
                if (shown.isEmpty()) Text(stringResource(R.string.no_voice_found), Modifier.padding(top = 16.dp))
                LazyColumn {
                    items(shown, key = { it.name }) { voice ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) {
                                    choosing = false
                                    onChoose(voice)
                                }
                                .heightIn(min = 48.dp)
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.Center,
                        ) { Text(voiceLabel(voice), style = MaterialTheme.typography.bodyLarge) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun voiceLabel(voice: PhononVoice): String =
    stringResource(R.string.pack_details, voice.name, languageName(voice.locale, displayLocale()))

@Composable
internal fun SpeedCard(speed: Float, onChange: (Float) -> Unit) {
    PhononCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val value = String.format(Locale.ROOT, "%.2f", speed)
            Text(
                stringResource(R.string.studio_speed, value),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(onClick = { onChange(1f) }, enabled = speed != 1f) {
                Text(stringResource(R.string.studio_reset_speed))
            }
        }
        // 0.5 to 3.0 in steps of 0.05.
        Slider(
            value = speed,
            onValueChange = { onChange((it * 20).roundToInt() / 20f) },
            valueRange = 0.5f..3f,
        )
    }
}

/** The default label colour of outlined buttons is grey here, which looks disabled. */
@Composable
internal fun outlinedLabelColors() =
    ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)

/** Two buttons of equal size, side by side, or below each other when a label would not fit in one line. */
@Composable
internal fun ButtonPair(content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = 8.dp.roundToPx()
        val half = (constraints.maxWidth - gap) / 2
        val beside = measurables.all { it.maxIntrinsicWidth(Constraints.Infinity) <= half }
        val width = if (beside) half else constraints.maxWidth
        val height = measurables.maxOf { it.maxIntrinsicHeight(width) }
        val buttons = measurables.map { it.measure(Constraints.fixed(width, height)) }
        val total = if (beside) height else buttons.size * (height + gap) - gap
        layout(constraints.maxWidth, total) {
            buttons.forEachIndexed { index, button ->
                if (beside) button.placeRelative(index * (width + gap), 0) else button.placeRelative(0, index * (height + gap))
            }
        }
    }
}

@Composable
internal fun FormatChoice(chosen: AudioFormat, enabled: Boolean, onChoose: (AudioFormat) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        AudioFormat.entries.forEachIndexed { index, format ->
            SegmentedButton(
                selected = format == chosen,
                onClick = { onChoose(format) },
                shape = SegmentedButtonDefaults.itemShape(index, AudioFormat.entries.size),
                enabled = enabled,
                label = { Text(format.name) },
            )
        }
    }
}
