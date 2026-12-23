package com.novelarrow.reader.car

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether the page moves with the voice. Scrolling by hand stops it; it goes on when the user asks, or by
 * itself after [RESUME_AFTER_MS] without a touch while the voice reads.
 */
class FollowController(private val now: () -> Long) {
    var isFollowing by mutableStateOf(true)
        private set
    private var lastTouchAt = 0L

    fun onScrolledByHand() {
        lastTouchAt = now()
        isFollowing = false
    }

    fun follow() {
        isFollowing = true
    }

    /** Call now and then. While paused the page stays where the user left it. */
    fun check(isPlaying: Boolean) {
        if (isFollowing) return
        if (!isPlaying) lastTouchAt = now() else if (now() - lastTouchAt >= RESUME_AFTER_MS) follow()
    }

    companion object {
        const val RESUME_AFTER_MS = 15_000L
    }
}
