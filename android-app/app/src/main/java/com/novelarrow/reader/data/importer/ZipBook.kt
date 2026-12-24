package com.novelarrow.reader.data.importer

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.util.zip.ZipFile

/** A zip-based book read into memory within limits. Entry paths are only keys, nothing is extracted. */
class ZipBook(
    file: File,
    maxEntries: Int = 20_000,
    private val maxEntryBytes: Long = 64L * 1024 * 1024,
    private val maxTotalBytes: Long = 400L * 1024 * 1024,
) : Closeable {

    private val zip = ZipFile(file)
    private var total = 0L

    init {
        if (zip.size() > maxEntries) {
            zip.close()
            throw BookException(BookException.Reason.TOO_LARGE)
        }
    }

    val names: List<String> = zip.entries().asSequence().filterNot { it.isDirectory }.map { it.name }.toList()

    fun bytes(name: String): ByteArray? {
        val entry = zip.getEntry(name) ?: return null
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        zip.getInputStream(entry).use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (out.size() + count > maxEntryBytes || total > maxTotalBytes) {
                    throw BookException(BookException.Reason.TOO_LARGE)
                }
                out.write(buffer, 0, count)
            }
        }
        return out.toByteArray()
    }

    fun xml(name: String): Document? = bytes(name)?.let { parseXml(TextDecoding.decode(it)) }

    fun requireXml(name: String): Document = xml(name) ?: throw BookException(BookException.Reason.DAMAGED)

    override fun close() = zip.close()
}

/** Jsoup's XML parser never loads external entities. */
internal fun parseXml(text: String): Document = Jsoup.parse(text, "", Parser.xmlParser())

internal val Element.localName: String get() = tagName().substringAfter(':')

internal fun Element.all(name: String): List<Element> = allElements.filter { it.localName == name }

internal fun Element.first(name: String): Element? = allElements.firstOrNull { it.localName == name }

internal fun Element.childrenNamed(name: String): List<Element> = children().filter { it.localName == name }

internal fun Element.localAttr(name: String): String =
    attributes().firstOrNull { it.key.substringAfter(':') == name }?.value.orEmpty()
