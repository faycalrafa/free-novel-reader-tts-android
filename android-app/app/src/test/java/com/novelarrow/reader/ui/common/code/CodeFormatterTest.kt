package com.novelarrow.reader.ui.common.code

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeFormatterTest {
    private val colors = CodeColors(Color.Blue, Color.Cyan, Color.Green, Color.Gray, Color.Red)

    private fun coloured(text: String, language: String): List<Pair<String, CodeToken>> = buildList {
        CodeHighlighter.scan(text, language).forEachIn(0, text.length) { start, end, token -> add(text.substring(start, end) to token) }
    }

    @Test
    fun `html page is indented by two spaces`() {
        val out = CodeFormatter.format("<html><head></head><body><div><p>One</p><p>Two</p></div></body></html>", "html")
        val expected = """
            <html>
              <head></head>
              <body>
                <div>
                  <p>One</p>
                  <p>Two</p>
                </div>
              </body>
            </html>
        """.trimIndent()
        assertEquals(expected, out)
    }

    @Test
    fun `html fragment does not gain a page around it`() {
        val out = CodeFormatter.format("<div><p>One</p></div><p>Two</p>", "html")
        assertEquals("<div>\n  <p>One</p>\n</div>\n<p>Two</p>", out)
    }

    @Test
    fun `html cut off inside a tag comes back unchanged`() {
        listOf("<p>One</p><p class=\"tw", "<html><body><p>One</p><!-- lost", "<?xml version=\"1.0\"?><html><body/></html>").forEach {
            assertEquals(it, CodeFormatter.format(it, "html"))
        }
    }

    @Test
    fun `json gets two spaces and keeps every token as written`() {
        val source = """{"b":1.0,"a":[12345678901234567890,1e5,"x\u00e9 , : {\"q\"}"],"b":null,"e":{ },"f":[]}"""
        val expected = """
            {
              "b": 1.0,
              "a": [
                12345678901234567890,
                1e5,
                "x\u00e9 , : {\"q\"}"
              ],
              "b": null,
              "e": {},
              "f": []
            }
        """.trimIndent()
        assertEquals(expected, CodeFormatter.format(source, "json"))
        assertEquals(expected, CodeFormatter.format(expected, "json"))
    }

    @Test
    fun `malformed json comes back unchanged`() {
        listOf("{\"a\":1", "{\"a\" 1}", "[1 2]", "{\"a\":1} tail", "[1,]", "{\"a\":\"open}", "[".repeat(300) + "]".repeat(300)).forEach {
            assertEquals(it, CodeFormatter.format(it, "json"))
        }
    }

    @Test
    fun `other languages are never reformatted`() {
        val script = "function a( ){return   1}\r\n"
        listOf("javascript", "markdown", "xml", "plaintext").forEach { assertEquals(script, CodeFormatter.format(script, it)) }
    }

    @Test
    fun `javascript colours keywords, strings, numbers and comments`() {
        val source = "const a = 'it\\'s'; // note 'x'\nif (a) { b = 42 /* c */ + `t\n\${a}` }"
        assertEquals(
            listOf(
                "const" to CodeToken.TAG, "'it\\'s'" to CodeToken.STRING, "// note 'x'" to CodeToken.COMMENT,
                "if" to CodeToken.TAG, "42" to CodeToken.NUMBER, "/* c */" to CodeToken.COMMENT, "`t\n\${a}`" to CodeToken.STRING
            ),
            coloured(source, "javascript")
        )
    }

    @Test
    fun `quotes in a regular expression do not open a string`() {
        assertEquals(
            listOf("/[\"'`/]/g" to CodeToken.STRING, "return" to CodeToken.TAG),
            coloured("a.replace(/[\"'`/]/g, b / c); return", "javascript")
        )
    }

    @Test
    fun `html colours tags, attributes, strings, comments and inline scripts`() {
        val source = "<!-- c --><a href=\"x>y\">text</a><script>var i</script>"
        assertEquals(
            listOf(
                "<!-- c -->" to CodeToken.COMMENT, "<a" to CodeToken.TAG, "href" to CodeToken.ATTRIBUTE,
                "\"x>y\"" to CodeToken.STRING, ">" to CodeToken.TAG, "</a" to CodeToken.TAG, ">" to CodeToken.TAG,
                "<script" to CodeToken.TAG, ">" to CodeToken.TAG, "var" to CodeToken.TAG, "</script" to CodeToken.TAG, ">" to CodeToken.TAG
            ),
            coloured(source, "html")
        )
    }

    @Test
    fun `json keys and values and markdown headings are coloured`() {
        assertEquals(
            listOf("\"k\"" to CodeToken.TAG, "\"v\"" to CodeToken.STRING, "\"n\"" to CodeToken.TAG, "-1.5" to CodeToken.NUMBER),
            coloured("{\"k\" : \"v\", \"n\": -1.5}", "json")
        )
        assertEquals(listOf("# Title" to CodeToken.TAG), coloured("# Title\n#tag\ntext # no", "markdown"))
    }

    @Test
    fun `unclosed constructs keep the whole text`() {
        listOf("<a href=\"x", "<", "</", "<!--", "'a\\", "/* a", "`a", "\"a\\", "/[", "<script>'").forEach { source ->
            listOf("html", "javascript", "json", "markdown").forEach {
                assertEquals(source, CodeHighlighter.highlight(source, it, colors).text)
            }
        }
    }

    @Test
    fun `one megabyte is highlighted in under two seconds`() {
        fun big(part: String) = part.repeat(1_000_000 / part.length + 1)
        val sources = listOf(
            big("<div class=\"a\" id='b'>text <b>x</b></div>\n") to "html",
            big("<") to "html",
            big("<a \"") to "html",
            big("const a = 'b' + 12; // c\n") to "javascript",
            big("=/[") to "javascript",
            big("{\"a\": 1, \"b\": \"c\"},") to "json",
            big("# a\n") to "markdown"
        )
        CodeHighlighter.highlight(sources[0].first, "html", colors)
        sources.forEach { (text, language) ->
            val start = System.nanoTime()
            assertEquals(text.length, CodeHighlighter.highlight(text, language, colors).length)
            val millis = (System.nanoTime() - start) / 1_000_000
            assertTrue("${text.take(12)} took $millis ms", millis < 2_000)
        }
    }
}
