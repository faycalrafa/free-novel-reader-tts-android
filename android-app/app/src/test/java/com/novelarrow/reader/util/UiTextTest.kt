package com.novelarrow.reader.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The texts of both languages match, and the source has no visible text. */
class UiTextTest {
    private data class Entry(val file: String, val texts: List<String>, val quantities: Set<String>) {
        val placeholders: Set<String>
            get() = texts.flatMap { text -> PLACEHOLDER.findAll(text).map { it.value } }.toSet()
    }

    private fun load(folder: String): Map<String, Entry> {
        val files = File("src/main/res/$folder").listFiles { file -> file.name.startsWith("strings") }.orEmpty()
        val entries = files.flatMap { file ->
            val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement.childNodes
            (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
                .filter { it.getAttribute("translatable") != "false" }
                .map { element ->
                    val items = element.getElementsByTagName("item")
                    val forms = (0 until items.length).map { items.item(it) as Element }
                    element.getAttribute("name") to Entry(
                        file.name,
                        if (forms.isEmpty()) listOf(element.textContent) else forms.map { it.textContent },
                        forms.map { it.getAttribute("quantity") }.filter { it.isNotEmpty() }.toSet(),
                    )
                }
        }
        assertEquals("a name is used twice", entries.size, entries.map { it.first }.toSet().size)
        return entries.toMap()
    }

    private val english = load("values")
    private val arabic = load("values-ar")

    @Test
    fun bothLanguagesHaveTheSameKeysInTheSameFiles() {
        assertTrue(english.isNotEmpty())
        assertEquals(english.mapValues { it.value.file }.toSortedMap(), arabic.mapValues { it.value.file }.toSortedMap())
    }

    @Test
    fun listsHaveTheSameLength() {
        english.filterValues { it.quantities.isEmpty() }.forEach { (name, entry) ->
            assertEquals(name, entry.texts.size, arabic.getValue(name).texts.size)
        }
    }

    @Test
    fun placeholdersMatch() {
        english.forEach { (name, entry) ->
            assertEquals(name, entry.placeholders, arabic.getValue(name).placeholders)
        }
    }

    @Test
    fun pluralsHaveAllForms() {
        assertEquals(english.filterValues { it.quantities.isNotEmpty() }.keys, arabic.filterValues { it.quantities.isNotEmpty() }.keys)
        english.filterValues { it.quantities.isNotEmpty() }.forEach { (name, entry) ->
            assertEquals(name, setOf("one", "other"), entry.quantities)
            assertEquals(name, setOf("zero", "one", "two", "few", "many", "other"), arabic.getValue(name).quantities)
        }
    }

    @Test
    fun arabicTextsAreArabic() {
        val untranslated = arabic.flatMap { (name, entry) ->
            entry.texts
                .filter { text -> text.replace(PLACEHOLDER, "").replace(ESCAPE, "").any { it.isLetter() } }
                .filter { text -> text !in NAMES && text.none { it in '\u0600'..'\u06FF' } }
                .map { "$name: $it" }
        }
        assertEquals(emptyList<String>(), untranslated)
    }

    /** An unescaped quote disappears from the text without a build error. */
    @Test
    fun quotesAreEscaped() {
        val bare = Regex("""(?<!\\)['"]""")
        val found = (english + arabic.mapKeys { "${it.key} (ar)" })
            .filterValues { entry -> entry.texts.any(bare::containsMatchIn) }
        assertEquals(emptySet<String>(), found.keys)
    }

    @Test
    fun noTextIsWrittenInTheSource() {
        val root = File("src/main/java/com/novelarrow/reader")
        val sources = root.walk().filter { it.extension == "kt" }.toList()
        assertTrue("no sources", sources.isNotEmpty())
        val found = sources.flatMap { file ->
            visibleLiterals(file.readText()).map { file.toRelativeString(root) to it }
        }.toSet()
        assertEquals("not in the resources", emptySet<Any>(), found - ALLOWED)
        assertEquals("allowed but not used any more", emptySet<Any>(), ALLOWED - found)
    }

    @Test
    fun bothGuidesHaveTheSameCode() {
        val block = Regex("""^ *```.*?^ *```$""", setOf(RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL))
        val inline = Regex("`[^`\n]+`")
        val (english, arabic) = listOf("raw", "raw-ar").map { File("src/main/res/$it/api_docs.md").readText() }
        assertEquals(block.findAll(english).map { it.value }.toList(), block.findAll(arabic).map { it.value }.toList())
        assertEquals(
            emptySet<String>(),
            inline.findAll(block.replace(english, "")).map { it.value }.toSet() -
                inline.findAll(block.replace(arabic, "")).map { it.value }.toSet(),
        )
    }

    @Test
    fun theSourceCheckFindsTexts() {
        val samples = listOf(
            """Text("Hello")""",
            """Text(text = if (a) stringResource(R.string.b) else "Hello")""",
            "Text(\n    if (a) \"\"\n    else \"Hello\"\n)",
            """title = { Text("#${'$'}{if (a) "Hello" else ""}") }""",
            """Icon(icon, contentDescription = "Hello")""",
            """Toast.makeText(context, "Hello", Toast.LENGTH_SHORT)""",
            """state.copy(toastMessage = "Hello")""",
            """builder.addAction(icon, "Hello", intent)""",
        )
        samples.forEach { assertEquals(it, listOf("Hello"), visibleLiterals(it)) }

        val clean = listOf(
            """Text("${'$'}{a.size}%")""",
            """Text(stringResource(R.string.speed, "1.0x"))""",
            """Text(if (mode == "dark") a else b)""",
            """// Text("Hello")""",
            """val selector = "a[title=\"Hello\"]"""",
            """animateFloatAsState(1f, label = "pulseAlpha")""",
            "title = a\nlog(\"Hello\")",
        )
        clean.forEach { assertEquals(it, emptyList<String>(), visibleLiterals(it)) }
    }

    /** The string literals with letters that [source] passes to something visible. */
    private fun visibleLiterals(source: String): List<String> {
        val code = COMMENT.replace(source) { if (it.value.startsWith("/")) "" else it.value }
        val strings = STRING.findAll(code).map { it.range }.toList()
        val isCode = { match: MatchResult -> strings.none { match.range.first in it } }
        val calls = CALL.findAll(code).filter(isCode).map { literals(code, it.range.last + 1, wholeCall = true) }
        val arguments = ARGUMENT.findAll(code).filter(isCode).map { match ->
            literals(code, match.range.last + 1, wholeCall = false)
                .filterNot { match.groupValues[1] == "label" && ANIMATION_LABEL.matches(it) }
        }
        return (calls + arguments).flatten().distinct()
            .filter { text -> text !in NAMES && text.any { it.isLetter() } }.toList()
    }

    /**
     * The literals of the expression at [start], or of all arguments up to the closing bracket. Literals that are
     * compared or passed to another function are left out.
     */
    private fun literals(code: String, start: Int, wholeCall: Boolean): List<String> {
        val found = mutableListOf<String>()
        val brackets = ArrayDeque<Boolean>()
        var index = start
        while (index < code.length) {
            val char = code[index]
            when {
                char == '"' -> {
                    val before = code.substring(start, index).trimEnd()
                    val text = StringBuilder()
                    val inner = mutableListOf<String>()
                    index = readString(code, index, text, inner)
                    val isCompared = before.endsWith("==") || before.endsWith("!=")
                    if (!isCompared && brackets.none { it }) found += listOf(text.toString()) + inner
                    continue
                }
                char == '\'' -> index += if (code[index + 1] == '\\') 3 else 2
                // `if (`, `when (` and plain brackets do not hide a literal; the brackets of a call do.
                char in "([" -> brackets += CALLEE.containsMatchIn(code.substring(start, index)) &&
                    !KEYWORD.containsMatchIn(code.substring(start, index))
                char == '{' -> brackets += false
                char in ")]}" -> if (brackets.removeLastOrNull() == null) return found
                char == ',' && !wholeCall && brackets.isEmpty() -> return found
                char == '\n' && !wholeCall && brackets.isEmpty() && isComplete(code, start, index) -> return found
            }
            index++
        }
        return found
    }

    private fun isComplete(code: String, start: Int, end: Int): Boolean {
        val before = code.substring(start, end).trimEnd()
        if (before.isEmpty() || CONTINUED.containsMatchIn(before)) return false
        return !CONTINUATION.containsMatchIn(code.substring(end).trimStart())
    }

    /** Adds the text without templates to [text], the literals inside templates to [inner], and returns the end. */
    private fun readString(code: String, start: Int, text: StringBuilder, inner: MutableList<String>): Int {
        val quote = if (code.startsWith("\"\"\"", start)) "\"\"\"" else "\""
        var index = start + quote.length
        while (index < code.length && !code.startsWith(quote, index)) {
            when {
                code[index] == '\\' && quote.length == 1 -> index += if (code[index + 1] == 'u') 6 else 2
                code.startsWith("\${", index) -> {
                    val end = templateEnd(code, index + 2)
                    inner += literals(code.substring(0, end), index + 2, wholeCall = true)
                    index = end + 1
                }
                code[index] == '$' && code[index + 1].isLetter() -> {
                    index++
                    while (code[index].isLetterOrDigit() || code[index] == '_') index++
                }
                else -> text.append(code[index++])
            }
        }
        return index + quote.length
    }

    private fun templateEnd(code: String, start: Int): Int {
        var depth = 0
        var index = start
        while (index < code.length) {
            when (code[index]) {
                '"' -> {
                    index = readString(code, index, StringBuilder(), mutableListOf())
                    continue
                }
                '{' -> depth++
                '}' -> if (depth-- == 0) return index
            }
            index++
        }
        return index
    }

    private companion object {
        /** Names that are the same in both languages. */
        val NAMES = setOf("BookReader", "BookReader Pro", "Phonon Voices", "Android", "PDF", "EPUB", "MP3", "WAV", "CSS", "English", "Google", "Aa")

        /** Texts that stay in the source, as file and text. */
        val ALLOWED = setOf(
            // The sample novel is stored in the library in English.
            "data/repository/SampleNovelLoader.kt" to "Introduction to Quantum Mechanics",
            "data/repository/SampleNovelLoader.kt" to "Chapter 1: The Wave-Particle Duality",
            "data/repository/SampleNovelLoader.kt" to "Chapter 2: Superposition and Schrödinger's Cat",
            "data/repository/SampleNovelLoader.kt" to "Chapter 3: Quantum Entanglement and Spooky Action",
            // The name of the exported file.
            "playback/AudioExportService.kt" to "Shared_Text",
            // A name in front of the address of the project.
            "ui/about/AboutCards.kt" to "GitHub: ",
        )

        val PLACEHOLDER = Regex("""%(\d+\$)?[\d.,+-]*[a-zA-Z]""")
        val ESCAPE = Regex("""\\(u[0-9a-fA-F]{4}|.)""")

        val STRING = Regex("""\"\"\"[\s\S]*?\"\"\"|"(?:[^"\\\n]|\\.)*"""")

        // Strings are matched first, so that addresses in them are not taken for comments.
        val COMMENT = Regex(STRING.pattern + """|//[^\n]*|/\*[\s\S]*?\*/""")
        val CALL = Regex(
            """(?:\bText|\bToast\.makeText|\.(?:setContentTitle|setContentText|setSubText|setTicker|bigText|addAction))\("""
        )
        val ARGUMENT = Regex("""\b(contentDescription|label|title|subtitle|placeholder|text|toastMessage)\s*=(?!=)""")
        // Also the names of calls in log lines, as "onSearch()".
        val ANIMATION_LABEL = Regex("""[a-z]+[A-Za-z0-9_]*(\(\))?""")
        val CALLEE = Regex("""[\w>?]\s*$""")
        val KEYWORD = Regex("""\b(if|when|while|else|return|in|Text)\s*$""")
        val CONTINUED = Regex("""([=+(,{:]|\belse|&&|\|\||->)$""")
        val CONTINUATION = Regex("""^(else\b|\?:|\.|\?\.|\+|&&|\|\|)""")
    }
}
