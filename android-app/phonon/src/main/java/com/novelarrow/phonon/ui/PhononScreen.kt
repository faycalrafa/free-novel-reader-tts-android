package com.novelarrow.phonon.ui

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novelarrow.phonon.engine.EngineState
import com.novelarrow.phonon.engine.PackDownloads
import com.novelarrow.phonon.engine.PackState
import com.novelarrow.phonon.engine.PhononEngine
import com.novelarrow.phonon.engine.PhononSettings
import com.novelarrow.phonon.engine.PhononVoice
import com.novelarrow.phonon.engine.VoiceCatalog
import com.novelarrow.phonon.theme.hairlineBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val BOOK_READER = "com.novelarrow.reader"

/** What the screen reads from disk. */
private data class ScreenData(
    val voices: List<PhononVoice>,
    val defaultVoice: String?,
    val guideDismissed: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhononScreen() {
    val context = LocalContext.current.applicationContext
    val engine by PhononEngine.state.collectAsStateWithLifecycle()
    val packs by PackDownloads.states.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    val preview = remember { VoicePreview(context) }
    DisposableEffect(preview) { onDispose { preview.close() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { preview.stop() }
    LaunchedEffect(Unit) { PhononEngine.prepare(context) }

    // Changes when a pack is installed or removed, not on every step of a download.
    val packChanges = packs.filterValues { it !is PackState.Downloading }
    var choices by remember { mutableIntStateOf(0) } // counts the user's changes to the settings
    val data by produceState<ScreenData?>(null, packChanges, choices) {
        value = withContext(Dispatchers.IO) {
            val settings = PhononSettings(context)
            ScreenData(VoiceCatalog.all(context), settings.defaultVoice, settings.isGuideDismissed)
        }
    }
    // BookReader may be installed while this app is in the background.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }
    var bookReader by remember { mutableStateOf<Intent?>(null) }
    LaunchedEffect(resumes) {
        bookReader = withContext(Dispatchers.IO) {
            context.packageManager.getLaunchIntentForPackage(BOOK_READER)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Phonon Voices", style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            StatusCard(engine) { PhononEngine.prepare(context) }
            if (data?.guideDismissed == false) {
                GuideCard(
                    onOpen = bookReader?.let { intent -> { open(context, intent) } },
                    onDismiss = {
                        PhononSettings(context).isGuideDismissed = true
                        choices++
                    },
                )
            }
            SecondaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
                listOf("Voices", "Languages", "About").forEachIndexed { index, title ->
                    Tab(
                        selected = tab == index,
                        onClick = {
                            if (tab != index) preview.stop()
                            tab = index
                        },
                        text = { Text(title) },
                    )
                }
            }
            when (tab) {
                0 -> data?.let { loaded ->
                    VoicesTab(loaded.voices, loaded.defaultVoice, preview) { voice ->
                        PhononSettings(context).defaultVoice = voice.name
                        choices++
                    }
                }
                1 -> LanguagesTab(packs)
                else -> AboutTab()
            }
        }
    }
}

/** Starts another app's screen. Returns false, and logs, if the phone has none for [intent]. */
internal fun open(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: RuntimeException) {
    // No such screen, or one that other apps may not start.
    Log.w("PhononScreen", "Cannot open $intent", e)
    false
}

@Composable
internal fun PhononCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = hairlineBorder(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun StatusCard(state: EngineState, onRetry: () -> Unit) {
    when (state) {
        EngineState.Ready -> Unit
        EngineState.Preparing -> PhononCard {
            Text(
                "Preparing the voices. This happens once after installing.",
                style = MaterialTheme.typography.bodyMedium,
            )
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        is EngineState.Failed -> PhononCard {
            Text(
                state.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = onRetry) { Text("Try again") }
        }
    }
}

@Composable
private fun GuideCard(onOpen: (() -> Unit)?, onDismiss: () -> Unit) {
    PhononCard {
        Text("Use it in BookReader", style = MaterialTheme.typography.titleMedium)
        Text(
            "Open Voice Engine in BookReader, tap Switch Engine and choose Phonon Voices.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onOpen != null) TextButton(onClick = onOpen) { Text("Open BookReader") }
            TextButton(onClick = onDismiss) { Text("Got it") }
        }
    }
}
