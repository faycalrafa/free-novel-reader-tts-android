package com.novelarrow.reader.util

import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

@Serializable
internal data class PersistedErrorEntry(
    val timestampMillis: Long,
    val tag: String,
    val message: String,
    val stackTrace: String? = null,
    val isCrash: Boolean = false
)

internal object PersistentErrorLogStore {

    const val RETENTION_48H_MS = 48L * 60L * 60L * 1000L
    const val MAX_PERSISTED_ERRORS = 500
    private const val FILE_NAME = "error_crash_logs_48h.jsonl"
    private const val LOG_TAG = "PersistentErrorLogStore"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val lock = Any()

    @Volatile
    private var logFile: File? = null

    fun init(filesDir: File) {
        synchronized(lock) {
            logFile = File(filesDir, FILE_NAME)
        }
    }

    fun loadAndPrune(nowMillis: Long = System.currentTimeMillis()): List<PersistedErrorEntry> {
        synchronized(lock) {
            val file = logFile ?: return emptyList()
            if (!file.exists()) return emptyList()

            val rawLines = try {
                file.readLines(Charsets.UTF_8)
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Failed to read persisted error log file: ${e.message}", e)
                return emptyList()
            }

            val cutoff = nowMillis - RETENTION_48H_MS
            val parsed = mutableListOf<PersistedErrorEntry>()
            var hadMalformedOrBlank = false

            for (line in rawLines) {
                if (line.isBlank()) {
                    hadMalformedOrBlank = true
                    continue
                }
                try {
                    parsed.add(json.decodeFromString<PersistedErrorEntry>(line))
                } catch (e: Exception) {
                    hadMalformedOrBlank = true
                    Log.w(LOG_TAG, "Skipping malformed persisted error log line: ${e.message}")
                }
            }

            val pruned = parsed
                .filter { it.timestampMillis >= cutoff }
                .sortedByDescending { it.timestampMillis }
                .take(MAX_PERSISTED_ERRORS)

            val wasPruned = pruned.size != parsed.size
            if (hadMalformedOrBlank || wasPruned) {
                rewriteLocked(file, pruned)
            }
            return pruned
        }
    }

    fun appendSync(entry: PersistedErrorEntry) {
        synchronized(lock) {
            val file = logFile ?: return
            try {
                file.parentFile?.let { parent ->
                    if (!parent.exists()) {
                        parent.mkdirs()
                    }
                }
                val line = json.encodeToString(entry) + "\n"
                FileOutputStream(file, true).use { fos ->
                    fos.write(line.toByteArray(Charsets.UTF_8))
                    fos.flush()
                    try {
                        fos.fd.sync()
                    } catch (e: Exception) {
                        Log.w(LOG_TAG, "fd.sync failed for error log: ${e.message}")
                    }
                }
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Failed to append persisted error log: ${e.message}", e)
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            val file = logFile ?: return
            try {
                if (file.exists()) {
                    file.delete()
                }
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Failed to clear persisted error log: ${e.message}", e)
            }
        }
    }

    private fun rewriteLocked(file: File, entries: List<PersistedErrorEntry>) {
        val content = buildString {
            for (entry in entries) {
                append(json.encodeToString(entry))
                append('\n')
            }
        }
        val tmpFile = File(file.parentFile, "$FILE_NAME.tmp")
        try {
            tmpFile.parentFile?.let { parent ->
                if (!parent.exists()) parent.mkdirs()
            }
            FileOutputStream(tmpFile, false).use { fos ->
                fos.write(content.toByteArray(Charsets.UTF_8))
                fos.flush()
                try {
                    fos.fd.sync()
                } catch (e: Exception) {
                    Log.w(LOG_TAG, "fd.sync failed for temp error log: ${e.message}")
                }
            }
            if (!tmpFile.renameTo(file)) {
                file.writeText(content, Charsets.UTF_8)
                tmpFile.delete()
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed to rewrite persisted error log atomically: ${e.message}", e)
            try {
                if (tmpFile.exists()) tmpFile.delete()
                file.writeText(content, Charsets.UTF_8)
            } catch (fallbackErr: Exception) {
                Log.e(LOG_TAG, "Fallback rewrite of persisted error log failed: ${fallbackErr.message}", fallbackErr)
            }
        }
    }
}
