package com.novelarrow.phonon.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.novelarrow.phonon.BuildConfig
import com.novelarrow.phonon.theme.hairlineBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

private const val TAG = "AboutTab"
private const val LICENCES = "licenses"

private val CREDITS = listOf(
    "Phonon models and voices by Gradium (models CC BY-NC 4.0, voices Apache 2.0).",
    "Runtime xn-ptts (MIT or Apache 2.0).",
    "Phonon for Android by Andre Louis (MIT): language packs and model packaging.",
    "Media3 and JNA (Apache 2.0).",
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
        item {
            PhononCard {
                Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Speech is made on this phone. No text or audio leaves it.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item {
            PhononCard {
                Text("Credits", style = MaterialTheme.typography.titleMedium)
                CREDITS.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                LINKS.forEach { link ->
                    TextButton(onClick = { open(context, Intent(Intent.ACTION_VIEW, Uri.parse(link))) }) {
                        Text(link.removePrefix("https://"))
                    }
                }
            }
        }
        item {
            Text(
                "Licences",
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
            ) { Text("Android speech settings") }
        }
    }

    opened?.let { LicenceDialog(it) { opened = null } }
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
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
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
    listOf("This licence could not be opened.")
}
