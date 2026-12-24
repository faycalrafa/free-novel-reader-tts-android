package com.novelarrow.reader.data.importer

import java.io.IOException
import java.io.RandomAccessFile

/** Lists the files of a tar archive, with the long names of GNU tar and pax. */
internal object TarReader {

    private const val BLOCK = 512
    private const val MAX_NAME_BYTES = 1024 * 1024L

    fun entries(file: RandomAccessFile, maxEntries: Int): List<ArchiveEntry> {
        val entries = mutableListOf<ArchiveEntry>()
        val header = ByteArray(BLOCK)
        var longName: String? = null
        var longSize: Long? = null
        var position = 0L
        var count = 0
        while (position + BLOCK <= file.length()) {
            file.seek(position)
            file.readFully(header)
            if (header.all { it.toInt() == 0 }) break
            if (!hasValidChecksum(header)) throw IOException("Damaged tar header")
            if (++count > maxEntries) throw archiveError(BookException.Reason.TOO_LARGE)
            val type = header[156].toInt().toChar()
            val size = (if (type in "xgLK") null else longSize) ?: number(header, 124, 12)
            if (size < 0) throw IOException("Damaged tar size")
            val data = position + BLOCK
            when (type) {
                'L' -> longName = ArchiveNames.decode(read(file, data, size).takeWhile { it.toInt() != 0 }.toByteArray())
                'x' -> pax(read(file, data, size)).let { values ->
                    values["path"]?.let { longName = ArchiveNames.decode(it) }
                    values["size"]?.let { longSize = String(it, Charsets.US_ASCII).toLongOrNull() }
                }
                'g', 'K' -> Unit
                else -> {
                    val name = longName ?: shortName(header)
                    if (type in "0\u00007" && !name.endsWith('/')) {
                        ArchiveNames.path(name)?.let { entries += ArchiveEntry(it, size, data) }
                    }
                    longName = null
                    longSize = null
                }
            }
            if (size > file.length()) break
            position = data + (size + BLOCK - 1) / BLOCK * BLOCK
        }
        return entries
    }

    private fun read(file: RandomAccessFile, position: Long, size: Long): ByteArray {
        if (size > MAX_NAME_BYTES) throw IOException("Tar name is too long")
        file.seek(position)
        return ByteArray(size.toInt()).also(file::readFully)
    }

    /** Records of the form "length key=value\n", where the length counts the whole record. */
    private fun pax(bytes: ByteArray): Map<String, ByteArray> {
        val values = mutableMapOf<String, ByteArray>()
        var at = 0
        while (at < bytes.size) {
            val space = (at until bytes.size).firstOrNull { bytes[it] == ' '.code.toByte() } ?: break
            val length = String(bytes, at, space - at, Charsets.US_ASCII).toIntOrNull() ?: break
            val end = at + length
            val equals = (space until minOf(end, bytes.size)).firstOrNull { bytes[it] == '='.code.toByte() } ?: break
            if (end > bytes.size || equals + 1 > end - 1) break
            values[String(bytes, space + 1, equals - space - 1, Charsets.UTF_8)] = bytes.copyOfRange(equals + 1, end - 1)
            at = end
        }
        return values
    }

    private fun shortName(header: ByteArray): String {
        val name = field(header, 0, 100)
        // GNU tar ("ustar" and a space) keeps other values where POSIX has the first part of the path.
        val prefix = if (header[262].toInt() == 0) field(header, 345, 155) else ByteArray(0)
        return ArchiveNames.decode(if (prefix.isEmpty()) name else prefix + '/'.code.toByte() + name)
    }

    private fun field(header: ByteArray, start: Int, length: Int): ByteArray {
        val end = (start until start + length).firstOrNull { header[it].toInt() == 0 } ?: (start + length)
        return header.copyOfRange(start, end)
    }

    /** Octal digits, or a binary number when the first bit is set. */
    private fun number(header: ByteArray, start: Int, length: Int): Long {
        if (header[start].toInt() and 0x80 != 0) {
            return (start + length - 8 until start + length).fold(0L) { sum, i -> (sum shl 8) or (header[i].toLong() and 0xFF) }
        }
        val digits = String(field(header, start, length), Charsets.US_ASCII).trim()
        return if (digits.isEmpty()) 0 else digits.toLongOrNull(8) ?: throw IOException("Damaged tar number")
    }

    private fun hasValidChecksum(header: ByteArray): Boolean {
        val sum = header.indices.sumOf { if (it in 148..155) ' '.code else header[it].toInt() and 0xFF }
        return sum.toLong() == number(header, 148, 8)
    }
}
