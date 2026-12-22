package com.novelarrow.reader.ui.common.code

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The text cut into screen rows: one per line, and several for a very long line, because one Text
 * holding a minified page would freeze the screen. Row ends leave out the line break.
 */
class CodeRows private constructor(
    private val starts: IntArray,
    private val ends: IntArray,
    private val lines: IntArray,
    val size: Int
) {
    val lineCount: Int get() = lines[size - 1]
    fun start(row: Int): Int = starts[row]
    fun end(row: Int): Int = ends[row]

    /** Line number from 1, or null when the row continues the line above. */
    fun lineNumber(row: Int): Int? = lines[row].takeIf { row == 0 || lines[row - 1] != it }

    fun rowAt(offset: Int): Int {
        val found = starts.binarySearch(offset, 0, size)
        return if (found >= 0) found else (-found - 2).coerceAtLeast(0)
    }

    companion object {
        const val MAX_ROW_LENGTH = 2_000

        fun of(text: String): CodeRows {
            var starts = IntArray(256)
            var ends = IntArray(256)
            var lines = IntArray(256)
            var size = 0
            var line = 1
            fun add(start: Int, end: Int) {
                if (size == starts.size) {
                    starts = starts.copyOf(size * 2)
                    ends = ends.copyOf(size * 2)
                    lines = lines.copyOf(size * 2)
                }
                starts[size] = start
                ends[size] = end
                lines[size++] = line
            }

            var start = 0
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '\n' || c == '\r') {
                    add(start, i)
                    line++
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    start = i + 1
                } else if (i - start >= MAX_ROW_LENGTH && !c.isLowSurrogate()) {
                    add(start, i)
                    start = i
                }
                i++
            }
            add(start, text.length)
            return CodeRows(starts, ends, lines, size)
        }
    }
}

/** A finished view of one version of the text. */
class CodeDocument(val text: String, val rows: CodeRows, val spans: CodeSpans) {
    companion object {
        fun of(text: String, language: String) = CodeDocument(text, CodeRows.of(text), CodeHighlighter.scan(text, language))
    }
}

/**
 * [buffer] is the only copy of the text: the view, search, copy and save all read it, so what is
 * saved is what is shown. Line endings are kept as they came.
 */
@OptIn(ExperimentalFoundationApi::class)
@Stable
class CodeEditorState(initialContent: String, val language: String, val readOnly: Boolean) {
    val buffer = TextFieldState(initialContent, TextRange.Zero)
    private var savedText by mutableStateOf(initialContent)
    private var isPrepared = !(readOnly && CodeFormatter.canFormat(language))

    var isEditing by mutableStateOf(false)
        private set

    /** Start of the first row on screen while the text is not being edited. */
    var visibleOffset = 0
    private val place: Int get() = if (isEditing) buffer.selection.min else visibleOffset
    var isWrapping by mutableStateOf(true)
    var isBusy by mutableStateOf(!isPrepared)
        private set
    var document by mutableStateOf<CodeDocument?>(null)
        private set

    var isSearchOpen by mutableStateOf(false)
    var isReplaceOpen by mutableStateOf(false)
    var query by mutableStateOf("")
    var replacement by mutableStateOf("")
    var matchCase by mutableStateOf(false)
    var matches by mutableStateOf(IntArray(0))
        private set
    var currentMatch by mutableIntStateOf(-1)
        private set

    /** Grows when the screen should move to the current match, which typing in the text must not cause. */
    var jumpCount by mutableIntStateOf(0)
        private set
    private var matchedText = ""
    private var matchedQuery = ""
    private var matchedCase = false

    val text: String get() = buffer.text.toString()
    val isDirty: Boolean by derivedStateOf { !buffer.text.contentEquals(savedText) }
    val canUndo: Boolean get() = buffer.undoState.canUndo

    /** A page source is only looked at, so it opens formatted. Text that can be saved opens as it is on disk. */
    suspend fun prepare() {
        if (isPrepared) return
        val formatted = withContext(Dispatchers.Default) { CodeFormatter.format(savedText, language) }
        savedText = formatted
        buffer.edit {
            replace(0, length, formatted)
            selection = TextRange.Zero
        }
        buffer.undoState.clearHistory()
        isPrepared = true
        isBusy = false
    }

    suspend fun refreshDocument(text: String) {
        if (document?.text == text) return
        document = withContext(Dispatchers.Default) { CodeDocument.of(text, language) }
    }

    /** Returns false when there was nothing to change, or the text changed while formatting. */
    suspend fun format(): Boolean {
        val before = text
        isBusy = true
        try {
            val formatted = withContext(Dispatchers.Default) { CodeFormatter.format(before, language) }
            if (formatted == before || text != before) return false
            replaceEverything(formatted, 0)
            return true
        } finally {
            isBusy = false
        }
    }

    // Editing from the toolbar. The buffer records each call as its own undo step.

    private fun replaceEverything(newText: String, cursor: Int) {
        buffer.edit {
            replace(0, length, newText)
            selection = TextRange(cursor.coerceIn(0, newText.length))
        }
    }

    private fun replaceRange(start: Int, end: Int, newText: String) {
        buffer.edit {
            replace(start, end, newText)
            selection = TextRange(start + newText.length)
        }
    }

    fun undo() = buffer.undoState.undo()

    fun selectAll() = buffer.edit { selection = TextRange(0, length) }

    fun selectedText(): String = buffer.selection.let { text.substring(it.min, it.max) }

    fun deleteSelection() {
        if (!buffer.selection.collapsed) replaceRange(buffer.selection.min, buffer.selection.max, "")
    }

    fun insert(newText: String) = replaceRange(buffer.selection.min, buffer.selection.max, newText)

    fun select(range: TextRange) = buffer.edit {
        selection = TextRange(range.start.coerceIn(0, length), range.end.coerceIn(0, length))
    }

    /** Typing starts at the line that was on screen. */
    fun startEditing() {
        if (readOnly || isEditing) return
        select(TextRange(visibleOffset))
        isEditing = true
    }

    fun stopEditing() {
        visibleOffset = buffer.selection.min
        isEditing = false
    }

    fun rename(name: String) {
        val before = text
        val after = renameUserscript(before, name)
        if (after != before) replaceEverything(after, buffer.selection.min)
    }

    // Search

    val matchLength: Int get() = matchedQuery.length

    /** Match starts for exactly this text; none while a newer search is still running. */
    fun matchesIn(shown: String): IntArray = if (matches.isNotEmpty() && shown == matchedText) matches else IntArray(0)

    fun currentRange(): TextRange? = matches.getOrNull(currentMatch)?.let { TextRange(it, it + matchLength) }

    suspend fun refreshMatches(text: String, query: String, matchCase: Boolean) {
        if (isSearched(text, query, matchCase)) return
        val found = withContext(Dispatchers.Default) { findMatches(text, query, matchCase) }
        // The first match for a new search; the nearest one after the old place when only the text changed.
        val isNewSearch = query != matchedQuery || matchCase != matchedCase
        val from = if (isNewSearch) place else currentRange()?.min ?: 0
        showMatches(text, query, matchCase, found, from)
        if (isNewSearch) jumpCount++
    }

    private fun isSearched(text: String, query: String, matchCase: Boolean) =
        query == matchedQuery && matchCase == matchedCase && text == matchedText

    private fun searchNow(from: Int) {
        val now = text
        showMatches(now, query, matchCase, findMatches(now, query, matchCase), from)
        jumpCount++
    }

    private fun showMatches(text: String, query: String, matchCase: Boolean, found: IntArray, from: Int) {
        matchedText = text
        matchedQuery = query
        matchedCase = matchCase
        matches = found
        currentMatch = if (found.isEmpty()) -1 else found.indexOfFirst { it >= from }.coerceAtLeast(0)
    }

    fun nextMatch() = step(1)
    fun previousMatch() = step(-1)

    private fun step(by: Int) {
        if (!isSearched(text, query, matchCase)) return searchNow(currentRange()?.min ?: place)
        if (matches.isEmpty()) return
        currentMatch = (currentMatch + by).mod(matches.size)
        jumpCount++
    }

    fun replaceCurrent() {
        // Never replace at a place found in older text: show the match first instead.
        if (readOnly || !isSearched(text, query, matchCase)) return step(0)
        val range = currentRange() ?: return
        replaceRange(range.min, range.max, replacement)
        searchNow(range.min + replacement.length)
    }

    /** Returns how many places changed. One undo brings all of them back. */
    fun replaceAll(): Int {
        if (readOnly) return 0
        val before = text
        val found = findMatches(before, query, matchCase)
        if (found.isEmpty()) return 0
        val out = StringBuilder(before.length)
        var from = 0
        for (start in found) {
            out.append(before, from, start).append(replacement)
            from = start + query.length
        }
        out.append(before, from, before.length)
        replaceEverything(out.toString(), buffer.selection.min)
        searchNow(0)
        return found.size
    }

    fun closeSearch() {
        isSearchOpen = false
        isReplaceOpen = false
        query = ""
        showMatches("", "", matchCase, IntArray(0), 0)
    }

    companion object {
        fun findMatches(text: String, query: String, matchCase: Boolean): IntArray {
            if (query.isEmpty()) return IntArray(0)
            var found = IntArray(64)
            var count = 0
            var at = text.indexOf(query, 0, ignoreCase = !matchCase)
            while (at >= 0) {
                if (count == found.size) found = found.copyOf(count * 2)
                found[count++] = at
                at = text.indexOf(query, at + query.length, ignoreCase = !matchCase)
            }
            return found.copyOf(count)
        }

        private val HEADER_START = Regex("==UserScript==[^\\r\\n]*", RegexOption.IGNORE_CASE)
        private val HEADER_END = Regex("==/UserScript==", RegexOption.IGNORE_CASE)
        private val NAME_LINE = Regex("(?m)^([ \\t]*//[ \\t]*@name)(?:([ \\t]+)[^\\r\\n]*)?(?=[\\r\\n]|\\z)", RegexOption.IGNORE_CASE)

        /** Rewrites the script's `// @name` line, or adds one where the metadata reader looks for it. */
        fun renameUserscript(code: String, newName: String): String {
            val name = newName.replace(Regex("[\\r\\n]+"), " ").trim()
            if (name.isEmpty()) return code
            val newLine = if ("\r\n" in code) "\r\n" else "\n"
            val header = HEADER_START.find(code)
            val headerEnd = header?.let { HEADER_END.find(code, it.range.last + 1)?.range?.first } ?: code.length
            val line = NAME_LINE.find(code, header?.let { it.range.last + 1 } ?: 0)?.takeIf { it.range.first < headerEnd }
            return when {
                line != null -> {
                    val gap = line.groupValues[2].ifEmpty { "         " }
                    code.replaceRange(line.range, line.groupValues[1] + gap + name)
                }
                header != null -> code.replaceRange(header.range, "${header.value}$newLine// @name         $name")
                else -> listOf("// ==UserScript==", "// @name         $name", "// ==/UserScript==", code).joinToString(newLine)
            }
        }
    }
}
