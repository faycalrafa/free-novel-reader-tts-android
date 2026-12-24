package com.novelarrow.phonon.engine

import android.util.Log
import androidx.annotation.StringRes
import com.novelarrow.phonon.R
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** A failure the user is told about in their language. [message] is only for the log. */
class UserError(@param:StringRes val messageRes: Int, message: String, val args: List<Any> = emptyList()) :
    IOException(message)

/** Verifies and unpacks a language pack. Nothing appears at the target unless all of it is good. */
object PackInstaller {
    private const val TAG = "PackInstaller"
    private const val MAX_UNPACKED = 160L * 1024 * 1024
    private const val TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 5

    fun download(
        pack: LanguagePack,
        target: File,
        isCancelled: () -> Boolean,
        onBytes: (Long) -> Unit,
    ) {
        var url = URL(LanguagePacks.url(pack))
        repeat(MAX_REDIRECTS) {
            checkCancelled(isCancelled)
            if (url.protocol != "https") throw UserError(R.string.pack_insecure, "Insecure address")
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                val code = connection.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = connection.getHeaderField("Location")
                        ?: throw answered(code)
                    url = URL(url, location)
                } else {
                    if (code != HttpURLConnection.HTTP_OK) throw answered(code)
                    connection.inputStream.use { install(pack, target, it, isCancelled, onBytes) }
                    return
                }
            } finally {
                connection.disconnect()
            }
        }
        throw UserError(R.string.pack_redirects, "Too many redirects")
    }

    fun install(
        pack: LanguagePack,
        target: File,
        input: InputStream,
        isCancelled: () -> Boolean,
        onBytes: (Long) -> Unit,
    ) {
        val root = target.absoluteFile.parentFile ?: throw noFolder()
        if (!root.isDirectory && !root.mkdirs()) throw noFolder()
        if (root.usableSpace < pack.bytes + MAX_UNPACKED) throw UserError(R.string.not_enough_storage, "Not enough free storage")
        val stage = File(root, ".incoming-${pack.code}")
        delete(stage)
        try {
            val files = File(stage, "files")
            if (!File(files, "voices").mkdirs()) throw noFolder()
            val zip = File(stage, "pack.zip")
            receive(pack, zip, input, isCancelled, onBytes)
            unpack(pack, zip, files, isCancelled)
            delete(zip)
            delete(File(files, "default-voice.safetensors"))
            checkCancelled(isCancelled)
            if (!files.renameTo(target)) throw UserError(R.string.pack_save_failed, "Cannot rename to $target")
        } finally {
            delete(stage)
        }
    }

    private fun receive(
        pack: LanguagePack,
        zip: File,
        input: InputStream,
        isCancelled: () -> Boolean,
        onBytes: (Long) -> Unit,
    ) {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(128 * 1024)
        var received = 0L
        zip.outputStream().use { output ->
            while (true) {
                checkCancelled(isCancelled)
                val count = input.read(buffer)
                if (count < 0) break
                received += count
                if (received > pack.bytes) throw damaged()
                output.write(buffer, 0, count)
                hash.update(buffer, 0, count)
                onBytes(received)
            }
        }
        val digest = hash.digest().joinToString("") { "%02x".format(it) }
        if (received != pack.bytes || digest != pack.sha256) throw damaged()
    }

    private fun unpack(pack: LanguagePack, zip: File, files: File, isCancelled: () -> Boolean) {
        // Only these exact names are written, so no entry can leave the folder.
        val remaining = LanguagePacks.members(pack).toMutableSet()
        val buffer = ByteArray(128 * 1024)
        var unpacked = 0L
        ZipInputStream(zip.inputStream().buffered()).use { archive ->
            while (true) {
                val entry = archive.nextEntry ?: break
                if (entry.isDirectory || !remaining.remove(entry.name)) throw damaged()
                File(files, entry.name).outputStream().use { output ->
                    while (true) {
                        checkCancelled(isCancelled)
                        val count = archive.read(buffer)
                        if (count < 0) break
                        unpacked += count
                        if (unpacked > MAX_UNPACKED) throw damaged()
                        output.write(buffer, 0, count)
                    }
                }
            }
        }
        if (remaining.isNotEmpty()) throw damaged()
    }

    private fun damaged() = UserError(R.string.pack_damaged, "The pack is damaged")

    private fun noFolder() = UserError(R.string.pack_folder_unavailable, "The language folder is unavailable")

    private fun answered(code: Int) =
        UserError(R.string.pack_server_error, "The server answered $code", listOf(code))

    private fun checkCancelled(isCancelled: () -> Boolean) {
        if (isCancelled()) throw InterruptedIOException("Cancelled")
    }

    private fun delete(file: File) {
        if (file.exists() && !file.deleteRecursively()) Log.w(TAG, "Could not delete $file")
    }
}
