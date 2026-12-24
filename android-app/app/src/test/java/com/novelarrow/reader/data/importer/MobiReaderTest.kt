package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer

class MobiReaderTest {
    @get:Rule val temp = TemporaryFolder()

    private val html = "<html><head><guide></guide></head><body><h1>الفصل الأول</h1><p>$ARABIC</p><mbp:pagebreak/>" +
        "<h1>الفصل الثاني</h1><p>نص آخر.</p></body></html>"

    private fun bytes(write: DataOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().also { DataOutputStream(it).write() }.toByteArray()

    private fun database(records: List<ByteArray>): File {
        var offset = 78 + records.size * 8
        val content = bytes {
            write(ByteArray(60))
            writeBytes("BOOKMOBI")
            write(ByteArray(8))
            writeShort(records.size)
            for (record in records) {
                writeInt(offset)
                writeInt(0)
                offset += record.size
            }
            records.forEach(::write)
        }
        return file(temp.root, "book.mobi", content)
    }

    private fun header(
        compression: Int = 1, count: Int = 1, encryption: Int = 0, encoding: Int = 65001, version: Int = 6,
        extraFlags: Int = 0, huff: Int = 0, flow: Int = -1, exth: Map<Int, ByteArray> = emptyMap(),
    ): ByteArray {
        val fixed = ByteBuffer.allocate(16 + 232)
        fixed.putShort(0, compression.toShort()).putShort(8, count.toShort()).putShort(12, encryption.toShort())
        "MOBI".toByteArray().forEachIndexed { i, byte -> fixed.put(16 + i, byte) }
        fixed.putInt(20, 232).putInt(28, encoding).putInt(36, version).putInt(112, huff).putInt(116, 2)
        fixed.putInt(128, 0x40).putInt(192, flow).putShort(242, extraFlags.toShort())
        val extra = bytes {
            writeBytes("EXTH")
            writeInt(0)
            writeInt(exth.size)
            for ((type, value) in exth) {
                writeInt(type)
                writeInt(value.size + 8)
                write(value)
            }
        }
        val name = "Full name".toByteArray()
        fixed.putInt(84, fixed.capacity() + extra.size).putInt(88, name.size)
        return fixed.array() + extra + name
    }

    private fun assertChapters(book: Book) {
        assertEquals(listOf("الفصل الأول", "الفصل الثاني"), book.chapters.map { it.title })
        assertEquals(listOf(listOf(ARABIC), listOf("نص آخر.")), book.chapters.map { it.paragraphs })
    }

    @Test fun plainTextWithMetadata() {
        val exth = mapOf(503 to "رواية".toByteArray(), 100 to "كاتب".toByteArray(), 524 to "ar".toByteArray())
        val book = MobiReader.read(database(listOf(header(exth = exth), html.toByteArray())))
        assertEquals(listOf("رواية", "كاتب", "ar"), listOf(book.title, book.author, book.language))
        assertChapters(book)
    }

    @Test fun palmDocRecordsWithTrailingBytes() {
        // Bytes from 0x80 up are written in runs; the split leaves a character on both records.
        fun pack(plain: ByteArray) = bytes {
            plain.toList().chunked(8).forEach {
                writeByte(it.size)
                write(it.toByteArray())
            }
        }
        val plain = html.toByteArray()
        val cut = html.substringBefore("الفصل").toByteArray().size + 1
        // Flag 1: overlap bytes and their count. Flag 2: an entry of two bytes with its size at the end.
        val first = pack(plain.copyOf(cut)) + byteArrayOf(0x55, 1) + byteArrayOf(0x41, 0x82.toByte())
        val second = pack(plain.copyOfRange(cut, plain.size)) + byteArrayOf(0) + byteArrayOf(0x81.toByte())
        assertChapters(MobiReader.read(database(listOf(header(compression = 2, count = 2, extraFlags = 3), first, second))))
    }

    @Test fun palmDocBackReferencesAndSpaces() {
        val packed = "abc".toByteArray() + byteArrayOf(0x80.toByte(), (3 shl 3 or 1).toByte(), ('d'.code or 0x80).toByte())
        assertEquals("abcabca d", String(MobiDecompress.palmDoc.unpack(packed)))
        assertBroken { throwAsBook { MobiDecompress.palmDoc.unpack(byteArrayOf(0x80.toByte(), 0x18)) } }
    }

    private fun throwAsBook(block: () -> Unit): Book {
        block()
        return Book("", "", "", emptyList())
    }

    @Test fun huffmanPhrases() {
        // Every code has eight bits, so byte b stands for phrase 255 - b. Phrase 0 is itself compressed.
        val huff = bytes {
            writeBytes("HUFF")
            writeInt(24)
            writeInt(24)
            writeInt(24 + 1024)
            writeLong(0)
            repeat(256) { writeInt((255 shl 8) or 0x80 or 8) }
            repeat(64) { writeInt(0) }
        }
        val phrases = (0..255).map { if (it == 0) byteArrayOf((255 - 'h'.code).toByte(), (255 - 'i'.code).toByte()) else byteArrayOf(it.toByte()) }
        val cdic = bytes {
            writeBytes("CDIC")
            writeInt(16)
            writeInt(256)
            writeInt(8)
            var offset = 512
            for (phrase in phrases) {
                writeShort(offset)
                offset += 2 + phrase.size
            }
            phrases.forEachIndexed { index, phrase ->
                writeShort(phrase.size or if (index == 0) 0 else 0x8000)
                write(phrase)
            }
        }
        val packed = html.replace("نص آخر.", "نص آخر.\u0000").toByteArray().map { (255 - (it.toInt() and 0xFF)).toByte() }.toByteArray()
        val book = MobiReader.read(database(listOf(header(compression = 17480, huff = 2), packed, huff, cdic)))
        assertEquals(ARABIC, book.chapters[0].paragraphs.single())
        assertEquals("نص آخر.hi", book.chapters[1].paragraphs.single())
    }

    @Test fun combinedFilesUseTheNewerPart() {
        val files = listOf("الفصل الأول" to ARABIC, "الفصل الثاني" to "نص آخر.").joinToString("") { (title, text) ->
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!DOCTYPE html>\n<html><body></body></html><h1>$title</h1><p>$text</p>"
        }.toByteArray()
        val flows = bytes {
            writeBytes("FDST")
            listOf(12, 2, 0, files.size, files.size, files.size + 9).forEach(::writeInt)
        }
        val old = header(exth = mapOf(121 to byteArrayOf(0, 0, 0, 3)))
        val new = header(version = 8, flow = 2)
        val records = listOf(old, "<p>old</p>".toByteArray(), "BOUNDARY".toByteArray(), new, files + "p{color:1}".toByteArray(), flows)
        val book = MobiReader.read(database(records))
        assertEquals("Full name", book.title)
        assertChapters(book)
    }

    @Test fun headingsSplitWithoutPageBreaks() {
        assertChapters(MobiReader.read(database(listOf(header(), html.replace("<mbp:pagebreak/>", "").toByteArray()))))
    }

    @Test fun westernEncoding() {
        val text = "<html><body><p>Déjà vu.</p></body></html>".toByteArray(charset("windows-1252"))
        val book = MobiReader.read(database(listOf(header(encoding = 1252), text)))
        assertEquals(listOf("Déjà vu."), book.chapters.single().paragraphs)
    }

    @Test fun protectedAndCutOffFilesAreRejected() {
        val records = listOf(header(encryption = 2), html.toByteArray())
        assertRejected(BookException.Reason.PROTECTED) { MobiReader.read(database(records)) }
        assertBroken { MobiReader.read(truncated(database(listOf(header(), html.toByteArray())))) }
        assertBroken { MobiReader.read(file(temp.root, "a.mobi", ByteArray(40))) }
    }
}
