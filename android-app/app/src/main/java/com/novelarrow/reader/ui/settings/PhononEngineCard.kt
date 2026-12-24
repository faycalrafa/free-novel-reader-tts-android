package com.novelarrow.reader.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.novelarrow.reader.R
import com.novelarrow.reader.data.updater.PhononEngineManager
import com.novelarrow.reader.data.updater.PhononEngineStatus
import com.novelarrow.reader.theme.hairlineBorder
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.launch

private const val TAG = "PhononEngineCard"

/** Offers the Phonon Voices speech engine: get it, update it, use it or manage its voices. */
@Composable
internal fun PhononEngineCard(
    activeEnginePackage: String?,
    onUseEngine: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by PhononEngineManager.status.collectAsState()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch { PhononEngineManager.refresh(context) }
    }

    Card(
        border = hairlineBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Phonon Voices",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            )
            when (val current = status) {
                is PhononEngineStatus.NotInstalled -> {
                    PhononNote(stringResource(R.string.settings_phonon_note))
                    val label = current.release?.let { stringResource(R.string.settings_phonon_get_size, megabytes(it.size)) }
                        ?: stringResource(R.string.settings_phonon_get)
                    PhononButton(label, Modifier.fillMaxWidth()) { PhononEngineManager.download(context) }
                }
                is PhononEngineStatus.Downloading -> {
                    LinearProgressIndicator(
                        progress = { current.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    PhononNote("${(current.progress * 100).toInt()}%")
                    PhononButton(stringResource(R.string.common_cancel), Modifier.fillMaxWidth()) { PhononEngineManager.cancel(context) }
                }
                is PhononEngineStatus.ReadyToInstall -> {
                    PhononButton(stringResource(R.string.common_install), Modifier.fillMaxWidth()) {
                        PhononEngineManager.install(context, current.file)
                    }
                }
                is PhononEngineStatus.Failed -> {
                    PhononNote(stringResource(current.messageRes))
                    PhononButton(stringResource(R.string.common_try_again), Modifier.fillMaxWidth()) { PhononEngineManager.download(context) }
                }
                is PhononEngineStatus.Installed -> InstalledActions(activeEnginePackage, onUseEngine)
                is PhononEngineStatus.UpdateAvailable -> {
                    InstalledActions(activeEnginePackage, onUseEngine)
                    PhononButton(stringResource(R.string.settings_phonon_update, current.release.versionName), Modifier.fillMaxWidth()) {
                        PhononEngineManager.download(context)
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledActions(activeEnginePackage: String?, onUseEngine: (String) -> Unit) {
    val context = LocalContext.current
    val active = activeEnginePackage == PhononEngineManager.PACKAGE
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!active) {
            PhononButton(stringResource(R.string.settings_phonon_use), Modifier.weight(1f)) { onUseEngine(PhononEngineManager.PACKAGE) }
        }
        PhononButton(if (active) stringResource(R.string.settings_phonon_manage_voices) else stringResource(R.string.settings_phonon_manage), Modifier.weight(1f)) {
            openPhonon(context)
        }
    }
}

@Composable
private fun PhononNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun PhononButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = modifier
    ) {
        Text(label, fontSize = 12.sp)
    }
}

private fun megabytes(bytes: Long): Long = (bytes + 512 * 1024) / (1024 * 1024)

private fun openPhonon(context: Context) {
    try {
        val intent = context.packageManager.getLaunchIntentForPackage(PhononEngineManager.PACKAGE)
        if (intent == null) {
            AppLogger.w(TAG, "Phonon Voices has no launch intent")
            return
        }
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        AppLogger.w(TAG, "Could not open Phonon Voices: ${e.message}", e)
    }
}
