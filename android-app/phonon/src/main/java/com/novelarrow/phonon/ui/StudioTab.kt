package com.novelarrow.phonon.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateUtils
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novelarrow.phonon.R
import com.novelarrow.phonon.engine.PhononSettings
import com.novelarrow.phonon.engine.PhononVoice
import com.novelarrow.phonon.studio.AudioFormat
import com.novelarrow.phonon.studio.ExportRequest
import com.novelarrow.phonon.studio.ExportState
import com.novelarrow.phonon.studio.StudioDraft
import com.novelarrow.phonon.studio.StudioExport
import com.novelarrow.phonon.studio.saveToDownloads
import com.novelarrow.phonon.studio.shareIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private const val TAG = "StudioTab"
private const val SAVE = "save"
private const val SHARE = "share"

/** Turns a pasted text into speech, to hear, save or share. */
@Composable
fun StudioTab(voices: List<PhononVoice>, preview: VoicePreview, onGetArabic: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val settings = remember { PhononSettings(context) }
    var savedText by rememberSaveable { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf(savedText ?: StudioDraft.text) }
    LaunchedEffect(Unit) {
        if (text == null) {
            val kept = StudioDraft.restore(context)
            if (text == null) text = kept
        }
    }
    fun edit(value: String) {
        text = value
        savedText = value.takeIf { it.length < StudioDraft.LONG }
        StudioDraft.keep(context, value)
    }

    var voiceName by rememberSaveable { mutableStateOf(settings.studioVoice ?: settings.defaultVoice) }
    var speed by rememberSaveable { mutableFloatStateOf(settings.studioSpeed) }
    var format by rememberSaveable { mutableStateOf(settings.studioFormat) }
    val voice = voices.firstOrNull { it.name == voiceName } ?: voices.firstOrNull()

    val state by StudioExport.state.collectAsStateWithLifecycle()
    val playing by preview.playing.collectAsStateWithLifecycle()
    val working = state is ExportState.Working
    var pending by rememberSaveable { mutableStateOf<String?>(null) } // what to do with the file
    var saving by remember { mutableStateOf(false) }
    var savedAs by rememberSaveable { mutableStateOf<String?>(null) }
    var failure by rememberSaveable { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    val needsArabic by produceState(false, text, voices) {
        value = withContext(Dispatchers.Default) { isArabic(text.orEmpty()) && voices.none { it.language == "ar" } }
    }

    val view = LocalView.current
    DisposableEffect(view, working) {
        view.keepScreenOn = working
        onDispose { view.keepScreenOn = false }
    }

    fun request(action: String) {
        val content = text ?: return
        val speaker = voice ?: return
        preview.stop()
        savedAs = null
        failure = null
        pending = action
        if (!StudioExport.isCurrent(ExportRequest(content, speaker.name, speed, format))) {
            StudioExport.start(context, content, speaker, speed, format)
        }
    }

    // Runs once the file is there, also after the screen was turned in the meantime.
    LaunchedEffect(state, pending) {
        val done = state as? ExportState.Done
        val action = pending
        if (state is ExportState.Failed) pending = null
        if (done == null || action == null) return@LaunchedEffect
        pending = null
        val made = if (done.file.extension == AudioFormat.MP3.extension) AudioFormat.MP3 else AudioFormat.WAV
        try {
            if (action == SHARE) {
                if (!open(context, shareIntent(context, done.file, made.mimeType))) failure = R.string.studio_share_failed
            } else {
                saving = true
                // Not in this effect: clearing `pending` restarts it.
                scope.launch {
                    try {
                        savedAs = withContext(Dispatchers.IO) { saveToDownloads(context, done.file, made.mimeType) }
                    } catch (e: IOException) {
                        Log.w(TAG, "Cannot save the audio", e)
                        failure = R.string.studio_save_failed
                    } catch (e: RuntimeException) {
                        // The media store and missing permissions report these.
                        Log.w(TAG, "Cannot save the audio", e)
                        failure = R.string.studio_save_failed
                    } finally {
                        saving = false
                    }
                }
            }
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Cannot share the audio", e)
            failure = R.string.studio_share_failed
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) request(SAVE) else failure = R.string.studio_need_permission
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TextCard(text.orEmpty(), ::edit)
        if (needsArabic) {
            PhononCard {
                Text(stringResource(R.string.studio_arabic_note), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onGetArabic) { Text(stringResource(R.string.studio_get_arabic)) }
            }
        }
        VoiceCard(voices, voice) {
            preview.stop()
            voiceName = it.name
            settings.studioVoice = it.name
        }
        SpeedCard(speed) {
            speed = it
            settings.studioSpeed = it
        }

        val ready = !text.isNullOrBlank() && voice != null && !working && !saving
        PhononCard {
            val listening = playing == VoicePreview.STUDIO
            OutlinedButton(
                onClick = {
                    if (listening) preview.stop() else preview.speak(text.orEmpty(), voice ?: return@OutlinedButton, speed)
                },
                enabled = listening || ready,
                modifier = Modifier.fillMaxWidth(),
                colors = outlinedLabelColors(),
            ) { Text(stringResource(if (listening) R.string.studio_stop else R.string.studio_listen)) }
            FormatChoice(format, enabled = !working) {
                format = it
                settings.studioFormat = it
            }
            val padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ButtonPair {
                Button(
                    onClick = {
                        val allowed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                            PackageManager.PERMISSION_GRANTED
                        if (allowed) request(SAVE) else permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    },
                    enabled = ready,
                    contentPadding = padding,
                ) { Text(stringResource(R.string.studio_save), textAlign = TextAlign.Center) }
                Button(onClick = { request(SHARE) }, enabled = ready, contentPadding = padding) {
                    Text(stringResource(R.string.studio_share), textAlign = TextAlign.Center)
                }
            }
            when (val now = state) {
                ExportState.Idle -> Unit
                is ExportState.Working -> {
                    Text(stringResource(R.string.studio_working), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { now.progress }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = {
                        pending = null
                        StudioExport.cancel()
                    }) { Text(stringResource(R.string.cancel)) }
                }
                is ExportState.Done -> Text(
                    stringResource(R.string.studio_ready, now.name, DateUtils.formatElapsedTime(now.seconds.toLong())),
                    style = MaterialTheme.typography.bodySmall,
                )
                is ExportState.Failed -> Text(
                    stringResource(now.messageRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            savedAs?.let { Text(stringResource(R.string.studio_saved, it), style = MaterialTheme.typography.bodyMedium) }
            failure?.let {
                Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Whether most letters of [text] are Arabic. */
private fun isArabic(text: String): Boolean {
    var letters = 0
    var arabic = 0
    for (char in text) {
        if (!char.isLetter()) continue
        letters++
        if (Character.UnicodeScript.of(char.code) == Character.UnicodeScript.ARABIC) arabic++
    }
    return arabic * 2 > letters
}
