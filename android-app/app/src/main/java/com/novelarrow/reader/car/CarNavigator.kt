package com.novelarrow.reader.car

import androidx.compose.runtime.mutableStateListOf

sealed interface CarPage {
    /** The chapter, web text or audio file the player holds. */
    data object Reader : CarPage
    data object Menu : CarPage
    data object Library : CarPage
    data class Chapters(val novelId: String, val title: String) : CarPage
    data object Audio : CarPage
    data object Tabs : CarPage
    data object Web : CarPage
}

/** Pages opened on the car screen, the shown one last. The reader is always at the bottom. */
class CarNavigator {
    private val stack = mutableStateListOf<CarPage>(CarPage.Reader)

    val current: CarPage get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun open(page: CarPage) {
        if (page == CarPage.Reader) return showReader()
        // A page is open once: going to it again returns to it.
        val at = stack.indexOf(page)
        if (at >= 0) stack.removeRange(at + 1, stack.size) else stack.add(page)
    }

    fun showReader() = stack.removeRange(1, stack.size)

    fun back(): Boolean {
        if (!canGoBack) return false
        stack.removeAt(stack.lastIndex)
        return true
    }
}
