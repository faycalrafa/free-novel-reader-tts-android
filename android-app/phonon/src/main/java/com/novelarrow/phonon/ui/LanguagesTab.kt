package com.novelarrow.phonon.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.novelarrow.phonon.R
import com.novelarrow.phonon.engine.LanguagePack
import com.novelarrow.phonon.engine.LanguagePacks
import com.novelarrow.phonon.engine.PackDownloads
import com.novelarrow.phonon.engine.PackState
import com.novelarrow.phonon.theme.hairlineBorder
import kotlin.math.roundToInt

@Composable
fun LanguagesTab(states: Map<String, PackState>) {
    val context = LocalContext.current.applicationContext
    var removing by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            PhononCard {
                Text(stringResource(R.string.included), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.included_languages), style = MaterialTheme.typography.bodyMedium)
            }
        }
        items(LanguagePacks.ALL, key = { it.code }) { pack ->
            PackCard(
                pack = pack,
                state = states[pack.code] ?: PackState.NotInstalled,
                onDownload = { PackDownloads.download(context, pack) },
                onCancel = { PackDownloads.cancel(pack) },
                onRemove = { removing = pack.code },
            )
        }
        item {
            Text(
                stringResource(R.string.offline_note),
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    LanguagePacks.ALL.firstOrNull { it.code == removing }?.let { pack ->
        val name = languageName(pack.locale, displayLocale())
        AlertDialog(
            onDismissRequest = { removing = null },
            modifier = Modifier.border(hairlineBorder(), MaterialTheme.shapes.extraLarge),
            title = { Text(stringResource(R.string.remove_title, name)) },
            text = { Text(stringResource(R.string.remove_text)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    PackDownloads.remove(context, pack)
                }) { Text(stringResource(R.string.remove)) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun PackCard(
    pack: LanguagePack,
    state: PackState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
) {
    val name = languageName(pack.locale, displayLocale())
    PhononCard {
        Text(name, style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(
                R.string.pack_details,
                pluralStringResource(R.plurals.voice_count, pack.voices.size, pack.voices.size),
                stringResource(R.string.megabytes, (pack.bytes / 1_000_000.0).roundToInt()),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (state) {
            PackState.NotInstalled -> Button(onClick = onDownload, shape = MaterialTheme.shapes.small) {
                Text(stringResource(R.string.download))
            }
            is PackState.Downloading -> Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.percent, (state.progress * 100).roundToInt()), style = MaterialTheme.typography.bodySmall)
                IconButton(onClick = onCancel) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel_download, name))
                }
            }
            PackState.Installed -> TextButton(onClick = onRemove) { Text(stringResource(R.string.remove)) }
            is PackState.Failed -> {
                Text(
                    state.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = onDownload) { Text(stringResource(R.string.try_again)) }
            }
        }
    }
}
