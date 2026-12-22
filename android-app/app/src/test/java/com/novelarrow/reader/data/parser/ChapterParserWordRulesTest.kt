package com.novelarrow.reader.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.novelarrow.reader.data.model.PronunciationRule
import com.novelarrow.reader.data.model.PronunciationScopeType
import com.novelarrow.reader.data.model.SkipWord

/** Pronunciation rules and skip words. */
class ChapterParserWordRulesTest {

    @Test
    fun testPronunciationRules_exactMatchVsSubstring() {
        val rules = listOf(
            com.novelarrow.reader.data.model.PronunciationRule(from = "lead", to = "led", exactMatch = true),
            com.novelarrow.reader.data.model.PronunciationRule(from = "Xiao", to = "Shao", exactMatch = false)
        )

        // Exact match should match whole word 'lead', but not 'leader'
        val text1 = "He will lead the leader."
        val spoken1 = ChapterParser.applyRulesAndSkips(text1, rules, emptyList())
        assertEquals("He will led the leader.", spoken1)

        // Substring match should match 'Xiao' everywhere
        val text2 = "Xiaofeng said hello."
        val spoken2 = ChapterParser.applyRulesAndSkips(text2, rules, emptyList())
        assertEquals("Shaofeng said hello.", spoken2)
    }

    @Test
    fun testSkipWords_exactMatchVsSubstring() {
        val skips = listOf(
            com.novelarrow.reader.data.model.SkipWord(text = "damn", exactMatch = true),
            com.novelarrow.reader.data.model.SkipWord(text = "bad", exactMatch = false)
        )

        // Exact match skips 'damn' but keeps words containing it
        val text1 = "That damn fool was goddamned."
        val spoken1 = ChapterParser.applyRulesAndSkips(text1, emptyList(), skips)
        assertEquals("That fool was goddamned.", spoken1)

        // Substring match strips 'bad' everywhere (with ignoreSymbols = false, punctuation is preserved)
        val text2 = "The badge is bad."
        val spoken2 = ChapterParser.applyRulesAndSkips(text2, emptyList(), skips, skipWordsIgnoreSymbols = false)
        assertEquals("The ge is .", spoken2)
    }

    @Test
    fun testSkipWords_ignoreSymbolsToggle() {
        val skips = listOf(
            com.novelarrow.reader.data.model.SkipWord(text = "bad", exactMatch = false),
            com.novelarrow.reader.data.model.SkipWord(text = "note", exactMatch = true)
        )

        val text1 = "The badge is bad."
        // With ignoreSymbols = true (default), punctuation attached to the skipped word is also removed
        val spokenWithSymbolsIgnored = ChapterParser.applyRulesAndSkips(text1, emptyList(), skips, skipWordsIgnoreSymbols = true)
        assertEquals("The ge is", spokenWithSymbolsIgnored)

        // With ignoreSymbols = false, punctuation is preserved
        val spokenWithSymbolsPreserved = ChapterParser.applyRulesAndSkips(text1, emptyList(), skips, skipWordsIgnoreSymbols = false)
        assertEquals("The ge is .", spokenWithSymbolsPreserved)

        // Exact match with enclosing symbols e.g. [note]
        val text2 = "Hello [note] world"
        val spokenNoteIgnored = ChapterParser.applyRulesAndSkips(text2, emptyList(), skips, skipWordsIgnoreSymbols = true)
        assertEquals("Hello world", spokenNoteIgnored)
    }

    @Test
    fun testSkipWordsAndPronunciationDisabledToggle() {
        val rules = listOf(com.novelarrow.reader.data.model.PronunciationRule("foo", "bar", false))
        val skips = listOf(com.novelarrow.reader.data.model.SkipWord("baz", false))

        val paragraphs = ChapterParser.parse(
            content = "This foo is baz.",
            fileName = "test.txt",
            pronunciationRules = rules,
            pronunciationRulesEnabled = false,
            skipWords = skips,
            skipWordsEnabled = false
        )

        assertEquals("This foo is baz.", paragraphs[0].spokenText)
    }

    @Test
    fun testDefaultExactMatchIsTrue() {
        val rule = com.novelarrow.reader.data.model.PronunciationRule(from = "apple", to = "orange")
        val skip = com.novelarrow.reader.data.model.SkipWord(text = "banana")
        assertTrue("PronunciationRule exactMatch must default to true", rule.exactMatch)
        assertTrue("SkipWord exactMatch must default to true", skip.exactMatch)
    }

    @Test
    fun testPronunciationRule_activeVsInactiveToggle() {
        val rules = listOf(
            PronunciationRule(
                from = "Qi",
                to = "Chee",
                exactMatch = true,
                enabled = true,
                scopeType = PronunciationScopeType.GLOBAL
            ),
            PronunciationRule(
                from = "Dan",
                to = "Pill",
                exactMatch = true,
                enabled = false,
                scopeType = PronunciationScopeType.GLOBAL
            )
        )

        val text = "Cultivate your Qi and consume the Dan."
        val result = ChapterParser.applyRulesAndSkips(
            text = text,
            pronunciationRules = rules,
            skipWords = emptyList(),
            folderPath = null,
            novelUrl = null
        )
        // Qi -> Chee (active), Dan is NOT replaced (disabled)
        assertEquals("Cultivate your Chee and consume the Dan.", result)
    }

    @Test
    fun testPronunciationRule_folderScopeMatching() {
        val rules = listOf(
            PronunciationRule(
                from = "Dao",
                to = "Way",
                exactMatch = true,
                enabled = true,
                scopeType = PronunciationScopeType.FOLDER,
                scopePattern = "xianxia"
            )
        )

        val text = "The Dao is eternal."

        // 1. Matches folder path
        val matchedResult = ChapterParser.applyRulesAndSkips(
            text = text,
            pronunciationRules = rules,
            skipWords = emptyList(),
            folderPath = "/storage/emulated/0/Novels/xianxia/chapter1.txt",
            novelUrl = null
        )
        assertEquals("The Way is eternal.", matchedResult)

        // 2. Outside folder path
        val unmatchedResult = ChapterParser.applyRulesAndSkips(
            text = text,
            pronunciationRules = rules,
            skipWords = emptyList(),
            folderPath = "/storage/emulated/0/Novels/scifi/chapter1.txt",
            novelUrl = null
        )
        assertEquals("The Dao is eternal.", unmatchedResult)
    }

    @Test
    fun testPronunciationRule_urlPatternScopeMatching() {
        val rules = listOf(
            PronunciationRule(
                from = "Sect",
                to = "Clan",
                exactMatch = true,
                enabled = true,
                scopeType = PronunciationScopeType.URL_PATTERN,
                scopePattern = "*wuxiaworld.com*"
            )
        )

        val text = "Welcome to the Spirit Sect."

        // 1. URL matches pattern
        val matchedResult = ChapterParser.applyRulesAndSkips(
            text = text,
            pronunciationRules = rules,
            skipWords = emptyList(),
            folderPath = null,
            novelUrl = "https://www.wuxiaworld.com/novel/spirit-realm/chapter-1"
        )
        assertEquals("Welcome to the Spirit Clan.", matchedResult)

        // 2. URL does not match pattern
        val unmatchedResult = ChapterParser.applyRulesAndSkips(
            text = text,
            pronunciationRules = rules,
            skipWords = emptyList(),
            folderPath = null,
            novelUrl = "https://www.royalroad.com/fiction/1234/chapter-1"
        )
        assertEquals("Welcome to the Spirit Sect.", unmatchedResult)
    }

    @Test
    fun testSkipWord_activeVsInactiveToggle() {
        val skips = listOf(
            SkipWord(
                text = "spoiler",
                exactMatch = true,
                enabled = true
            ),
            SkipWord(
                text = "warning",
                exactMatch = true,
                enabled = false
            )
        )

        val text = "This is a spoiler and a warning here."
        val result = ChapterParser.applyRulesAndSkips(
            text = text,
            pronunciationRules = emptyList(),
            skipWords = skips
        )
        // "spoiler" is removed, "warning" remains because enabled = false
        assertEquals("This is a and a warning here.", result)
    }
}
