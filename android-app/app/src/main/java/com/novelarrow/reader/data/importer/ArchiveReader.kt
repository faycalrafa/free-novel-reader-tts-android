package com.novelarrow.reader.data.importer

import com.novelarrow.reader.data.util.NaturalOrderComparator
import com.novelarrow.reader.util.AppLogger
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.io.SequenceInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.zip.CRC32
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import kotlin.coroutines.cancellation.CancellationException

private const val TAG = "ArchiveReader"

internal data class ArchiveLimits(
    val entries: Int = 20_000,
    val entryBytes: Long = 500L * 1024 * 1024,
    val totalBytes: Long = 2L * 1024 * 1024 * 1024,
    val reservedBytes: Long = 100L * 1024 * 1024,
) {
    /** What may still be unpacked next to [file]. */
    fun budget(file: File): Long = minOf(totalBytes, (file.absoluteFile.parentFile ?: file).usableSpace - reservedBytes)
}

/** [path] is cleaned and only a key. [method] and [crc] are null for tar, where the data starts at [offset]. */
internal class ArchiveEntry(
    val path: String,
    val size: Long,
    val offset: Long,
    val storedSize: Long = size,
    val method: Int? = null,
    val crc: Long? = null,
    val isLocked: Boolean = false,
) {
    val name: String get() = path.substringAfterLast('/')
}

/** One entry is a book of its own; several are the chapters of one novel, in order. */
internal class ArchiveNovel(val name: String, val entries: List<ArchiveEntry>)

internal fun archiveError(reason: BookException.Reason, cause: Throwable? = null) =
    BookException(reason, cause, isArchive = true)

/**
 * The files of a zip or tar archive. The zip directory is read here because `ZipFile` cannot tell locked entries and
 * the bytes of a name, and refuses whole archives with paths such as "../a" on Android 14.
 */
internal class ArchiveReader(
    source: File,
    private val limits: ArchiveLimits = ArchiveLimits(),
    private val ensureActive: () -> Unit = {},
) : Closeable {

    private val file = RandomAccessFile(source, "r")
    private val budget = limits.budget(source)
    private var extracted = 0L

    val entries: List<ArchiveEntry> = try {
        guarded(source, isArchive = true) {
            val head = ByteArray(minOf(file.length(), 512L).toInt()).also(file::readFully)
            val all = if (BookFormats.isTar(head)) TarReader.entries(file, limits.entries) else ZipDirectory.entries(file, limits.entries)
            all.associateBy { it.path }.values.toList()
        }
    } catch (e: Exception) {
        file.close()
        throw e
    }

    /** [title] names the chapter files that are in no folder. */
    fun novels(title: String): List<ArchiveNovel> {
        val readable = entries.filter { BookFormats.byName(it.path) != null }
        if (readable.isEmpty()) throw archiveError(BookException.Reason.NO_TEXT)
        if (readable.all { it.isLocked }) throw archiveError(BookException.Reason.LOCKED)
        if (readable.filter { it.size in 0..limits.entryBytes }.sumOf { it.size } > budget) {
            throw archiveError(BookException.Reason.TOO_LARGE)
        }
        val (chapters, books) = readable.partition { BookFormats.byName(it.path) in chapterFormats }
        val found = books.map { it.path to ArchiveNovel(it.name, listOf(it)) } +
            chapters.groupBy { it.path.substringBeforeLast('/', "") }.map { (folder, files) ->
                if (files.size == 1) files[0].path to ArchiveNovel(files[0].name, files)
                else folder to ArchiveNovel(
                    folder.substringAfterLast('/').ifEmpty { title },
                    files.sortedWith { a, b -> NaturalOrderComparator.compare(baseName(a), baseName(b)) },
                )
            }
        return found.sortedWith { a, b -> NaturalOrderComparator.compare(a.first, b.first) }.map { it.second }
    }

    private fun baseName(entry: ArchiveEntry) = entry.name.substringBeforeLast('.')

    fun extract(entry: ArchiveEntry, target: File) {
        if (entry.isLocked) throw BookException(BookException.Reason.LOCKED)
        if (entry.size > limits.entryBytes) throw BookException(BookException.Reason.TOO_LARGE)
        guarded(target, isArchive = false) {
            val crc = CRC32()
            var size = 0L
            open(entry) { input ->
                copy(input, target, ensureActive) { buffer, count ->
                    size += count
                    extracted += count
                    if (size > limits.entryBytes) throw BookException(BookException.Reason.TOO_LARGE)
                    if (extracted > budget) throw archiveError(BookException.Reason.TOO_LARGE)
                    crc.update(buffer, 0, count)
                }
            }
            if (entry.crc != null && entry.crc != crc.value) throw IOException("Wrong checksum")
        }
    }

    private fun open(entry: ArchiveEntry, block: (InputStream) -> Unit) {
        if (entry.method == null) return block(Slice(file, entry.offset, entry.storedSize))
        val data = Slice(file, ZipDirectory.dataStart(file, entry), entry.storedSize)
        when (entry.method) {
            0 -> block(data)
            8 -> {
                val inflater = Inflater(true)
                try {
                    // Raw deflate data may need one more byte at the end.
                    block(InflaterInputStream(SequenceInputStream(data, ByteArrayInputStream(ByteArray(1))), inflater))
                } finally {
                    inflater.end()
                }
            }
            else -> throw BookException(BookException.Reason.UNSUPPORTED)
        }
    }

    override fun close() = file.close()

    /** A part of [file], which must be there completely. */
    private class Slice(private val file: RandomAccessFile, private var position: Long, private var left: Long) : InputStream() {
        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (left <= 0) return -1
            file.seek(position)
            val count = file.read(buffer, offset, minOf(left, length.toLong()).toInt())
            if (count < 0) throw EOFException("The archive is cut off")
            position += count
            left -= count
            return count
        }
    }

    companion object {
        private val chapterFormats = setOf(BookFormat.HTML, BookFormat.MARKDOWN, BookFormat.TEXT)
        private const val MIN_FREE_BYTES = 2L * 1024 * 1024

        /** Unpacks a gzip file and returns the name of what was in it. Only a tar may be larger than one entry. */
        fun gunzip(source: File, name: String, target: File, limits: ArchiveLimits, ensureActive: () -> Unit): String =
            guarded(target, isArchive = true) {
                val budget = limits.budget(target)
                var limit = minOf(limits.entryBytes, budget)
                var size = 0L
                GZIPInputStream(source.inputStream().buffered()).use { input ->
                    copy(input, target, ensureActive) { _, count ->
                        size += count
                        if (size > limit && limit < budget && BookFormats.isTar(head(target))) limit = budget
                        if (size > limit) throw archiveError(BookException.Reason.TOO_LARGE)
                    }
                }
                val stored = storedName(source)
                if (stored != null && BookFormats.byName(stored) != null) stored
                else name.replace(Regex("(?i)\\.tgz$"), ".tar").replace(Regex("(?i)\\.gz$"), "")
            }

        private fun head(file: File): ByteArray = file.inputStream().use { input ->
            val bytes = ByteArray(512)
            var size = 0
            while (size < bytes.size) {
                val count = input.read(bytes, size, bytes.size - size)
                if (count < 0) break
                size += count
            }
            bytes.copyOf(size)
        }

        /** The file name in the gzip header, which is optional. */
        private fun storedName(source: File): String? {
            val head = head(source)
            val flags = head[3].toInt()
            if (flags and 8 == 0) return null
            val extra = if (flags and 4 == 0 || head.size < 12) 0
            else 2 + (head[10].toInt() and 0xFF) + ((head[11].toInt() and 0xFF) shl 8)
            val start = 10 + extra
            val end = (start until head.size).firstOrNull { head[it].toInt() == 0 } ?: return null
            return ArchiveNames.path(ArchiveNames.decode(head.copyOfRange(start, end)))?.substringAfterLast('/')
        }

        private fun copy(input: InputStream, target: File, ensureActive: () -> Unit, onBytes: (ByteArray, Int) -> Unit) {
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    onBytes(buffer, count)
                    output.write(buffer, 0, count)
                }
            }
        }

        /** Lets only [BookException] and cancellation out of [block]. */
        private fun <T> guarded(near: File, isArchive: Boolean, block: () -> T): T = try {
            block()
        } catch (e: BookException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e !is IOException && e !is RuntimeException) throw e
            val isFull = (near.absoluteFile.parentFile ?: near).usableSpace < MIN_FREE_BYTES
            AppLogger.w(TAG, "Failed to unpack, storage full: $isFull", e)
            throw BookException(if (isFull) BookException.Reason.NO_SPACE else BookException.Reason.DAMAGED, e, isArchive)
        }
    }
}

/** The list of files at the end of a zip archive. */
private object ZipDirectory {

    private const val END = 0x06054b50
    private const val END_64_LOCATOR = 0x07064b50
    private const val END_64 = 0x06064b50
    private const val ENTRY = 0x02014b50
    private const val LOCAL_ENTRY = 0x04034b50
    private const val UNKNOWN = 0xFFFFFFFFL
    private const val MAX_BYTES = 32L * 1024 * 1024

    fun entries(file: RandomAccessFile, maxEntries: Int): List<ArchiveEntry> {
        val tailSize = minOf(file.length(), 22L + 0xFFFF + 20)
        val tailStart = file.length() - tailSize
        val tail = read(file, tailStart, tailSize)
        val at = (tail.limit() - 22 downTo 0).firstOrNull { tail.getInt(it) == END } ?: throw IOException("No zip directory")
        var count = tail.short(at + 10).toLong()
        var size = tail.int(at + 12)
        var offset = tail.int(at + 16)
        // Not 0 when something was put in front of the archive.
        var shift = maxOf(0L, tailStart + at - size - offset)
        if ((count == 0xFFFFL || size == UNKNOWN || offset == UNKNOWN) && at >= 20 && tail.getInt(at - 20) == END_64_LOCATOR) {
            val end = read(file, tail.getLong(at - 20 + 8), 56)
            if (end.getInt(0) != END_64) throw IOException("Damaged zip directory")
            count = end.getLong(32)
            size = end.getLong(40)
            offset = end.getLong(48)
            shift = 0
        }
        if (count > maxEntries || size > MAX_BYTES) throw archiveError(BookException.Reason.TOO_LARGE)
        val directory = read(file, shift + offset, size)
        val entries = mutableListOf<ArchiveEntry>()
        var next = 0
        var seen = 0
        while (next + 46 <= directory.limit() && directory.getInt(next) == ENTRY) {
            if (++seen > maxEntries) throw archiveError(BookException.Reason.TOO_LARGE)
            val nameEnd = next + 46 + directory.short(next + 28)
            entry(directory, next, nameEnd, shift)?.let { entries += it }
            next = nameEnd + directory.short(next + 30) + directory.short(next + 32)
        }
        if (seen < count) throw IOException("The zip directory is cut off")
        return entries
    }

    private fun entry(directory: ByteBuffer, at: Int, nameEnd: Int, shift: Long): ArchiveEntry? {
        var name = ArchiveNames.decode(directory.array().copyOfRange(at + 46, nameEnd))
        var stored = directory.int(at + 20)
        var size = directory.int(at + 24)
        var offset = directory.int(at + 42)
        val extraEnd = nameEnd + directory.short(at + 30)
        var extra = nameEnd
        while (extra + 4 <= extraEnd) {
            val length = directory.short(extra + 2)
            var value = extra + 4
            when (directory.short(extra)) {
                1 -> {
                    fun long() = directory.getLong(value).also { value += 8 }
                    if (size == UNKNOWN) size = long()
                    if (stored == UNKNOWN) stored = long()
                    if (offset == UNKNOWN) offset = long()
                }
                // The name in UTF-8, written next to one in the character set of the computer.
                0x7075 -> if (length > 5) name = String(directory.array(), value + 5, length - 5, Charsets.UTF_8)
            }
            extra += 4 + length
        }
        if (name.endsWith('/') || name.endsWith('\\')) return null
        val path = ArchiveNames.path(name) ?: return null
        if (size < 0 || stored < 0 || offset < 0) throw IOException("Damaged zip entry")
        val isLocked = directory.short(at + 8) and 1 != 0
        return ArchiveEntry(path, size, shift + offset, stored, directory.short(at + 10), directory.int(at + 16), isLocked)
    }

    fun dataStart(file: RandomAccessFile, entry: ArchiveEntry): Long {
        val header = read(file, entry.offset, 30)
        if (header.getInt(0) != LOCAL_ENTRY) throw IOException("Damaged zip entry")
        return entry.offset + 30 + header.short(26) + header.short(28)
    }

    private fun read(file: RandomAccessFile, position: Long, size: Long): ByteBuffer {
        if (position < 0 || size < 0 || position + size > file.length()) throw EOFException("The archive is cut off")
        file.seek(position)
        return ByteBuffer.wrap(ByteArray(size.toInt()).also(file::readFully)).order(ByteOrder.LITTLE_ENDIAN)
    }

    private fun ByteBuffer.short(at: Int): Int = getShort(at).toInt() and 0xFFFF

    private fun ByteBuffer.int(at: Int): Long = getInt(at).toLong() and UNKNOWN
}

/** Names inside archives, which may be in the character set of an old computer and may point anywhere. */
internal object ArchiveNames {

    /** Accented Latin letters inside Latin words also decode to Arabic letters. */
    private val arabicWord = Regex("(?<![A-Za-z])[\\u0621-\\u064A\\u0679-\\u06D3](?![A-Za-z])")

    fun decode(bytes: ByteArray): String {
        val text = String(bytes, Charsets.UTF_8)
        if ('\uFFFD' !in text) return text
        val arabic = String(bytes, Charset.forName("windows-1256"))
        if (arabicWord.containsMatchIn(arabic)) return arabic
        return String(bytes, if (Charset.isSupported("IBM437")) Charset.forName("IBM437") else Charsets.ISO_8859_1)
    }

    /** Without "." and ".." parts; null for hidden files. */
    fun path(name: String): String? {
        val parts = name.replace('\\', '/').split('/').filter { it.isNotBlank() && it != "." && it != ".." }
        if (parts.isEmpty() || parts.any { it.startsWith(".") || it == "__MACOSX" }) return null
        return parts.joinToString("/")
    }
}
