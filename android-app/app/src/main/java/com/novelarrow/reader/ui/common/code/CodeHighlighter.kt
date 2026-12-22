package com.novelarrow.reader.ui.common.code

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle

enum class CodeToken { TAG, ATTRIBUTE, STRING, COMMENT, NUMBER }

/** `tag` also colours keywords, JSON keys and Markdown headings. */
@Immutable
data class CodeColors(
    val tag: Color,
    val attribute: Color,
    val string: Color,
    val comment: Color,
    val number: Color
) {
    fun of(token: CodeToken): Color = when (token) {
        CodeToken.TAG -> tag
        CodeToken.ATTRIBUTE -> attribute
        CodeToken.STRING -> string
        CodeToken.COMMENT -> comment
        CodeToken.NUMBER -> number
    }
}

/** Coloured ranges in text order that never overlap, so a screen row finds its own by binary search. */
class CodeSpans {
    private var starts = IntArray(64)
    private var ends = IntArray(64)
    private var tokens = ByteArray(64)
    var size = 0
        private set

    internal fun add(start: Int, end: Int, token: CodeToken) {
        if (end <= start) return
        if (size == starts.size) {
            starts = starts.copyOf(size * 2)
            ends = ends.copyOf(size * 2)
            tokens = tokens.copyOf(size * 2)
        }
        starts[size] = start
        ends[size] = end
        tokens[size] = token.ordinal.toByte()
        size++
    }

    fun forEachIn(from: Int, to: Int, action: (start: Int, end: Int, token: CodeToken) -> Unit) {
        var low = 0
        var high = size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (ends[mid] <= from) low = mid + 1 else high = mid
        }
        while (low < size && starts[low] < to) {
            action(maxOf(starts[low], from), minOf(ends[low], to), CodeToken.entries[tokens[low].toInt()])
            low++
        }
    }
}

/** One forward pass over the text. A construct that never closes runs to the end of its line or of the text. */
object CodeHighlighter {

    fun highlight(text: String, language: String, colors: CodeColors): AnnotatedString =
        AnnotatedString.Builder(text).apply {
            scan(text, language).forEachIn(0, text.length) { start, end, token ->
                addStyle(SpanStyle(color = colors.of(token)), start, end)
            }
        }.toAnnotatedString()

    fun scan(text: String, language: String): CodeSpans {
        val scanner = Scanner(text)
        when (language.lowercase()) {
            "html", "htm", "xhtml" -> scanner.markup(withScripts = true)
            "xml" -> scanner.markup(withScripts = false)
            "javascript", "js" -> scanner.script(0, text.length)
            "json" -> scanner.json()
            "markdown", "md" -> scanner.markdown()
        }
        return scanner.spans
    }

    private const val MAX_REGEX_LENGTH = 1_000

    private val KEYWORDS = setOf(
        "async", "await", "break", "case", "catch", "class", "const", "continue", "debugger", "default",
        "delete", "do", "else", "export", "extends", "false", "finally", "for", "from", "function", "get",
        "if", "import", "in", "instanceof", "let", "new", "null", "of", "return", "set", "static", "super",
        "switch", "this", "throw", "true", "try", "typeof", "undefined", "var", "void", "while", "with", "yield"
    )
    private val KEYWORDS_BEFORE_REGEX = setOf("return", "typeof", "case", "in", "of", "delete", "void", "throw", "else", "do")
    private val JSON_WORDS = setOf("true", "false", "null")

    private class Scanner(private val text: String) {
        val spans = CodeSpans()

        private fun indexOrEnd(needle: String, from: Int, end: Int, ignoreCase: Boolean = false): Int {
            val at = text.indexOf(needle, from, ignoreCase)
            return if (at < 0 || at > end) end else at
        }

        private fun lineEnd(from: Int, end: Int): Int {
            var i = from
            while (i < end && text[i] != '\n' && text[i] != '\r') i++
            return i
        }

        /** End of the quoted text that opens at [from]; a newline closes it unless [multiline]. */
        private fun quotedEnd(from: Int, end: Int, escapes: Boolean, multiline: Boolean): Int {
            val quote = text[from]
            var i = from + 1
            while (i < end) {
                val c = text[i]
                when {
                    c == quote -> return i + 1
                    escapes && c == '\\' -> i++
                    !multiline && (c == '\n' || c == '\r') -> return i
                }
                i++
            }
            return end
        }

        fun markup(withScripts: Boolean) {
            val end = text.length
            var i = 0
            while (true) {
                i = text.indexOf('<', i)
                if (i < 0 || i + 1 >= end) return
                val next = text[i + 1]
                i = when {
                    text.startsWith("<!--", i) -> {
                        val close = indexOrEnd("-->", i + 4, end)
                        minOf(close + 3, end).also { spans.add(i, it, CodeToken.COMMENT) }
                    }
                    next.isLetter() || next == '/' || next == '!' || next == '?' -> tag(i, end, withScripts)
                    else -> i + 1
                }
            }
        }

        private fun isNameChar(c: Char) = c.isLetterOrDigit() || c == '-' || c == ':' || c == '_' || c == '.'

        private fun tag(open: Int, end: Int, withScripts: Boolean): Int {
            var i = open + 1
            if (text[i] == '/' || text[i] == '!' || text[i] == '?') i++
            val nameStart = i
            while (i < end && isNameChar(text[i])) i++
            val name = text.substring(nameStart, i)
            spans.add(open, i, CodeToken.TAG)
            while (i < end && text[i] != '>') {
                val c = text[i]
                when {
                    c == '"' || c == '\'' -> {
                        val close = quotedEnd(i, end, escapes = false, multiline = true)
                        spans.add(i, close, CodeToken.STRING)
                        i = close
                    }
                    isNameChar(c) -> {
                        val start = i
                        while (i < end && isNameChar(text[i])) i++
                        spans.add(start, i, CodeToken.ATTRIBUTE)
                    }
                    c == '<' -> return i
                    else -> i++
                }
            }
            if (i >= end) return end
            spans.add(i, i + 1, CodeToken.TAG)
            i++
            if (withScripts && text[open + 1] != '/' && name.equals("script", ignoreCase = true)) {
                val close = indexOrEnd("</script", i, end, ignoreCase = true)
                script(i, close)
                return close
            }
            return i
        }

        fun script(from: Int, end: Int) {
            var i = from
            var regexAllowed = true
            while (i < end) {
                val c = text[i]
                val next = if (i + 1 < end) text[i + 1] else ' '
                when {
                    c.isWhitespace() -> i++
                    c == '/' && next == '/' -> i = lineEnd(i, end).also { spans.add(i, it, CodeToken.COMMENT) }
                    c == '/' && next == '*' ->
                        i = minOf(indexOrEnd("*/", i + 2, end) + 2, end).also { spans.add(i, it, CodeToken.COMMENT) }
                    c == '"' || c == '\'' || c == '`' -> {
                        i = quotedEnd(i, end, escapes = true, multiline = c == '`').coerceAtMost(end)
                            .also { spans.add(i, it, CodeToken.STRING) }
                        regexAllowed = false
                    }
                    c == '/' && regexAllowed -> {
                        val close = regexEnd(i, end)
                        if (close > 0) spans.add(i, close, CodeToken.STRING)
                        i = if (close > 0) close else i + 1
                        regexAllowed = false
                    }
                    c in '0'..'9' -> {
                        val start = i
                        while (i < end && (text[i].isLetterOrDigit() || text[i] == '.' || text[i] == '_')) i++
                        spans.add(start, i, CodeToken.NUMBER)
                        regexAllowed = false
                    }
                    c.isLetter() || c == '_' || c == '$' -> {
                        val start = i
                        while (i < end && (text[i].isLetterOrDigit() || text[i] == '_' || text[i] == '$')) i++
                        val word = if (i - start <= 10) text.substring(start, i) else ""
                        val isMember = start > from && text[start - 1] == '.'
                        if (!isMember && word in KEYWORDS) spans.add(start, i, CodeToken.TAG)
                        regexAllowed = !isMember && word in KEYWORDS_BEFORE_REGEX
                    }
                    else -> {
                        regexAllowed = c != ')' && c != ']' && c != '}'
                        i++
                    }
                }
            }
        }

        /** End of a regular expression that opens at [from], or -1 when the slash is a division. */
        private fun regexEnd(from: Int, end: Int): Int {
            val limit = minOf(end, from + MAX_REGEX_LENGTH)
            var inClass = false
            var i = from + 1
            while (i < limit) {
                when (text[i]) {
                    '\n', '\r' -> return -1
                    '\\' -> i++
                    '[' -> inClass = true
                    ']' -> inClass = false
                    '/' -> if (!inClass) {
                        i++
                        while (i < end && text[i].isLetter()) i++
                        return i
                    }
                }
                i++
            }
            return -1
        }

        fun json() {
            val end = text.length
            var i = 0
            while (i < end) {
                val c = text[i]
                val start = i
                when {
                    c == '"' -> {
                        i = quotedEnd(i, end, escapes = true, multiline = false).coerceAtMost(end)
                        var after = i
                        while (after < end && text[after].isWhitespace()) after++
                        val isKey = after < end && text[after] == ':'
                        spans.add(start, i, if (isKey) CodeToken.TAG else CodeToken.STRING)
                        i = after
                    }
                    c in '0'..'9' || c == '-' -> {
                        while (i < end && (text[i].isLetterOrDigit() || text[i] in "+-.")) i++
                        spans.add(start, i, CodeToken.NUMBER)
                    }
                    c.isLetter() -> {
                        while (i < end && text[i].isLetter()) i++
                        if (i - start <= 5 && text.substring(start, i) in JSON_WORDS) spans.add(start, i, CodeToken.NUMBER)
                    }
                    else -> i++
                }
            }
        }

        fun markdown() {
            val end = text.length
            var i = 0
            while (i < end) {
                val close = lineEnd(i, end)
                var hashes = i
                while (hashes < close && hashes - i < 7 && text[hashes] == '#') hashes++
                val level = hashes - i
                if (level in 1..6 && (hashes == close || text[hashes] == ' ')) spans.add(i, close, CodeToken.TAG)
                i = close + 1
            }
        }
    }
}
