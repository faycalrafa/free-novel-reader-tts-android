package com.novelarrow.phonon

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class StringsTest {
    private data class Entry(val texts: List<String>, val quantities: Set<String>) {
        val placeholders: Set<String>
            get() = texts.flatMap { text -> PLACEHOLDER.findAll(text).map { it.value } }.toSet()
    }

    private fun load(folder: String): Map<String, Entry> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$folder/strings.xml"))
        val nodes = document.documentElement.childNodes
        return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
            .filter { it.getAttribute("translatable") != "false" }
            .associate { element ->
                val items = element.getElementsByTagName("item")
                val plural = (0 until items.length).map { items.item(it) as Element }
                element.getAttribute("name") to Entry(
                    if (plural.isEmpty()) listOf(element.textContent) else plural.map { it.textContent },
                    plural.map { it.getAttribute("quantity") }.toSet(),
                )
            }
    }

    private val english = load("values")
    private val arabic = load("values-ar")

    @Test
    fun bothLanguagesHaveTheSameKeys() {
        assertEquals(english.keys, arabic.keys)
    }

    @Test
    fun placeholdersMatch() {
        english.forEach { (name, entry) ->
            assertEquals(name, entry.placeholders, arabic.getValue(name).placeholders)
        }
    }

    @Test
    fun arabicPluralsHaveAllSixForms() {
        arabic.filterValues { it.quantities.isNotEmpty() }.forEach { (name, entry) ->
            assertEquals(name, setOf("zero", "one", "two", "few", "many", "other"), entry.quantities)
        }
    }

    @Test
    fun noTextIsWrittenInTheSource() {
        val literal = Regex("""(?:\bText\(\s*|contentDescription = |title = )"((?:[^"\\]|\\.)*)"""")
        val template = Regex("""\$\{[^}]*\}|\$\w+""")
        val sources = File("src/main/java").walk().filter { it.extension == "kt" }.toList()
        val found = sources.flatMap { file ->
            literal.findAll(file.readText())
                .filter { match -> match.groupValues[1].replace(template, "").any { it.isLetter() } }
                .map { "${file.name}: ${it.value}" }
                .toList()
        }
        assertEquals(true, sources.isNotEmpty())
        assertEquals(emptyList<String>(), found)
    }

    private companion object {
        val PLACEHOLDER = Regex("""%(\d+\$)?[sd]""")
    }
}
