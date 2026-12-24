package com.novelarrow.reader.data.importer

/** A bookmark of a PDF. [page] counts from 1 and is null when the bookmark leads nowhere. */
data class OutlineEntry(val title: String, val page: Int?, val children: List<OutlineEntry> = emptyList())

/** Pages count from 1, both ends included. An empty [title] means the pages are the only name. */
data class PageRange(val title: String, val first: Int, val last: Int)

object PdfOutline {

    const val PAGES_PER_CHAPTER = 10

    fun chapterRanges(entries: List<OutlineEntry>, pageCount: Int): List<PageRange> {
        var level = entries
        while (level.size == 1 && level[0].children.isNotEmpty()) level = level[0].children
        val starts = level
            .filter { it.page != null && it.page in 1..pageCount }
            .groupBy { it.page!! }
            .toSortedMap()
            .map { (page, same) -> page to same.map { cleanText(it.title) }.filter { it.isNotEmpty() }.joinToString(" · ") }
        if (starts.size < 2) return fixedRanges(pageCount)
        val before = if (starts[0].first > 1) listOf(PageRange("", 1, starts[0].first - 1)) else emptyList()
        return before + starts.mapIndexed { index, (page, title) ->
            PageRange(title, page, starts.getOrNull(index + 1)?.let { it.first - 1 } ?: pageCount)
        }
    }

    private fun fixedRanges(pageCount: Int): List<PageRange> =
        (1..pageCount step PAGES_PER_CHAPTER).map { PageRange("", it, minOf(it + PAGES_PER_CHAPTER - 1, pageCount)) }
}
