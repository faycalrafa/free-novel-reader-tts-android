package com.novelarrow.reader.data.importer

import com.novelarrow.reader.util.AppLogger
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset

object RtfReader {

    fun read(source: File, onProgress: (Float) -> Unit = {}, ensureActive: () -> Unit = {}): Book =
        readingBook("RtfReader", source) {
            ensureActive()
            val rtf = String(readBounded(source), Charsets.ISO_8859_1)
            if (!rtf.startsWith("{\\rtf")) throw BookException(BookException.Reason.DAMAGED)
            val parser = Parser(rtf)
            parser.parse(onProgress, ensureActive)
            val chapters = ChapterSplitter.splitByHeadings(parser.blocks)
            onProgress(1f)
            bookOf(cleanText(parser.title.toString()), cleanText(parser.author.toString()), "", chapters)
        }

    private enum class Target { BODY, SKIP, FONTS, TITLE, AUTHOR }

    private data class State(val target: Target, val font: Int, val unicodeSkip: Int)

    private val skippedGroups = setOf(
        "colortbl", "stylesheet", "pict", "object", "header", "headerl", "headerr", "headerf", "footer",
        "footerl", "footerr", "footerf", "footnote", "listtable", "listoverridetable", "rsidtbl",
        "generator", "themedata", "datastore", "fldinst", "xmlnstbl", "filetbl", "revtbl",
    )

    private val symbols = mapOf(
        "emdash" to "—", "endash" to "–", "lquote" to "‘", "rquote" to "’", "ldblquote" to "“",
        "rdblquote" to "”", "bullet" to "•", "tab" to " ", "emspace" to " ", "enspace" to " ",
    )

    private val charsets = mapOf(
        128 to "windows-31j", 134 to "GBK", 161 to "windows-1253", 162 to "windows-1254",
        177 to "windows-1255", 178 to "windows-1256", 186 to "windows-1257", 204 to "windows-1251",
        238 to "windows-1250",
    )

    private class Parser(private val rtf: String) {
        val blocks = mutableListOf<TextBlock>()
        val title = StringBuilder()
        val author = StringBuilder()

        private val paragraph = StringBuilder()
        private val pending = ByteArrayOutputStream()
        private val fonts = mutableMapOf<Int, Charset>()
        private var documentCharset: Charset = Charset.forName("windows-1252")
        private var state = State(Target.BODY, 0, 1)
        private var inTable = false
        private var level = 0
        private var toSkip = 0
        private var at = 0

        fun parse(onProgress: (Float) -> Unit, ensureActive: () -> Unit) {
            val stack = ArrayDeque<State>()
            var steps = 0
            var closed = false
            while (at < rtf.length && !closed) {
                if (steps++ % 20_000 == 0) {
                    ensureActive()
                    onProgress(at.toFloat() / rtf.length)
                }
                when (val c = rtf[at++]) {
                    '{' -> {
                        flushBytes()
                        stack.addLast(state)
                        toSkip = 0
                    }
                    '}' -> {
                        flushBytes()
                        state = stack.removeLastOrNull() ?: throw BookException(BookException.Reason.DAMAGED)
                        toSkip = 0
                        closed = stack.isEmpty()
                    }
                    '\\' -> control()
                    '\r', '\n' -> Unit
                    else -> character(c.code)
                }
            }
            if (!closed) throw BookException(BookException.Reason.DAMAGED)
            close()
        }

        private fun control() {
            if (at >= rtf.length) return
            val c = rtf[at]
            if (!c.isAsciiLetter()) {
                at++
                when (c) {
                    '\'' -> {
                        val value = rtf.substring(at, minOf(at + 2, rtf.length)).toIntOrNull(16)
                        at += 2
                        if (value != null) character(value)
                    }
                    '\\', '{', '}' -> character(c.code)
                    '~' -> append(" ")
                    '_' -> append("-")
                    '*' -> state = state.copy(target = Target.SKIP)
                    '\r', '\n' -> close()
                }
                return
            }
            val start = at
            while (at < rtf.length && rtf[at].isAsciiLetter()) at++
            val word = rtf.substring(start, at)
            val numberStart = at
            if (at < rtf.length && rtf[at] == '-') at++
            while (at < rtf.length && rtf[at] in '0'..'9') at++
            val number = rtf.substring(numberStart, at).toIntOrNull()
            if (at < rtf.length && rtf[at] == ' ') at++
            word(word, number)
        }

        private fun word(word: String, number: Int?) {
            symbols[word]?.let { return append(it) }
            when (word) {
                "par", "sect", "page", "line" -> close()
                "pard" -> {
                    inTable = false
                    level = 0
                }
                "intbl" -> inTable = true
                "cell", "nestcell", "row" -> {
                    pending.reset()
                    paragraph.setLength(0)
                }
                "outlinelevel" -> level = if (number == 0) 1 else 0
                "ansicpg" -> number?.let { documentCharset = charset("windows-$it") ?: documentCharset }
                "f" -> {
                    flushBytes()
                    state = state.copy(font = number ?: 0)
                }
                "deff" -> state = state.copy(font = number ?: 0)
                "fcharset" -> charsets[number]?.let { name -> charset(name)?.let { fonts[state.font] = it } }
                "uc" -> state = state.copy(unicodeSkip = number ?: 1)
                "u" -> number?.let {
                    append((if (it < 0) it + 65536 else it).toChar().toString())
                    toSkip = state.unicodeSkip
                }
                "bin" -> at += (number ?: 0).coerceIn(0, rtf.length - at)
                "fonttbl" -> state = state.copy(target = Target.FONTS)
                "info" -> state = state.copy(target = Target.SKIP)
                "title" -> state = state.copy(target = Target.TITLE)
                "author" -> state = state.copy(target = Target.AUTHOR)
                in skippedGroups -> state = state.copy(target = Target.SKIP)
            }
        }

        private fun character(code: Int) {
            if (toSkip > 0) {
                toSkip--
                return
            }
            pending.write(code)
        }

        private fun append(text: String) {
            flushBytes()
            when (state.target) {
                Target.BODY -> paragraph.append(text)
                Target.TITLE -> title.append(text)
                Target.AUTHOR -> author.append(text)
                Target.SKIP, Target.FONTS -> Unit
            }
        }

        /** Bytes are decoded in runs because some code pages use two bytes for a character. */
        private fun flushBytes() {
            if (pending.size() == 0) return
            val text = String(pending.toByteArray(), fonts[state.font] ?: documentCharset)
            pending.reset()
            append(text)
        }

        private fun close() {
            flushBytes()
            val text = cleanText(paragraph.toString())
            if (text.isNotEmpty() && !inTable) blocks += TextBlock(text, level)
            paragraph.setLength(0)
        }

        private fun charset(name: String): Charset? = try {
            Charset.forName(name)
        } catch (e: IllegalArgumentException) {
            AppLogger.w("RtfReader", "Unsupported code page $name", e)
            null
        }

        private fun Char.isAsciiLetter() = this in 'a'..'z' || this in 'A'..'Z'
    }
}
