package com.novelarrow.reader.ui.common.code

import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeEditorStateTest {
    private fun editor(text: String, language: String = "javascript", readOnly: Boolean = false) =
        CodeEditorState(text, language, readOnly).also { runBlocking { it.prepare() } }

    private fun CodeEditorState.search(what: String) {
        query = what
        runBlocking { refreshMatches(text, query, matchCase) }
    }

    @Test
    fun `text that can be saved opens exactly as it came`() {
        listOf("<div><p>a</p></div>\r\n\tb \r\n\r\n", "\uFEFF{\"a\":1}\rx", "").forEach { source ->
            listOf("html", "json", "javascript").forEach { language ->
                val state = editor(source, language)
                state.startEditing()
                state.stopEditing()
                assertEquals(source, state.text)
                assertFalse(state.isDirty)
            }
        }
    }

    @Test
    fun `read only page opens formatted and is not dirty`() {
        val state = editor("<div><p>a</p></div>", "html", readOnly = true)
        assertEquals("<div>\n  <p>a</p>\n</div>", state.text)
        assertFalse(state.isDirty)
        assertFalse(state.isBusy)
        assertFalse(state.canUndo)
    }

    @Test
    fun `search counts matches and wraps around both ways`() {
        val state = editor("Cat cat CAT dog")
        state.search("cat")
        assertEquals(3, state.matches.size)
        assertEquals(0, state.currentMatch)
        state.previousMatch()
        assertEquals(2, state.currentMatch)
        state.nextMatch()
        assertEquals(0, state.currentMatch)
        state.matchCase = true
        state.search("cat")
        assertEquals(listOf(4), state.matches.toList())
        state.search("bird")
        assertEquals(-1, state.currentMatch)
        state.nextMatch()
        assertNull(state.currentRange())
    }

    @Test
    fun `matches do not overlap and are only shown for the text they were found in`() {
        assertEquals(listOf(0, 2), CodeEditorState.findMatches("aaaaa", "aa", true).toList())
        assertEquals(0, CodeEditorState.findMatches("aaa", "", true).size)
        val state = editor("a b a")
        state.search("a")
        assertEquals(2, state.matchesIn("a b a").size)
        assertEquals(0, state.matchesIn("b a a").size)
    }

    @Test
    fun `replace changes the current match and moves to the next`() {
        val state = editor("a b a b a")
        state.search("a")
        state.nextMatch()
        state.replacement = "aa"
        state.replaceCurrent()
        assertEquals("a b aa b a", state.text)
        assertEquals(TextRange(9, 10), state.currentRange())
    }

    @Test
    fun `replace after an edit shows the match before touching the text`() {
        val state = editor("one two")
        state.search("two")
        state.startEditing()
        state.insert("two, ")
        state.replacement = "X"
        state.replaceCurrent()
        assertEquals("two, one two", state.text)
        state.replaceCurrent()
        assertEquals(1, Regex("X").findAll(state.text).count())
    }

    @Test
    fun `replace all is literal and one undo brings it back`() {
        val source = "x.y X.Y xzy"
        val state = editor(source)
        state.query = "x.y"
        state.replacement = "\$1\\x.y"
        assertEquals(2, state.replaceAll())
        assertEquals("\$1\\x.y \$1\\x.y xzy", state.text)
        assertTrue(state.isDirty)
        state.undo()
        assertEquals(source, state.text)
        assertFalse(state.isDirty)
    }

    @Test
    fun `toolbar edits undo in reverse order`() {
        val state = editor("{\"a\":1}", "json")
        assertTrue(runBlocking { state.format() })
        assertFalse(runBlocking { state.format() })
        state.selectAll()
        state.deleteSelection()
        state.insert("new")
        assertEquals("new", state.text)
        state.undo()
        assertEquals("", state.text)
        state.undo()
        assertEquals("{\n  \"a\": 1\n}", state.text)
        state.undo()
        assertEquals("{\"a\":1}", state.text)
        assertFalse(state.canUndo)
    }

    @Test
    fun `rename rewrites the name line only`() {
        val code = "// ==UserScript==\r\n// @namespace  n\r\n// @name         Old\r\n// @name:fr  Vieux\r\n// ==/UserScript==\r\nrun('// @name x')"
        assertEquals(code.replace("Old", "A \$1 b"), CodeEditorState.renameUserscript(code, " A \$1 b "))
    }

    @Test
    fun `rename adds a name line where the metadata reader finds it`() {
        val header = "// ==UserScript==\n// @match  *\n// ==/UserScript==\n// @name  body"
        val body = "run()"
        listOf(header, body, "").forEach { code ->
            val renamed = CodeEditorState.renameUserscript(code, "New")
            assertEquals("New", com.novelarrow.reader.data.userscript.UserscriptMetadataParser.parse(renamed).name)
            assertTrue(renamed.endsWith(code.substringAfter("// @match")))
        }
        assertEquals(body, CodeEditorState.renameUserscript(body, "  "))
    }

    @Test
    fun `rows keep every character and cut very long lines`() {
        val long = "é😀".repeat(3_000)
        val text = "a\r\n\r\n$long\nb\rc"
        val rows = CodeRows.of(text)
        val joined = StringBuilder()
        for (row in 0 until rows.size) {
            assertTrue(rows.end(row) - rows.start(row) <= CodeRows.MAX_ROW_LENGTH + 1)
            assertEquals(row, rows.rowAt(rows.start(row)))
            joined.append(text, rows.start(row), rows.end(row))
            assertFalse(rows.end(row) < text.length && text[rows.end(row)].isLowSurrogate())
        }
        assertEquals("a${long}bc", joined.toString())
        assertEquals(5, rows.lineCount)
        assertEquals(listOf(1, 2, 3, null), (0..3).map { rows.lineNumber(it) })
    }
}
