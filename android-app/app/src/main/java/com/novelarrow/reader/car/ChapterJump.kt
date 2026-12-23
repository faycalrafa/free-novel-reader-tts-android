package com.novelarrow.reader.car

/** Chapters [first] to [last], counted from 0, offered as one jump button. */
data class ChapterRange(val first: Int, val last: Int) {
    val size: Int get() = last - first + 1
}

/** Splits a long list step by step, so that any chapter is a few taps away. */
object ChapterJump {
    const val PARTS = 7

    /** Up to [PARTS] equal parts of [range]; empty when it is short enough to pick from the list. */
    fun split(range: ChapterRange): List<ChapterRange> {
        if (range.size <= PARTS) return emptyList()
        val step = (range.size + PARTS - 1) / PARTS
        return (range.first..range.last step step).map { ChapterRange(it, minOf(it + step - 1, range.last)) }
    }
}
