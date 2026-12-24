package com.novelarrow.reader.ui.importer

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import com.novelarrow.reader.R
import com.novelarrow.reader.data.importer.BookException.Reason
import com.novelarrow.reader.data.importer.BookImports
import com.novelarrow.reader.data.importer.ImportState
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.util.AppLogger

private const val TAG = "BookImportHost"

private val ARCHIVE_TYPES = arrayOf(
    "application/zip",
    "application/x-zip-compressed",
    "application/gzip",
    "application/x-gzip",
    "application/x-tar",
    "application/x-compressed-tar",
    "application/octet-stream",
)

/** File managers report many book formats only as `application/octet-stream`. Archives work here too. */
private val BOOK_TYPES = arrayOf(
    "application/pdf",
    "application/epub+zip",
    "application/x-mobipocket-ebook",
    "application/vnd.amazon.ebook",
    "application/x-fictionbook+xml",
    "application/x-zip-compressed-fb2",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.oasis.opendocument.text",
    "application/rtf",
    "application/xhtml+xml",
    "text/rtf",
    "text/html",
    "text/markdown",
    "text/plain",
) + ARCHIVE_TYPES

/** The files that another app opens with or shares to this one; empty for shared text and links. */
fun bookUris(intent: Intent): List<Uri> = when (intent.action) {
    Intent.ACTION_VIEW -> listOfNotNull(intent.data)
    Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
    Intent.ACTION_SEND_MULTIPLE ->
        IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty().filterNotNull()
    else -> emptyList()
}

@Composable
fun rememberBookPicker(): () -> Unit = rememberPicker(BOOK_TYPES)

@Composable
fun rememberArchivePicker(): () -> Unit = rememberPicker(ARCHIVE_TYPES)

@Composable
private fun rememberPicker(types: Array<String>): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        BookImports.start(context, uris)
    }
    return remember(launcher, context, types) {
        {
            try {
                launcher.launch(types)
            } catch (e: ActivityNotFoundException) {
                AppLogger.w(TAG, "No file picker on this device", e)
                Toast.makeText(context, context.getString(R.string.dialogs_import_no_picker), Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** Shows the running import and its result, and opens the finished book. */
@Composable
fun BookImportHost(onOpenNovel: (Novel) -> Unit) {
    val state by BookImports.state.collectAsState()
    val context = LocalContext.current
    val openNovel by rememberUpdatedState(onOpenNovel)

    when (val shown = state) {
        ImportState.Idle -> Unit
        is ImportState.Working -> ProgressDialog(shown)
        is ImportState.Failed -> AlertDialog(
            onDismissRequest = { BookImports.dismiss() },
            title = { Text(stringResource(R.string.dialogs_import_failed)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BookName(shown.name)
                    Text(if (shown.isArchive) archiveMessage(shown.reason) else message(shown.reason))
                }
            },
            confirmButton = { TextButton(onClick = { BookImports.dismiss() }) { Text(stringResource(R.string.common_ok)) } },
        )
        is ImportState.Done -> LaunchedEffect(shown) {
            val novel = LibraryRepository(context).getNovel(shown.novelId)
            BookImports.dismiss()
            if (novel != null) openNovel(novel) else AppLogger.w(TAG, "The imported book is no longer in the library")
        }
    }
}

@Composable
private fun ProgressDialog(state: ImportState.Working) {
    AlertDialog(
        onDismissRequest = {},
        title = {
            Text(
                if (state.count > 1) stringResource(R.string.dialogs_import_opening_of, state.index, state.count)
                else stringResource(R.string.dialogs_import_opening)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BookName(state.name)
                if (state.novels > 0) Text(stringResource(R.string.dialogs_import_novel_of, state.novel, state.novels))
                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { BookImports.cancel() }) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun BookName(name: String) {
    Text(
        text = name,
        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun archiveMessage(reason: Reason): String = when (reason) {
    Reason.NO_TEXT -> stringResource(R.string.dialogs_import_archive_empty)
    Reason.LOCKED -> stringResource(R.string.dialogs_import_archive_locked)
    Reason.TOO_LARGE -> stringResource(R.string.dialogs_import_archive_too_large)
    else -> message(reason)
}

@Composable
private fun message(reason: Reason): String = stringResource(when (reason) {
    Reason.UNSUPPORTED -> R.string.dialogs_import_unsupported
    Reason.LOCKED -> R.string.dialogs_import_locked
    Reason.PROTECTED -> R.string.dialogs_import_protected
    Reason.NO_TEXT -> R.string.dialogs_import_no_text
    Reason.DAMAGED -> R.string.dialogs_import_damaged
    Reason.TOO_LARGE -> R.string.dialogs_import_too_large
    Reason.NO_SPACE -> R.string.dialogs_import_no_space
    Reason.NOT_READABLE -> R.string.dialogs_import_not_readable
})
