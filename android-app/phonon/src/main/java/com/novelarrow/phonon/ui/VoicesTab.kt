package com.novelarrow.phonon.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novelarrow.phonon.R
import com.novelarrow.phonon.engine.AppLanguage
import com.novelarrow.phonon.engine.PhononVoice
import java.util.Locale

/**
 * The character voices, or the other voices of [language] (every language when null), whose name or
 * description contains [query].
 */
fun filterVoices(
    voices: List<PhononVoice>,
    language: String?,
    isCharacters: Boolean,
    query: String,
): List<PhononVoice> {
    val wanted = query.trim()
    return voices.filter {
        it.isCharacter == isCharacters &&
            (isCharacters || language == null || it.language == language) &&
            listOf(it.name, it.description, it.descriptionAr).any { text -> text.contains(wanted, ignoreCase = true) }
    }
}

internal fun languageName(locale: Locale, display: Locale): String = locale.getDisplayLanguage(display)

/** The language of the screen's texts, for names of languages and countries. */
@Composable
internal fun displayLocale(): Locale = AppLanguage.displayLocale(LocalConfiguration.current.locales[0])

/** English and French first, then the others by name. */
private fun languages(voices: List<PhononVoice>, display: Locale): List<Pair<String, String>> = voices
    .filter { !it.isCharacter }
    .distinctBy { it.language }
    .map { it.language to languageName(it.locale, display) }
    .sortedWith(compareBy({ listOf("en", "fr").indexOf(it.first).let { at -> if (at < 0) 2 else at } }, { it.second }))

private const val CHARACTERS = "characters" // no language code is this long

@Composable
fun VoicesTab(
    voices: List<PhononVoice>,
    defaultVoice: String?,
    preview: VoicePreview,
    onSelect: (PhononVoice) -> Unit,
) {
    val playing by preview.playing.collectAsStateWithLifecycle()
    var chosen by rememberSaveable { mutableStateOf("en") }
    var query by rememberSaveable { mutableStateOf("") }
    val languages = languages(voices, displayLocale())
    val isCharacters = chosen == CHARACTERS
    // The chosen language goes away when its pack is removed.
    val language = if (languages.any { it.first == chosen }) chosen else languages.firstOrNull()?.first
    val shown = filterVoices(voices, language, isCharacters, query)

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            languages.forEach { (code, name) ->
                FilterChip(
                    selected = !isCharacters && code == language,
                    onClick = { chosen = code },
                    label = { Text(name) },
                )
            }
            FilterChip(selected = isCharacters, onClick = { chosen = CHARACTERS }, label = { Text(stringResource(R.string.characters)) })
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text(stringResource(R.string.search_voices)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = if (query.isEmpty()) {
                null
            } else {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear_search))
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
        )
        Text(
            stringResource(R.string.default_voice_hint),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (shown.isEmpty()) {
            Text(stringResource(R.string.no_voice_found), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { it.name }) { voice ->
                    VoiceRow(
                        voice = voice,
                        isDefault = voice.name == defaultVoice,
                        isPlaying = voice.name == playing,
                        onSelect = { onSelect(voice) },
                        onPlay = { preview.toggle(voice) },
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceRow(
    voice: PhononVoice,
    isDefault: Boolean,
    isPlaying: Boolean,
    onSelect: () -> Unit,
    onPlay: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .selectable(selected = isDefault, role = Role.RadioButton, onClick = onSelect)
                .heightIn(min = 56.dp)
                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = isDefault, onClick = null, modifier = Modifier.size(24.dp))
            Column(Modifier.padding(start = 16.dp)) {
                Text(voice.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                // Pack voices have no gender or description, and Arabic has no country.
                val display = displayLocale()
                val gender = when (voice.gender) {
                    "female" -> stringResource(R.string.gender_female)
                    "male" -> stringResource(R.string.gender_male)
                    else -> ""
                }
                val details = listOf(
                    voice.locale.getDisplayCountry(display).ifEmpty { languageName(voice.locale, display) },
                    gender,
                ).filter { it.isNotEmpty() }.joinToString(" · ")
                val description = voice.descriptionAr.takeIf { display.language == "ar" && it.isNotEmpty() }
                    ?: voice.description
                listOf(details, description).filter { it.isNotEmpty() }.forEach {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        IconButton(onClick = onPlay) {
            Icon(
                if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) {
                    stringResource(R.string.stop_sample)
                } else {
                    stringResource(R.string.play_sample, voice.name)
                },
            )
        }
    }
}
