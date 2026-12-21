package com.novelarrow.reader.data.repository

import com.novelarrow.reader.util.AppLogger
import java.io.File

internal object DirectoryFingerprint {

    private const val TAG = "DirectoryFingerprint"

    fun computeLocal(dir: File): String {
        return try {
            if (!dir.exists() || !dir.isDirectory) return ""
            val entries = dir.listFiles() ?: return ""
            val sortedEntries = entries.sortedBy { it.name }

            var fileCount = 0
            var maxLastModified = 0L
            var nameHash = 17

            for (entry in sortedEntries) {
                val name = entry.name
                if (name.startsWith(".")) continue
                if (entry.isDirectory) {
                    nameHash = 31 * nameHash + name.hashCode()
                    val dirMod = entry.lastModified()
                    if (dirMod > maxLastModified) maxLastModified = dirMod
                    val subEntries = entry.listFiles()
                    if (subEntries != null) {
                        for (child in subEntries.sortedBy { it.name }) {
                            val childName = child.name
                            if (childName.startsWith(".")) continue
                            fileCount++
                            val mod = child.lastModified()
                            if (mod > maxLastModified) maxLastModified = mod
                            nameHash = 31 * nameHash + childName.hashCode()
                        }
                    }
                } else {
                    fileCount++
                    val mod = entry.lastModified()
                    if (mod > maxLastModified) maxLastModified = mod
                    nameHash = 31 * nameHash + name.hashCode()
                }
            }

            "$fileCount|$maxLastModified|$nameHash"
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed computing directory fingerprint for ${dir.absolutePath}: ${e.message}", e)
            ""
        }
    }

    fun computeSafCountSignature(count: Int, latestModMs: Long): String {
        return "saf|$count|$latestModMs"
    }
}
