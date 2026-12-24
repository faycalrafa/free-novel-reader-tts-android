package com.novelarrow.reader.data.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.cancellation.CancellationException

sealed interface ImportState {
    data object Idle : ImportState
    /** [index] counts the files from 1, [novel] the novels in the archive; [novels] is 0 for a single book. */
    data class Working(
        val name: String,
        val progress: Float,
        val index: Int,
        val count: Int,
        val novel: Int = 0,
        val novels: Int = 0,
    ) : ImportState
    data class Done(val novelId: String, val chapters: Int) : ImportState
    /** [isArchive] means the whole archive, not a file in it. */
    data class Failed(val reason: BookException.Reason, val name: String, val isArchive: Boolean = false) : ImportState
}

/**
 * Imports books one after the other, independent of any screen. The results follow when all files are through:
 * each failure, then the first imported book. [dismiss] moves on to the next result.
 */
object BookImports {

    private const val TAG = "BookImports"

    private class Item(val uri: Uri, val name: String, val mime: String?, val stream: InputStream?)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val queue = ArrayDeque<Item>()
    private val failures = ArrayDeque<ImportState.Failed>()
    private var done: ImportState.Done? = null
    private var current: Item? = null
    private var worker: Job? = null
    private var lastWorker: Job? = null
    private var index = 0
    private var count = 0

    private val _state = MutableStateFlow<ImportState>(ImportState.Idle)
    val state: StateFlow<ImportState> = _state.asStateFlow()

    /** Opens every file before it returns: the permission to read may end with the calling activity. */
    fun start(context: Context, uris: List<Uri>, mime: String? = null) {
        if (uris.isEmpty()) return
        val app = context.applicationContext
        val items = uris.distinct().map { open(app, it, mime) }
        val job = synchronized(lock) {
            queue += items
            if (worker != null) {
                count += items.size
                (_state.value as? ImportState.Working)?.let { _state.value = it.copy(count = count) }
                return
            }
            index = 0
            count = items.size
            _state.value = ImportState.Working(items.first().name, 0f, 1, count)
            val previous = lastWorker
            scope.launch(start = CoroutineStart.LAZY) {
                previous?.join()
                BookImporter.clearCache(app)
                work(BookImporter(app))
            }.also {
                worker = it
                lastWorker = it
            }
        }
        job.start()
    }

    /** Stops the running import and drops the waiting ones. Books that were already finished stay. */
    fun cancel() {
        val open = synchronized(lock) {
            val job = worker ?: return
            worker = null
            job.cancel()
            val streams = (queue + listOfNotNull(current)).mapNotNull { it.stream }
            queue.clear()
            failures.clear()
            current = null
            done = null
            _state.value = ImportState.Idle
            streams
        }
        // Closing also ends a read that waits for the network.
        scope.launch { open.forEach(::close) }
    }

    fun dismiss() = synchronized(lock) {
        if (worker == null) showNextResult()
    }

    private fun showNextResult() {
        _state.value = failures.removeFirstOrNull() ?: done?.also { done = null } ?: ImportState.Idle
    }

    private suspend fun work(importer: BookImporter) {
        val job = currentCoroutineContext().job
        while (true) {
            val item = synchronized(lock) {
                if (worker !== job) return
                current = queue.removeFirstOrNull()
                val next = current
                if (next == null) {
                    worker = null
                    showNextResult()
                    return
                }
                index++
                _state.value = ImportState.Working(next.name, 0f, index, count)
                next
            }
            fun update(change: (ImportState.Working) -> ImportState.Working) = synchronized(lock) {
                val shown = _state.value
                if (worker === job && shown is ImportState.Working) _state.value = change(shown)
            }
            val results = import(
                importer, item,
                onNovel = { name, novel, novels -> update { it.copy(name = name, novel = novel, novels = novels) } },
                onProgress = { progress -> update { it.copy(progress = progress) } },
            )
            synchronized(lock) {
                if (worker !== job) return
                failures += results.filterIsInstance<ImportState.Failed>()
                if (done == null) done = results.filterIsInstance<ImportState.Done>().firstOrNull()
            }
        }
    }

    private suspend fun import(
        importer: BookImporter,
        item: Item,
        onNovel: (String, Int, Int) -> Unit,
        onProgress: (Float) -> Unit,
    ): List<ImportState> = try {
        val stream = item.stream ?: throw BookException(BookException.Reason.NOT_READABLE)
        val result = importer.import(item.uri, item.name, item.mime, stream, onNovel, onProgress)
        result.failures.map { ImportState.Failed(it.reason, it.name, it.isArchive) } +
            result.novels.take(1).map { ImportState.Done(it.id, it.chapterCount) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: BookException) {
        AppLogger.w(TAG, "Import failed: ${e.reason}", e)
        listOf(ImportState.Failed(e.reason, item.name, e.isArchive))
    } catch (e: OutOfMemoryError) {
        AppLogger.e(TAG, "Not enough memory to import the book", e)
        listOf(ImportState.Failed(BookException.Reason.TOO_LARGE, item.name))
    } catch (e: Exception) {
        AppLogger.e(TAG, "Import failed", e)
        listOf(ImportState.Failed(BookException.Reason.NOT_READABLE, item.name))
    }

    private fun open(context: Context, uri: Uri, mime: String?): Item {
        val fallback = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Book"
        val stream = try {
            BookImporter.openBook(context, uri)
        } catch (e: BookException) {
            AppLogger.w(TAG, "A book could not be opened", e)
            return Item(uri, fallback, mime, null)
        }
        return try {
            val name = context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
            Item(uri, name?.takeIf { it.isNotBlank() } ?: fallback, context.contentResolver.getType(uri) ?: mime, stream)
        } catch (e: Exception) {
            AppLogger.w(TAG, "The name of the book is unknown", e)
            Item(uri, fallback, mime, stream)
        }
    }

    private fun close(stream: InputStream) {
        try {
            stream.close()
        } catch (e: IOException) {
            AppLogger.w(TAG, "Failed to close a book", e)
        }
    }
}
