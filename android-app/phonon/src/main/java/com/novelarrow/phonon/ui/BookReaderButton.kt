package com.novelarrow.phonon.ui

import android.content.Intent
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novelarrow.phonon.R
import com.novelarrow.phonon.engine.BookReaderInstaller
import com.novelarrow.phonon.engine.InstallState
import com.novelarrow.phonon.theme.hairlineBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Opens BookReader, or offers to install it. */
@Composable
fun BookReaderButton() {
    val context = LocalContext.current
    var launch by remember { mutableStateOf<Intent?>(null) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var wanted by rememberSaveable { mutableStateOf(false) } // the user tapped Install
    var awaitingPermission by rememberSaveable { mutableStateOf(false) }
    val state by BookReaderInstaller.state.collectAsStateWithLifecycle()

    fun install() {
        val ready = state as? InstallState.ReadyToInstall ?: return
        awaitingPermission = !BookReaderInstaller.install(context, ready.file)
    }

    // BookReader may be installed, or installing allowed, while this app is in the background.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        resumes++
        if (awaitingPermission) {
            awaitingPermission = false
            if (context.packageManager.canRequestPackageInstalls()) install()
        }
    }
    LaunchedEffect(resumes) {
        launch = withContext(Dispatchers.IO) {
            context.packageManager.getLaunchIntentForPackage(BookReaderInstaller.PACKAGE)
        }
        if (launch != null) {
            asking = false
            BookReaderInstaller.reset()
        }
    }
    LaunchedEffect(state) {
        if (wanted && state is InstallState.ReadyToInstall) {
            wanted = false
            install()
        }
    }

    FilledTonalButton(
        onClick = {
            val intent = launch
            // A launch intent can be outdated: BookReader may have been removed or disabled since.
            if (intent == null || !open(context, intent)) {
                asking = true
                BookReaderInstaller.refresh()
            }
        },
        modifier = Modifier.padding(end = 8.dp),
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
    ) {
        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
        Text(
            stringResource(R.string.book_reader),
            Modifier.padding(start = ButtonDefaults.IconSpacing),
        )
    }

    if (asking) {
        InstallDialog(
            state = state,
            onInstall = {
                if (state is InstallState.ReadyToInstall) {
                    install()
                } else {
                    wanted = true
                    BookReaderInstaller.download(context)
                }
            },
            onCancel = {
                wanted = false
                BookReaderInstaller.cancel()
                asking = false
            },
            onHide = { asking = false },
        )
    }
}

@Composable
private fun InstallDialog(state: InstallState, onInstall: () -> Unit, onCancel: () -> Unit, onHide: () -> Unit) {
    val release by BookReaderInstaller.release.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onHide,
        modifier = Modifier.border(hairlineBorder(), MaterialTheme.shapes.extraLarge),
        title = { Text(stringResource(R.string.reader_missing_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.reader_missing_text))
                release?.let {
                    val megabytes = stringResource(R.string.megabytes, (it.size / 1_000_000.0).roundToInt())
                    Text(stringResource(R.string.reader_size, megabytes))
                }
                when (state) {
                    InstallState.Idle -> Unit
                    is InstallState.Downloading -> {
                        Text(stringResource(R.string.reader_downloading))
                        LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                        Text(stringResource(R.string.percent, (state.progress * 100).roundToInt()))
                    }
                    is InstallState.ReadyToInstall -> Text(stringResource(R.string.reader_ready))
                    is InstallState.Failed -> Text(
                        stringResource(state.messageRes),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            if (state !is InstallState.Downloading) {
                TextButton(onClick = onInstall) {
                    val label = if (state is InstallState.Failed) R.string.try_again else R.string.install
                    Text(stringResource(label))
                }
            }
        },
        dismissButton = {
            if (state is InstallState.Downloading) {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
            } else {
                TextButton(onClick = onHide) { Text(stringResource(R.string.not_now)) }
            }
        },
    )
}
