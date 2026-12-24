package com.novelarrow.phonon.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.novelarrow.phonon.BuildConfig
import com.novelarrow.phonon.R
import com.novelarrow.phonon.engine.AppLanguage
import com.novelarrow.phonon.engine.PhononSettings
import com.novelarrow.phonon.engine.UiLanguage
import com.novelarrow.phonon.theme.hairlineBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

private const val TAG = "AboutTab"
private const val LICENCES = "licenses"

private val CREDITS = listOf(
    R.string.credit_models,
    R.string.credit_runtime,
    R.string.credit_android,
    R.string.credit_libraries,
    R.string.credit_font,
)

private val LINKS = listOf(
    "https://gradium.ai/phonon",
    "https://github.com/gradium-ai/xn-ptts",
    "https://github.com/OnjLouis/phononAndroid",
)

@Composable
fun AboutTab() {
    val context = LocalContext.current
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val licences by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) { listLicences(context) }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item { LanguageCard() }
        item {
            PhononCard {
                Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.privacy),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item {
            PhononCard {
                Text(stringResource(R.string.credits), style = MaterialTheme.typography.titleMedium)
                CREDITS.forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
                LINKS.forEach { link ->
                    TextButton(onClick = { open(context, Intent(Intent.ACTION_VIEW, Uri.parse(link))) }) {
                        Text(link.removePrefix("https://"))
                    }
                }
            }
        }
        item {
            Text(
                stringResource(R.string.licences),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        items(licences, key = { it }) { file ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { opened = file }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(file.removeSuffix(".txt"), style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            Button(
                onClick = {
                    if (!open(context, Intent("com.android.settings.TTS_SETTINGS"))) {
                        open(context, Intent(Settings.ACTION_SETTINGS))
                    }
                },
                modifier = Modifier.padding(16.dp),
                shape = MaterialTheme.shapes.small,
            ) { Text(stringResource(R.string.speech_settings)) }
        }
    }

    opened?.let { LicenceDialog(it) { opened = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageCard() {
    val context = LocalContext.current
    val settings = remember { PhononSettings(context) }
    val chosen = remember { settings.uiLanguage }
    PhononCard {
        Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UiLanguage.entries.forEach { language ->
                val label = when (language) {
                    UiLanguage.SYSTEM -> R.string.language_system
                    UiLanguage.ENGLISH -> R.string.language_english
                    UiLanguage.ARABIC -> R.string.language_arabic
                }
                FilterChip(
                    selected = language == chosen,
                    onClick = {
                        if (language != chosen) {
                            settings.uiLanguage = language
                            (context as? Activity)?.recreate()
                        }
                    },
                    label = { Text(stringResource(label)) },
                )
            }
        }
    }
}

@Composable
private fun LicenceDialog(file: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val lines by produceState<List<String>?>(null, file) {
        value = withContext(Dispatchers.IO) { readLicence(context, file) }
    }
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.border(hairlineBorder(), MaterialTheme.shapes.extraLarge),
        title = { Text(file.removeSuffix(".txt")) },
        text = {
            val loaded = lines
            if (loaded == null) {
                CircularProgressIndicator()
            } else {
                LazyColumn(Modifier.fillMaxWidth()) {
                    items(loaded) { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

private fun listLicences(context: Context): List<String> = try {
    context.assets.list(LICENCES).orEmpty().sorted()
} catch (e: IOException) {
    Log.w(TAG, "Cannot list the licences", e)
    emptyList()
}

private fun readLicence(context: Context, file: String): List<String> = try {
    context.assets.open("$LICENCES/$file").bufferedReader().use { it.readLines() }
} catch (e: IOException) {
    Log.w(TAG, "Cannot read $file", e)
    listOf(AppLanguage.context(context).getString(R.string.licence_error))
}
