package com.novelarrow.phonon.studio

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val FOLDER = "Phonon Voices"
private const val NAME_LENGTH = 40
private const val FORBIDDEN = "/\\?%*:|\"<>"
private const val TAG = "AudioFiles"

/** A file name from the first words of [text], without an extension. */
fun audioName(text: String): String {
    val name = StringBuilder()
    for (word in text.take(1000).split(Regex("""\s+"""))) {
        val clean = word.filterNot { it in FORBIDDEN || it.isISOControl() }.trimStart('.')
        if (clean.isEmpty()) continue
        if (name.isEmpty()) {
            name.append(clean.take(NAME_LENGTH))
            if (name.last().isHighSurrogate()) name.setLength(name.length - 1)
        } else if (name.length + 1 + clean.length <= NAME_LENGTH) {
            name.append(' ').append(clean)
        } else {
            break
        }
    }
    return name.toString().takeIf { it.any(Char::isLetterOrDigit) } ?: "Phonon"
}

/** [fileName], or with " (2)", " (3)" and so on when it is taken. */
internal fun freeName(fileName: String, isTaken: (String) -> Boolean): String {
    if (!isTaken(fileName)) return fileName
    val base = fileName.substringBeforeLast('.')
    val extension = fileName.substringAfterLast('.')
    return generateSequence(2) { it + 1 }.map { "$base ($it).$extension" }.first { !isTaken(it) }
}

/**
 * Copies [file] to Download/Phonon Voices and returns the name it got. Before Android 10 the caller
 * needs the storage permission. Call it off the main thread.
 */
fun saveToDownloads(context: Context, file: File, mimeType: String): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        saveToMediaStore(context, file, mimeType)
    } else {
        saveToFolder(context, file, mimeType)
    }

@RequiresApi(Build.VERSION_CODES.Q)
private fun saveToMediaStore(context: Context, file: File, mimeType: String): String {
    val resolver = context.contentResolver
    val downloads = MediaStore.Downloads.EXTERNAL_CONTENT_URI
    val path = "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER"
    val name = freeName(file.name) { wanted ->
        val where = "${MediaStore.Downloads.RELATIVE_PATH} = ? AND ${MediaStore.Downloads.DISPLAY_NAME} = ?"
        resolver.query(downloads, arrayOf(MediaStore.Downloads._ID), where, arrayOf("$path/", wanted), null)
            ?.use { it.count > 0 } ?: false
    }
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, name)
        put(MediaStore.Downloads.MIME_TYPE, mimeType)
        put(MediaStore.Downloads.RELATIVE_PATH, path)
        put(MediaStore.Downloads.IS_PENDING, 1)
    }
    val uri = resolver.insert(downloads, values) ?: throw IOException("Cannot create $name")
    var saved = false
    try {
        val out = resolver.openOutputStream(uri) ?: throw IOException("Cannot write $name")
        out.use { target -> file.inputStream().use { it.copyTo(target) } }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        saved = true
    } finally {
        if (!saved) resolver.delete(uri, null, null)
    }
    return name
}

@Suppress("DEPRECATION") // the only way before Android 10
private fun saveToFolder(context: Context, file: File, mimeType: String): String {
    val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER)
    if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Cannot create $folder")
    val target = File(folder, freeName(file.name) { File(folder, it).exists() })
    var saved = false
    try {
        file.copyTo(target)
        saved = true
    } finally {
        if (!saved && target.exists() && !target.delete()) Log.w(TAG, "Cannot delete $target")
    }
    MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf(mimeType), null)
    return target.name
}

/** A chooser that sends [file] to another app. */
fun shareIntent(context: Context, file: File, mimeType: String): Intent {
    val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(file.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return Intent.createChooser(send, null)
}

/**
 * The studio's text while the process lives. Texts too long for the saved screen state are also
 * written to the cache.
 */
object StudioDraft {
    /** From this length on the text is kept in a file. */
    const val LONG = 50_000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var writing: Job? = null

    var text: String? = null
        private set

    private fun file(context: Context) = File(context.cacheDir, "studio-text.txt")

    fun keep(context: Context, value: String) {
        text = value
        val target = file(context.applicationContext)
        writing?.cancel()
        writing = scope.launch {
            delay(500) // not on every key
            try {
                if (value.length >= LONG) {
                    target.writeText(value)
                } else if (target.exists() && !target.delete()) {
                    Log.w(TAG, "Cannot delete $target")
                }
            } catch (e: IOException) {
                Log.w(TAG, "Cannot keep the text", e)
            }
        }
    }

    /** The kept text, or an empty one. */
    suspend fun restore(context: Context): String = text ?: withContext(Dispatchers.IO) {
        try {
            file(context).takeIf { it.isFile }?.readText().orEmpty()
        } catch (e: IOException) {
            Log.w(TAG, "Cannot read the kept text", e)
            ""
        }
    }
}
