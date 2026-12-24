package com.novelarrow.reader.data.importer

import org.jsoup.Jsoup
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.Charset

/** Kindle books: MOBI, AZW and AZW3 (KF8). */
object MobiReader {

    private const val NONE = 0xFFFFFFFFL
    private const val MAX_TEXT_BYTES = 64 * 1024 * 1024

    private const val EXTH_AUTHOR = 100
    private const val EXTH_KF8_START = 121
    private const val EXTH_TITLE = 503
    private const val EXTH_LANGUAGE = 524

    private val pageBreak = Regex("<\\s*/?\\s*mbp:pagebreak[^>]*>", RegexOption.IGNORE_CASE)

    /** KF8 stores the files of the book one after the other. */
    private val fileStart = Regex("(?=<\\?xml\\b)|(?<!\\?>)(?<!\\?>\\s)(?=<html\\b)", RegexOption.IGNORE_CASE)

    fun read(source: File, onProgress: (Float) -> Unit = {}, ensureActive: () -> Unit = {}): Book =
        readingBook("MobiReader", source) { PalmDatabase(source).use { read(it, onProgress, ensureActive) } }

    private fun read(database: PalmDatabase, onProgress: (Float) -> Unit, ensureActive: () -> Unit): Book {
        var header = Header(database.record(0), 0)
        checkProtection(header)
        // A combined file holds the old format first and the newer one behind it.
        val kf8 = header.number(EXTH_KF8_START)
        if (header.version != 8 && kf8 != null && kf8 != NONE && kf8 in 1L until database.size) {
            header = Header(database.record(kf8.toInt()), kf8.toInt())
            checkProtection(header)
        }
        val raw = text(database, header, onProgress, ensureActive)
        val html = String(raw, header.charset)
        val parts = if (header.version == 8) html.split(fileStart) else html.split(pageBreak)
        val chapters = if (header.isMobi || html.contains("<html", ignoreCase = true)) {
            chapters(parts, ensureActive)
        } else {
            ChapterSplitter.splitText(html)
        }
        onProgress(1f)
        return bookOf(
            header.string(EXTH_TITLE).ifEmpty { header.fullName },
            header.string(EXTH_AUTHOR),
            header.string(EXTH_LANGUAGE),
            chapters,
        )
    }

    private fun checkProtection(header: Header) {
        if (header.encryption != 0) throw BookException(BookException.Reason.PROTECTED)
    }

    private fun chapters(parts: List<String>, ensureActive: () -> Unit): List<BookChapter> {
        val contents = parts.map { part ->
            ensureActive()
            HtmlBookReader.content(Jsoup.parse(part)).blocks
        }.filter { it.isNotEmpty() }
        if (contents.size < 2) return ChapterSplitter.splitByHeadings(contents.flatten())
        return contents.map { blocks ->
            val first = blocks.first()
            // The heading is the title already and is not read twice.
            if (first.level > 0 && blocks.size > 1) {
                BookChapter(first.text, blocks.drop(1).map { it.text })
            } else {
                BookChapter(blocks.firstOrNull { it.level > 0 }?.text.orEmpty(), blocks.map { it.text })
            }
        }
    }

    private fun text(
        database: PalmDatabase,
        header: Header,
        onProgress: (Float) -> Unit,
        ensureActive: () -> Unit,
    ): ByteArray {
        val unpacker = when (header.compression) {
            1 -> MobiDecompress.none
            2 -> MobiDecompress.palmDoc
            17480 -> {
                val first = header.start + header.huffRecord
                HuffCdic(database.record(first), (1 until header.huffCount).map { database.record(first + it) })
            }
            else -> throw BookException(BookException.Reason.UNSUPPORTED)
        }
        val out = ByteArrayOutputStream()
        for (i in 1..header.textRecords) {
            ensureActive()
            onProgress(i * 0.8f / header.textRecords)
            val record = database.record(header.start + i)
            out.write(unpacker.unpack(record.copyOf(record.size - trailingBytes(record, header.extraFlags))))
            if (out.size() > MAX_TEXT_BYTES) throw BookException(BookException.Reason.TOO_LARGE)
        }
        val raw = out.toByteArray()
        return raw.copyOf(minOf(raw.size, mainFlowEnd(database, header) ?: raw.size))
    }

    /** Styles and drawings of a KF8 book follow its text. */
    private fun mainFlowEnd(database: PalmDatabase, header: Header): Int? {
        if (header.version != 8 || header.flowRecord == NONE) return null
        val record = database.record(header.start + header.flowRecord.toInt())
        if (String(record, 0, 4, Charsets.ISO_8859_1) != "FDST") return null
        return record.int(record.int(4) + 4)
    }

    /** Text records can end with index data, whose size is written backwards at the end. */
    private fun trailingBytes(record: ByteArray, flags: Int): Int {
        var trailing = 0
        for (bit in 15 downTo 1) {
            if (flags and (1 shl bit) == 0) continue
            var size = 0
            var shift = 0
            var at = record.size - trailing - 1
            while (at >= 0) {
                val byte = record.u8(at--)
                size = size or ((byte and 0x7F) shl shift)
                shift += 7
                if (byte and 0x80 != 0 || shift >= 28) break
            }
            trailing += size
        }
        if (flags and 1 != 0 && trailing < record.size) trailing += (record.u8(record.size - trailing - 1) and 3) + 1
        if (trailing > record.size) throw BookException(BookException.Reason.DAMAGED)
        return trailing
    }

    private class Header(private val record: ByteArray, val start: Int) {
        val compression = record.u16(0)
        val textRecords = record.u16(8)
        val encryption = record.u16(12)
        val isMobi = record.size >= 132 && String(record, 16, 4, Charsets.ISO_8859_1) == "MOBI"
        private val end = if (isMobi) 16 + record.int(20) else 16
        val charset: Charset = when (if (isMobi) record.int(28) else 1252) {
            65001 -> Charsets.UTF_8
            1252 -> Charset.forName("windows-1252")
            else -> throw BookException(BookException.Reason.UNSUPPORTED)
        }
        val version = if (isMobi) record.int(36) else 0
        val huffRecord = if (isMobi) record.u32(112).toInt() else 0
        val huffCount = if (isMobi) record.u32(116).toInt() else 0
        val flowRecord = if (has(196)) record.u32(192) else NONE
        val extraFlags = if (has(244)) record.u16(242) else 0
        val fullName = if (isMobi) String(record, record.int(84), record.int(88), charset) else ""
        private val extra: Map<Int, ByteArray> = if (isMobi && record.u32(128) and 0x40 != 0L) exth() else emptyMap()

        private fun has(size: Int) = isMobi && end >= size && record.size >= size

        private fun exth(): Map<Int, ByteArray> {
            if (String(record, end, 4, Charsets.ISO_8859_1) != "EXTH") return emptyMap()
            val result = mutableMapOf<Int, ByteArray>()
            var at = end + 12
            repeat(record.int(end + 8)) {
                val length = record.int(at + 4)
                if (length < 8) throw BookException(BookException.Reason.DAMAGED)
                val value = record.copyOfRange(at + 8, at + length)
                val type = record.int(at)
                // Several authors are several entries.
                result[type] = result[type]?.takeIf { type == EXTH_AUTHOR }?.plus(", ".toByteArray())?.plus(value) ?: value
                at += length
            }
            return result
        }

        fun string(type: Int): String = extra[type]?.let { String(it, charset) }.orEmpty()

        fun number(type: Int): Long? = extra[type]?.takeIf { it.size == 4 }?.u32(0)
    }

    /** Reads records on demand, because pictures make up most of a large book. */
    private class PalmDatabase(source: File) : Closeable {
        private val file = RandomAccessFile(source, "r")
        private val offsets: List<Long>
        val size: Int get() = offsets.size - 1

        init {
            offsets = try {
                val header = bytes(0, 78)
                val table = bytes(78, header.u16(76) * 8)
                List(table.size / 8) { table.u32(it * 8) } + file.length()
            } catch (e: Exception) {
                file.close()
                throw e
            }
        }

        private fun bytes(from: Long, count: Int): ByteArray {
            file.seek(from)
            return ByteArray(count).also { file.readFully(it) }
        }

        fun record(index: Int): ByteArray {
            val length = offsets[index + 1] - offsets[index]
            if (index >= size || length !in 0..MAX_TEXT_BYTES) throw BookException(BookException.Reason.DAMAGED)
            return bytes(offsets[index], length.toInt())
        }

        override fun close() = file.close()
    }
}
