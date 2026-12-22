package com.novelarrow.reader.data.repository

import android.system.Os
import com.novelarrow.reader.util.AppLogger
import java.io.File
import java.util.Locale

internal object FileIdentityDeduplicator {

    private const val TAG = "FileIdentityDedup"

    fun identityKey(file: File): String {
        if (file.exists()) {
            try {
                val st = Os.stat(file.absolutePath)
                if (st.st_ino != 0L) {
                    return "ino:${st.st_dev}:${st.st_ino}"
                }
            } catch (t: Throwable) {
                AppLogger.d(TAG, "Os.stat failed for ${file.absolutePath}: ${t.message}")
            }
        }
        val canonical = try {
            file.canonicalPath
        } catch (e: Exception) {
            AppLogger.d(TAG, "canonicalPath failed for ${file.absolutePath}: ${e.message}")
            file.absolutePath
        }
        return if (canonical.startsWith("/storage/") || canonical.startsWith("/sdcard/")) {
            "path:${canonical.lowercase(Locale.ROOT)}"
        } else {
            "path:$canonical"
        }
    }

    fun deduplicateDirectories(dirs: List<File>): List<File> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<File>()
        for (dir in dirs) {
            if (seen.add(identityKey(dir))) {
                result.add(dir)
            }
        }
        return result
    }
}
