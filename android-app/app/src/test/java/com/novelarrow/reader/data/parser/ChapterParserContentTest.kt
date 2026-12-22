package com.novelarrow.reader.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.novelarrow.reader.data.model.PronunciationRule
import com.novelarrow.reader.data.model.PronunciationScopeType
import com.novelarrow.reader.data.model.SkipWord
import com.novelarrow.reader.data.model.Paragraph
import com.novelarrow.reader.data.model.WebBrowserSettings

/** Content selectors, rule diagnostics, merging of short paragraphs and navigation filtering. */
class ChapterParserContentTest {

    @Test
    fun testMultipleContentSelectors_evaluatesInPriorityOrder() {
        val html = """
            <!DOCTYPE html>
            <html>
            <body>
                <div class="priority-low">
                    <p>Low priority chapter content that should only be picked if high priority fails.</p>
                    <p>Second paragraph in low priority block with plenty of characters to pass length threshold.</p>
                </div>
                <div class="priority-high">
                    <p>High priority main chapter content parsed correctly from the primary selector.</p>
                    <p>Second paragraph in primary content block with sufficient text length.</p>
                </div>
            </body>
            </html>
        """.trimIndent()

        val rules = listOf(
            com.novelarrow.reader.data.model.ContentSelectorRule(
                selector = ".priority-high",
                enabled = true
            ),
            com.novelarrow.reader.data.model.ContentSelectorRule(
                selector = ".priority-low",
                enabled = true
            )
        )

        val paragraphs = ChapterParser.parse(
            content = html,
            fileName = "chap1.html",
            contentSelectors = rules
        )

        val texts = paragraphs.map { it.rawText }
        assertTrue(texts.any { it.contains("High priority main chapter content") })
        assertFalse(texts.any { it.contains("Low priority chapter content") })
    }

    @Test
    fun testMultipleContentSelectors_respectsFolderAndSiteScope() {
        val html = """
            <!DOCTYPE html>
            <html>
            <body>
                <div class="site-specific">
                    <p>This content belongs specifically to royalroad.com novel chapters.</p>
                    <p>Additional paragraph providing enough content to be valid text block.</p>
                </div>
                <div class="generic-fallback">
                    <p>This is generic fallback text when site specific rule does not match.</p>
                    <p>Second fallback paragraph ensuring sufficient length.</p>
                </div>
            </body>
            </html>
        """.trimIndent()

        val rules = listOf(
            com.novelarrow.reader.data.model.ContentSelectorRule(
                selector = ".site-specific",
                enabled = true,
                scopeType = PronunciationScopeType.URL_PATTERN,
                scopePattern = "royalroad.com"
            ),
            com.novelarrow.reader.data.model.ContentSelectorRule(
                selector = ".generic-fallback",
                enabled = true,
                scopeType = PronunciationScopeType.GLOBAL
            )
        )

        // Case 1: URL matches royalroad.com -> should pick .site-specific
        val matchedParas = ChapterParser.parse(
            content = html,
            fileName = "chap1.html",
            novelUrl = "https://www.royalroad.com/fiction/123/chapter/1",
            contentSelectors = rules
        )
        assertTrue(matchedParas.map { it.rawText }.any { it.contains("royalroad.com") })

        // Case 2: URL does NOT match royalroad.com -> should fallback to .generic-fallback
        val unmatchedParas = ChapterParser.parse(
            content = html,
            fileName = "chap1.html",
            novelUrl = "https://www.wuxiaworld.com/novel/123/chapter/1",
            contentSelectors = rules
        )
        assertTrue(unmatchedParas.map { it.rawText }.any { it.contains("generic fallback text") })
        assertFalse(unmatchedParas.map { it.rawText }.any { it.contains("royalroad.com") })
    }

    @Test
    fun testParseWithDiagnostics_tracksRuleImpactsAndCharsFiltered() {
        val html = """
            <!DOCTYPE html>
            <html>
            <body>
                <p>Preamble: Unwanted site greeting before header.</p>
                <p>Header: Introduction and title line.</p>
                <p class="ad-banner">Advertisement: Click here to buy coins!</p>
                <p>The MC fought against the demon king bravely.</p>
                <p>This chapter was sponsored by our sponsor.</p>
                <p>Footer: End of chapter 1 notes.</p>
            </body>
            </html>
        """.trimIndent()

        val skipWords = listOf(
            SkipWord(id = "sw1", text = "sponsor", enabled = true)
        )
        val pronRules = listOf(
            PronunciationRule(id = "pr1", from = "MC", to = "Main Character", enabled = true)
        )
        val ignoredSelectors = listOf(".ad-banner")
        val headerRules = listOf(com.novelarrow.reader.data.model.SkipRule(text = "Header:"))
        val footerRules = listOf(com.novelarrow.reader.data.model.SkipRule(text = "Footer:"))

        val result = ChapterParser.parseWithDiagnostics(
            content = html,
            fileName = "chap1.html",
            skipWords = skipWords,
            pronunciationRules = pronRules,
            ignoredSelectors = ignoredSelectors,
            headerSkipRules = headerRules,
            footerSkipRules = footerRules
        )

        // Preamble should be stripped by header skip rule
        assertFalse(result.paragraphs.any { it.rawText.contains("Preamble:") })
        // Ad banner was stripped at DOM level
        assertFalse(result.paragraphs.any { it.rawText.contains("Advertisement") })
        // Check footer stripped
        assertFalse(result.paragraphs.any { it.rawText.contains("Footer:") })

        // Check diagnostics
        val impacts = result.ruleImpacts
        assertTrue(impacts.isNotEmpty())

        val skipImpact = impacts.firstOrNull { it.ruleType == com.novelarrow.reader.data.model.RuleType.SKIP_WORD }
        org.junit.Assert.assertNotNull(skipImpact)
        assertTrue(skipImpact!!.charsFiltered > 0)

        val pronImpact = impacts.firstOrNull { it.ruleType == com.novelarrow.reader.data.model.RuleType.PRONUNCIATION }
        org.junit.Assert.assertNotNull(pronImpact)

        val headerImpact = impacts.firstOrNull { it.ruleType == com.novelarrow.reader.data.model.RuleType.HEADER_SKIP }
        org.junit.Assert.assertNotNull(headerImpact)
        assertTrue(headerImpact!!.charsFiltered > 0)
    }

    @Test
    fun testParseWebParagraphsWithDiagnostics_detectsFilteredText() {
        val rawParas = listOf(
            "This is sponsored chapter content from patron.",
            "Please support our sponsor today."
        )
        val skipWords = listOf(
            SkipWord(id = "sw1", text = "sponsor", enabled = true)
        )

        val result = ChapterParser.parseWebParagraphsWithDiagnostics(
            rawParagraphs = rawParas,
            currentUrl = "https://example.com/novel/1",
            skipWords = skipWords,
            pronunciationRules = emptyList()
        )

        val skipImpact = result.ruleImpacts.firstOrNull { it.ruleType == com.novelarrow.reader.data.model.RuleType.SKIP_WORD }
        org.junit.Assert.assertNotNull(skipImpact)
        assertTrue(skipImpact!!.charsFiltered > 0)
    }

    @Test
    fun testMergeShortParagraphs_mergesParagraphsUnderThreshold() {
        val paras = listOf(
            Paragraph(index = 0, rawText = "He sighed.", spokenText = "He sighed."),
            Paragraph(index = 1, rawText = "Then he walked towards the door and opened it quietly.", spokenText = "Then he walked towards the door and opened it quietly."),
            Paragraph(index = 2, rawText = "To be continued.", spokenText = "To be continued.")
        )

        val merged = ChapterParser.mergeShortParagraphs(paras, minWordThreshold = 10)
        // Paragraph 0 (2 words) merges into Paragraph 1 (10 words) -> 12 words.
        // Paragraph 2 (3 words) at the end merges into the preceding combined paragraph.
        assertEquals(1, merged.size)
        assertTrue(merged[0].spokenText.contains("He sighed."))
        assertTrue(merged[0].spokenText.contains("opened it quietly."))
        assertTrue(merged[0].spokenText.contains("To be continued."))
        assertEquals(0, merged[0].index)
        assertEquals(listOf(0, 1, 2), merged[0].sourceIndices)
    }

    @Test
    fun testMergeShortParagraphs_preservesSourceIndicesWhenSeparate() {
        val paras = listOf(
            Paragraph(index = 0, rawText = "This is a sufficiently long first paragraph containing more than ten words for sure.", spokenText = "This is a sufficiently long first paragraph containing more than ten words for sure."),
            Paragraph(index = 1, rawText = "This is another completely separate long second paragraph that also contains plenty of words.", spokenText = "This is another completely separate long second paragraph that also contains plenty of words.")
        )

        val merged = ChapterParser.mergeShortParagraphs(paras, minWordThreshold = 10)
        assertEquals(2, merged.size)
        assertEquals(listOf(0), merged[0].sourceIndices)
        assertEquals(listOf(1), merged[1].sourceIndices)
    }

    @Test
    fun testMergeShortParagraphs_keepsLongParagraphsSeparate() {
        val paras = listOf(
            Paragraph(index = 0, rawText = "This is a sufficiently long first paragraph containing more than ten words for sure.", spokenText = "This is a sufficiently long first paragraph containing more than ten words for sure."),
            Paragraph(index = 1, rawText = "This is another completely separate long second paragraph that also contains plenty of words.", spokenText = "This is another completely separate long second paragraph that also contains plenty of words.")
        )

        val merged = ChapterParser.mergeShortParagraphs(paras, minWordThreshold = 10)
        assertEquals(2, merged.size)
        assertEquals(0, merged[0].index)
        assertEquals(1, merged[1].index)
    }

    @Test
    fun testMergeShortParagraphs_preservesLineBreaksAndSourceIndicesForDialoguePairs() {
        // Simulates the exact user scenario:
        // Paragraph 12 (<= 10 words) merges into Paragraph 13 (> 10 words)
        // Paragraph 14 (<= 10 words) merges into Paragraph 15 (> 10 words)
        val paras = listOf(
            Paragraph(
                index = 12,
                rawText = "Long Chen's gaze sharpened. \"You mean...?\"",
                spokenText = "Long Chen's gaze sharpened. \"You mean...?\"",
                sourceIndices = listOf(12)
            ),
            Paragraph(
                index = 13,
                rawText = "\"Whether it is the devil race's experts or the disciples of the violet blood race, when they die, over ninety percent of their power returns to heaven and earth.\"",
                spokenText = "\"Whether it is the devil race's experts or the disciples of the violet blood race, when they die, over ninety percent of their power returns to heaven and earth.\"",
                sourceIndices = listOf(13)
            ),
            Paragraph(
                index = 14,
                rawText = "Long Chen sucked in a breath.",
                spokenText = "Long Chen sucked in a breath.",
                sourceIndices = listOf(14)
            ),
            Paragraph(
                index = 15,
                rawText = "\"Battles like this are playing out across the nine heavens and ten lands. Each fallen cultivator has their essence reclaimed by heaven and earth.\"",
                spokenText = "\"Battles like this are playing out across the nine heavens and ten lands. Each fallen cultivator has their essence reclaimed by heaven and earth.\"",
                sourceIndices = listOf(15)
            )
        )

        val merged = ChapterParser.mergeShortParagraphs(paras, minWordThreshold = 10)
        assertEquals(2, merged.size)

        // Both constituent paragraphs are combined with \n\n in rawText and spokenText
        assertTrue(merged[0].rawText.contains("Long Chen's gaze sharpened. \"You mean...?\"\n\n\"Whether it is"))
        assertTrue(merged[0].spokenText.contains("Long Chen's gaze sharpened. \"You mean...?\"\n\n\"Whether it is"))
        assertEquals(listOf(12, 13), merged[0].sourceIndices)
        assertEquals(0, merged[0].index)

        assertTrue(merged[1].rawText.contains("Long Chen sucked in a breath.\n\n\"Battles like this"))
        assertTrue(merged[1].spokenText.contains("Long Chen sucked in a breath.\n\n\"Battles like this"))
        assertEquals(listOf(14, 15), merged[1].sourceIndices)
        assertEquals(1, merged[1].index)

        // Verify web DOM click resolution logic
        // Clicking DOM element 12 or 13 should both resolve to merged paragraph index 0
        val resolvedFromDom12 = merged.indexOfFirst { 12 in it.sourceIndices }
        val resolvedFromDom13 = merged.indexOfFirst { 13 in it.sourceIndices }
        assertEquals(0, resolvedFromDom12)
        assertEquals(0, resolvedFromDom13)

        // Clicking DOM element 14 or 15 should both resolve to merged paragraph index 1
        val resolvedFromDom14 = merged.indexOfFirst { 14 in it.sourceIndices }
        val resolvedFromDom15 = merged.indexOfFirst { 15 in it.sourceIndices }
        assertEquals(1, resolvedFromDom14)
        assertEquals(1, resolvedFromDom15)
    }

    @Test
    fun testCssContentSelectorFirst_preservesFirstParagraphWithInlineNavButtons() {
        // Simulates web novel chapters where the first <p> contains inline prev/next buttons
        val html = """
            <!DOCTYPE html>
            <html>
            <body>
                <header class="site-header"><p>Site Header Ad</p></header>
                <div class="outer-nav"><a href="/prev">Prev Chapter</a></div>
                <div class="chapter-content">
                    <p><a href="/ch0">Prev Chapter</a> Once upon a time in a secluded mountain village. <a href="/ch2">Next Chapter</a></p>
                    <p>The morning sun rose slowly over the mist-covered peaks.</p>
                    <p>A solitary traveler walked down the winding stone path.</p>
                </div>
                <div class="site-footer"><p>Copyright 2026</p></div>
            </body>
            </html>
        """.trimIndent()

        val paragraphs = ChapterParser.parse(
            content = html,
            fileName = "chapter1.html",
            contentSelector = ".chapter-content"
        )

        // Must not skip the first paragraph!
        assertTrue(paragraphs.isNotEmpty())
        val firstParagraph = paragraphs[0].rawText
        assertTrue(firstParagraph.contains("Once upon a time in a secluded mountain village."))
        assertFalse(firstParagraph.contains("Prev Chapter"))
        assertFalse(firstParagraph.contains("Next Chapter"))

        val secondParagraph = paragraphs[1].rawText
        assertTrue(secondParagraph.contains("The morning sun rose slowly over the mist-covered peaks."))

        // Ensure header/footer outside content container are not included
        assertFalse(paragraphs.any { it.rawText.contains("Site Header Ad") })
        assertFalse(paragraphs.any { it.rawText.contains("Copyright 2026") })
    }

    @Test
    fun testPureNavParagraph_isExcluded() {
        val html = """
            <div class="content">
                <p><a href="/prev">Prev Chapter</a> | <a href="/next">Next Chapter</a></p>
                <p>Chapter 1 begins here with real story content.</p>
                <p>Second paragraph of the chapter.</p>
            </div>
        """.trimIndent()

        val paragraphs = ChapterParser.parse(
            content = html,
            fileName = "test.html",
            contentSelector = ".content"
        )

        assertEquals(2, paragraphs.size)
        assertTrue(paragraphs[0].rawText.contains("Chapter 1 begins here with real story content."))
        assertTrue(paragraphs[1].rawText.contains("Second paragraph of the chapter."))
    }

    @Test
    fun testDefaultSettings_neverFiltersNaTtsHighlight() {
        val defaultSettings = WebBrowserSettings()
        assertFalse(
            "na-tts-highlight must not be present in default ignored selectors",
            defaultSettings.ignoredSelectors.any { it.contains("na-tts-highlight") }
        )
    }
}
