package com.novelarrow.reader.ui.common.code

import com.novelarrow.reader.util.AppLogger
import kotlinx.serialization.json.Json
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

/** Re-indents HTML and JSON. Whatever cannot be formatted without losing text comes back unchanged. */
object CodeFormatter {
    private const val TAG = "CodeFormatter"
    private const val MAX_JSON_DEPTH = 200
    private const val WHITESPACE = " \t\r\n"
    private val HTML = setOf("html", "htm", "xhtml")
    private val WHOLE_DOCUMENT = Regex("<(?:!doctype|html|head|body)[\\s/>]", RegexOption.IGNORE_CASE)

    fun canFormat(language: String): Boolean = language.lowercase().let { it in HTML || it == "json" }

    fun format(text: String, language: String): String {
        if (text.isBlank() || !canFormat(language)) return text
        return try {
            if (language.lowercase() == "json") formatJson(text) else formatHtml(text)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Could not format $language, showing it unchanged: ${e.message}", e)
            text
        }
    }

    private fun formatHtml(text: String): String {
        // An HTML parser turns an XML declaration into a comment.
        if (text.trimStart('\uFEFF', ' ', '\t', '\r', '\n').startsWith("<?xml")) return text

        val parser = Parser.htmlParser().setTrackErrors(Int.MAX_VALUE)
        val isWhole = WHOLE_DOCUMENT.containsMatchIn(text)
        val document = if (isWhole) {
            Jsoup.parse(text, "", parser)
        } else {
            Document.createShell("").also { shell ->
                shell.body().appendChildren(parser.parseFragmentInput(text, Element("body"), ""))
            }
        }
        // Jsoup drops a tag or comment that is cut off by the end of the file.
        val cutOff = parser.errors.firstOrNull { it.errorMessage.contains("end of file", ignoreCase = true) }
        if (cutOff != null) {
            AppLogger.w(TAG, "HTML ends inside a tag, showing it unchanged: ${cutOff.errorMessage}")
            return text
        }
        document.outputSettings().indentAmount(2).prettyPrint(true)
        return if (isWhole) document.html() else document.body().html()
    }

    /** Only whitespace between tokens changes: key order, numbers, escapes and repeated keys stay as written. */
    private fun formatJson(text: String): String {
        Json.parseToJsonElement(text)
        val out = StringBuilder(text.length + text.length / 2)
        var depth = 0
        var i = 0

        fun newLine() {
            out.append('\n')
            repeat(depth) { out.append("  ") }
        }

        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' -> {
                    val start = i++
                    while (text[i] != '"') i += if (text[i] == '\\') 2 else 1
                    out.append(text, start, i + 1)
                }
                c == '{' || c == '[' -> {
                    out.append(c)
                    var next = i + 1
                    while (text[next] in WHITESPACE) next++
                    if (text[next] == '}' || text[next] == ']') {
                        out.append(text[next])
                        i = next
                    } else {
                        require(++depth <= MAX_JSON_DEPTH) { "nested deeper than $MAX_JSON_DEPTH levels" }
                        newLine()
                    }
                }
                c == '}' || c == ']' -> {
                    depth--
                    newLine()
                    out.append(c)
                }
                c == ',' -> {
                    out.append(c)
                    newLine()
                }
                c == ':' -> out.append(": ")
                c !in WHITESPACE -> out.append(c)
            }
            i++
        }
        return out.toString()
    }
}
