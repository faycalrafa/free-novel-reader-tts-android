package com.novelarrow.reader.data.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Empirical challenger test suite for Milestone 4:
 * Validates DomContentVerifier under adversarial conditions: empty content, transitions and duplicates.
 */
class Milestone4Challenger1Test {

    // =========================================================================
    // SECTION 1: Empty Paragraph Lists, Null/Empty Strings, Whitespace-Only Content
    // =========================================================================

    @Test
    fun testEmptyParagraphListCreatesEmptySample() {
        val sample = DomContentVerifier.createSample(emptyList())
        assertEquals("", sample)
    }

    @Test
    fun testWhitespaceOnlyParagraphListHandling() {
        // Single whitespace-only paragraph should trim to empty string
        val singleBlank = DomContentVerifier.createSample(listOf("   \t  \n "))
        assertEquals("", singleBlank)

        // Multiple paragraphs with only whitespace
        val multipleBlanks = DomContentVerifier.createSample(listOf("   ", "   ", "   "))
        // Note: joinToString separator is ", ", so joining whitespace items yields commas
        // Verify that verifier handles this without exceptions
        assertTrue(multipleBlanks.isNotBlank())
    }

    @Test
    fun testWhitespaceOnlyHeadingAndSampleHandling() {
        val whitespaceHeading = "   \n\t  "
        val whitespaceSample = "   \r\n  "
        val priorHeading = "Chapter 1"
        val priorSample = "Some novel text"

        // When incoming content is completely whitespace, it must NOT transition
        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = whitespaceHeading,
            currentSample = whitespaceSample,
            lastHeading = priorHeading,
            lastSample = priorSample
        )
        assertFalse("Whitespace-only content must not report transition", transitioned)

        // Whitespace-only content must NOT be considered duplicate of real content
        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = whitespaceHeading,
            currentSample = whitespaceSample,
            lastHeading = priorHeading,
            lastSample = priorSample
        )
        assertFalse("Whitespace-only content must not match real content as duplicate", isDuplicate)
    }

    @Test
    fun testEmptyDomDoesNotTriggerTransitionWhenPriorSignaturesExist() {
        val priorHeading = "Chapter 4"
        val priorSample = "Paragraph one, Paragraph two, Paragraph three"

        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = "",
            currentParagraphs = emptyList(),
            lastHeading = priorHeading,
            lastSample = priorSample
        )
        assertFalse("Empty DOM during page load must not trigger transition", transitioned)

        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = "",
            currentParagraphs = emptyList(),
            lastHeading = priorHeading,
            lastSample = priorSample
        )
        assertFalse("Empty DOM during page load must not be treated as duplicate content", isDuplicate)
    }

    @Test
    fun testInitialLoadWithEmptyDomReportsNoTransition() {
        // Both last and current signatures are empty
        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = "",
            currentParagraphs = emptyList(),
            lastHeading = "",
            lastSample = ""
        )
        assertFalse("Initial load with empty DOM must report no transition", transitioned)

        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = "",
            currentParagraphs = emptyList(),
            lastHeading = "",
            lastSample = ""
        )
        assertFalse("Initial load with empty DOM must report no duplicate", isDuplicate)
    }

    @Test
    fun testInitialLoadWithValidContentReportsTransition() {
        // First chapter ever extracted (no previous signatures)
        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = "Chapter 1: The Awakening",
            currentParagraphs = listOf("He woke up in a strange room.", "The walls were cold stone."),
            lastHeading = "",
            lastSample = ""
        )
        assertTrue("First chapter with content must transition from uninitialized state", transitioned)

        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = "Chapter 1: The Awakening",
            currentParagraphs = listOf("He woke up in a strange room.", "The walls were cold stone."),
            lastHeading = "",
            lastSample = ""
        )
        assertFalse("First chapter must never be flagged as duplicate", isDuplicate)
    }

    // =========================================================================
    // SECTION 2: Identical Headings with Different Paragraphs (Transition Detected)
    // =========================================================================

    @Test
    fun testIdenticalHeadingWithCompletelyDifferentParagraphs() {
        val genericHeading = "Chapter Title"
        val lastParas = listOf("Alpha paragraph", "Beta paragraph", "Gamma paragraph")
        val newParas = listOf("Delta paragraph", "Epsilon paragraph", "Zeta paragraph")

        val lastSample = DomContentVerifier.createSample(lastParas)

        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = genericHeading,
            currentParagraphs = newParas,
            lastHeading = genericHeading,
            lastSample = lastSample
        )
        assertTrue("Identical heading with different paragraphs must detect transition", transitioned)

        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = genericHeading,
            currentParagraphs = newParas,
            lastHeading = genericHeading,
            lastSample = lastSample
        )
        assertFalse("Identical heading with different paragraphs must not be duplicate", isDuplicate)
    }

    @Test
    fun testIdenticalHeadingWithOnlyOneParagraphDifferentInSample() {
        val heading = "Web Novel Reading Mode"
        val lastParas = listOf("Line 1 identical", "Line 2 identical", "Line 3 OLD")
        val newParas = listOf("Line 1 identical", "Line 2 identical", "Line 3 NEW")

        val lastSample = DomContentVerifier.createSample(lastParas)

        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = heading,
            currentParagraphs = newParas,
            lastHeading = heading,
            lastSample = lastSample
        )
        assertTrue("Difference in 3rd paragraph of sample must detect transition", transitioned)

        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = heading,
            currentParagraphs = newParas,
            lastHeading = heading,
            lastSample = lastSample
        )
        assertFalse("Difference in 3rd paragraph must not be duplicate", isDuplicate)
    }

    @Test
    fun testGenericAggregatorHeadingWithDynamicChapterBody() {
        // Novel aggregator displaying static site title as heading
        val siteHeading = "LightNovelWorld - Free Online Novel"
        val ch1Paras = listOf("Chapter 101 began with a storm.", "Lightning tore across the sky.", "The ship rocked violently.")
        val ch2Paras = listOf("Chapter 102 dawned peaceful.", "The wreckage washed ashore.", "Survivors searched for shelter.")

        val ch1Sample = DomContentVerifier.createSample(ch1Paras)

        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = siteHeading,
            currentParagraphs = ch2Paras,
            lastHeading = siteHeading,
            lastSample = ch1Sample
        )
        assertTrue("Static aggregator title must still allow transition via body paragraphs", transitioned)
    }

    // =========================================================================
    // SECTION 3: Different Headings with Identical Paragraphs (Transition Detected)
    // =========================================================================

    @Test
    fun testDifferentHeadingWithIdenticalParagraphs() {
        val lastHeading = "Volume 1 Chapter 1"
        val newHeading = "Volume 1 Chapter 2"
        val paras = listOf("Common intro banner text.", "Welcome readers.", "Please support the author.")

        val lastSample = DomContentVerifier.createSample(paras)

        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = newHeading,
            currentParagraphs = paras,
            lastHeading = lastHeading,
            lastSample = lastSample
        )
        assertTrue("Different heading with identical paragraphs must detect transition", transitioned)

        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = newHeading,
            currentParagraphs = paras,
            lastHeading = lastHeading,
            lastSample = lastSample
        )
        assertFalse("Different heading with identical paragraphs must not be duplicate", isDuplicate)
    }

    @Test
    fun testSinglePageAppHeadingUpdatePriorToBodyRender() {
        val oldHeading = "Chapter 25: The Battle"
        val updatedHeading = "Chapter 26: The Aftermath"
        val staleParas = listOf("The swords clashed in the courtyard.", "Sparks flew in all directions.", "The champion stood firm.")

        val oldSample = DomContentVerifier.createSample(staleParas)

        // When SPA updates H1 before fetching chapter body
        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = updatedHeading,
            currentSample = oldSample,
            lastHeading = oldHeading,
            lastSample = oldSample
        )
        assertTrue("Transition must be detected as soon as heading changes", transitioned)

        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = updatedHeading,
            currentSample = oldSample,
            lastHeading = oldHeading,
            lastSample = oldSample
        )
        assertFalse("Updated heading prevents marking content as duplicate", isDuplicate)
    }

    // =========================================================================
    // SECTION 4: Identical Headings and Identical Paragraphs (Duplicate Detected, No Transition)
    // =========================================================================

    @Test
    fun testIdenticalHeadingAndIdenticalParagraphsDetectsDuplicateAndNoTransition() {
        val heading = "Chapter 50: Golden Core"
        val paras = listOf(
            "He sat cross-legged in the cave.",
            "Spiritual qi swirled around his dantian.",
            "The breakthrough was imminent."
        )
        val sample = DomContentVerifier.createSample(paras)

        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = heading,
            currentParagraphs = paras,
            lastHeading = heading,
            lastSample = sample
        )
        assertFalse("Identical heading and paragraphs must NOT report transition", transitioned)

        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = heading,
            currentParagraphs = paras,
            lastHeading = heading,
            lastSample = sample
        )
        assertTrue("Identical heading and paragraphs MUST report duplicate", isDuplicate)
    }

    @Test
    fun testDuplicateDetectedWhenBodyHasExtraParagraphsBeyondSampleWindow() {
        val heading = "Chapter 7: The Cave"
        val lastParas = listOf("Para 1", "Para 2", "Para 3")
        val lastSample = DomContentVerifier.createSample(lastParas)

        // Stale DOM re-extracted with more paragraphs below fold
        val currentParas = listOf("Para 1", "Para 2", "Para 3", "Para 4", "Para 5", "Para 6")

        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = heading,
            currentParagraphs = currentParas,
            lastHeading = heading,
            lastSample = lastSample
        )
        assertTrue("Extra paragraphs beyond first 3 sample paragraphs must still identify duplicate", isDuplicate)

        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = heading,
            currentParagraphs = currentParas,
            lastHeading = heading,
            lastSample = lastSample
        )
        assertFalse("Stale DOM with extra trailing paragraphs must not transition", transitioned)
    }

    @Test
    fun testDuplicateDetectedWithLeadingAndTrailingWhitespaceVariations() {
        val lastHeading = "Chapter 12: Secrets"
        val lastSample = "A secret was whispered in the shadows."

        val currentHeading = "   Chapter 12: Secrets \t\n"
        val currentSample = " \n A secret was whispered in the shadows.  "

        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = currentHeading,
            currentSample = currentSample,
            lastHeading = lastHeading,
            lastSample = lastSample
        )
        assertTrue("Whitespace differences around heading and sample must still match as duplicate", isDuplicate)
    }

    @Test
    fun testDuplicateDetectedWhenOnlyHeadingPresentAndSampleEmpty() {
        val heading = "Chapter 99: Interlude"

        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = heading,
            currentSample = "",
            lastHeading = heading,
            lastSample = ""
        )
        assertTrue("Matching heading with empty body samples must be recognized as duplicate", isDuplicate)

        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = heading,
            currentSample = "",
            lastHeading = heading,
            lastSample = ""
        )
        assertFalse("Matching heading with empty body samples must not report transition", transitioned)
    }

    @Test
    fun testDuplicateDetectedWhenOnlySamplePresentAndHeadingEmpty() {
        val bodySample = "A lonely traveler approached the tavern."

        val isDuplicate = DomContentVerifier.isDuplicateContent(
            currentHeading = "",
            currentSample = bodySample,
            lastHeading = "",
            lastSample = bodySample
        )
        assertTrue("Matching body sample with empty headings must be recognized as duplicate", isDuplicate)

        val transitioned = DomContentVerifier.hasContentTransitioned(
            currentHeading = "",
            currentSample = bodySample,
            lastHeading = "",
            lastSample = bodySample
        )
        assertFalse("Matching body sample with empty headings must not report transition", transitioned)
    }
}
