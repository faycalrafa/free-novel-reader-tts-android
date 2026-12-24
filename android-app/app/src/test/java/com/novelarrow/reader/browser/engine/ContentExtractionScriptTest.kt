package com.novelarrow.reader.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The scripts need a page with layout to run; this checks the generated text. */
class ContentExtractionScriptTest {

    private val script = WebContentExtractor.buildContentExtractionScript(".mine", listOf(".note"))
    private val rawHtmlScript = WebContentExtractor.buildRawHtmlExtractionScript(".mine")

    private fun assertInOrder(text: String, vararg parts: String) {
        val positions = parts.map { part ->
            text.indexOf(part).also { assertTrue("Missing: $part", it >= 0) }
        }
        assertEquals(positions.sorted(), positions)
    }

    @Test
    fun userSelectorsComeBeforeBuiltInCandidatesAndTheWholePage() {
        assertTrue(script.contains("""var candidateSelectors = [".mine"];"""))
        assertInOrder(
            script,
            "tryContainers(candidateSelectors, 0",
            "'#chapter-content', '#content'",
            "], 2, function(paras)",
            "if (!res) {",
            "container = document.body;\n                        ignoredStats = {};"
        )
    }

    @Test
    fun hiddenContainersArePassedOver() {
        for (text in listOf(script, rawHtmlScript)) {
            assertTrue(text.contains("el.getClientRects().length !== 0"))
            assertTrue(text.contains("cs.display === 'none' || cs.visibility === 'hidden'"))
            assertTrue(text.contains(".slice(0, 10).filter(hasVisibleBox)"))
        }
        assertTrue(script.contains("visibleMatches(selectors[s])"))
        assertInOrder(rawHtmlScript, "visibleMatches(sel)[0]", "visibleMatches(candidates[i])", "document.documentElement.outerHTML")
    }

    @Test
    fun arabicNavigationLinesAreDropped() {
        val pattern = Regex("""var navRegex = /(.+)/i;""").find(script)!!.groupValues[1]
        val navRegex = Regex(pattern, RegexOption.IGNORE_CASE)
        listOf("التالي", "السابقة", "الفصل التالي", "الصفحة السابقة", "الفهرس", "Next Chapter").forEach {
            assertTrue(it, navRegex.containsMatchIn(it))
        }
        listOf("في اليوم التالي خرج الرجل", "الفصل الأول", "الفهرس العام للكتاب").forEach {
            assertFalse(it, navRegex.containsMatchIn(it))
        }
    }

    @Test
    fun arabicPageLinksComeBeforeTheEnglishTextSearch() {
        assertInOrder(script, "a[rel=\"next\"]", "'الصفحة التالية'", "txt === 'next chapter'")

        val next = WebScriptInjector.buildNextChapterScript("")
        assertInOrder(next, "function getNextEl", "a[rel=\"next\"]", "hasLabel(labelled[n], nextLabels) && isCandidateValidNext", "txt === 'next chapter'")
        assertTrue(next.contains("'الفصل التالي'"))

        val previous = WebScriptInjector.buildPrevChapterScript()
        assertInOrder(previous, "a[rel=\"prev\"]", "'الصفحة السابقة'", "txt === 'prev chapter'")
    }
}
