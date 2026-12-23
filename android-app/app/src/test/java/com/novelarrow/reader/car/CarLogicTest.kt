package com.novelarrow.reader.car

import com.novelarrow.reader.car.ui.shortChapterTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarLogicTest {

    @Test
    fun followingStopsOnScrollAndResumesOnlyWhilePlaying() {
        var now = 0L
        val follow = FollowController { now }
        assertTrue(follow.isFollowing)
        follow.onScrolledByHand()
        now = 60_000
        follow.check(isPlaying = false)
        assertFalse("paused pages stay where they are", follow.isFollowing)
        now += FollowController.RESUME_AFTER_MS - 1
        follow.check(isPlaying = true)
        assertFalse(follow.isFollowing)
        now += 1
        follow.check(isPlaying = true)
        assertTrue(follow.isFollowing)
        follow.onScrolledByHand()
        follow.follow()
        assertTrue(follow.isFollowing)
    }

    @Test
    fun anyChapterIsAtMostFourTapsAway() {
        for (count in listOf(1, 7, 8, 99, 100, 1763, 2400)) {
            for (chapter in listOf(0, count / 3, count / 2, count - 1)) {
                var range = ChapterRange(0, count - 1)
                var taps = 1 // the chapter itself
                while (ChapterJump.split(range).isNotEmpty()) {
                    val parts = ChapterJump.split(range)
                    assertTrue(parts.size <= ChapterJump.PARTS)
                    assertEquals(range.first, parts.first().first)
                    assertEquals(range.last, parts.last().last)
                    range = parts.single { chapter in it.first..it.last }
                    taps++
                }
                assertTrue("$count chapters, chapter $chapter: $taps taps", taps <= 4)
            }
        }
    }

    @Test
    fun chapterTitleLosesTheNovelNameButNeverAllOfIt() {
        assertEquals("Chapter 0468", shortChapterTitle("SUPER GENE", "Super Gene - Chapter 0468"))
        assertEquals("Chapter 3", shortChapterTitle("Other", "Chapter 3"))
        assertEquals("Super Gene", shortChapterTitle("Super Gene", "Super Gene"))
    }

    @Test
    fun backGoesUpOnePageAndThenLeaves() {
        val navigator = CarNavigator()
        assertFalse(navigator.back())
        navigator.open(CarPage.Menu)
        navigator.open(CarPage.Library)
        navigator.open(CarPage.Menu)
        assertEquals("an open page is returned to, not opened twice", CarPage.Menu, navigator.current)
        assertTrue(navigator.back())
        assertEquals(CarPage.Reader, navigator.current)
        navigator.open(CarPage.Tabs)
        navigator.open(CarPage.Web)
        navigator.showReader()
        assertFalse(navigator.canGoBack)
    }
}
