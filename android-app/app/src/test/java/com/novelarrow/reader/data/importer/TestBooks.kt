package com.novelarrow.reader.data.importer

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal const val ARABIC = "كان يا ما كان في قديم الزمان رجل يحب القراءة كثيرا."

internal fun file(directory: File, name: String, bytes: ByteArray): File =
    File(directory, name).apply { writeBytes(bytes) }

internal fun zip(directory: File, name: String, vararg entries: Pair<String, String>): File {
    val target = File(directory, name)
    ZipOutputStream(target.outputStream()).use { out ->
        for ((path, content) in entries) {
            val bytes = content.toByteArray()
            val entry = ZipEntry(path)
            // Real books store the type entry uncompressed so it can be read from the first bytes.
            if (path == "mimetype") {
                entry.method = ZipEntry.STORED
                entry.size = bytes.size.toLong()
                entry.crc = CRC32().apply { update(bytes) }.value
            }
            out.putNextEntry(entry)
            out.write(bytes)
            out.closeEntry()
        }
    }
    return target
}

internal fun truncated(source: File): File =
    file(source.parentFile!!, "cut-${source.name}", source.readBytes().copyOf((source.length() / 2).toInt()))

internal fun assertRejected(vararg reasons: BookException.Reason, read: () -> Book) {
    try {
        read()
        fail("Expected ${reasons.toList()}")
    } catch (e: BookException) {
        assertTrue("Got ${e.reason}", e.reason in reasons)
    }
}

internal fun assertBroken(read: () -> Book) =
    assertRejected(BookException.Reason.DAMAGED, BookException.Reason.NO_TEXT, read = read)
