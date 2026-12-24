package com.novelarrow.phonon.studio

private const val SENTENCE_ENDS = ".!?؟۔…。！？"
private const val WIDE_ENDS = "。！？" // no space follows these
private const val CLOSERS = "\"'”’»)]}」』"
private const val COMMAS = "،؛,;"
private val PARAGRAPH_BREAK = Regex("""\n[^\S\n]*\n\s*""")

/** The paragraphs of [text]: what blank lines separate. */
fun paragraphs(text: String): List<String> =
    text.replace("\r\n", "\n").split(PARAGRAPH_BREAK).filter { it.isNotBlank() }

/**
 * [text] in pieces of at most [max] characters, cut after a sentence or a line where possible, else
 * after a comma, else at a space. Only white space is left out.
 */
fun splitForSpeech(text: String, max: Int = 400): List<String> {
    require(max >= 2) { "A piece must hold a surrogate pair" }
    return paragraphs(text).flatMap { cut(it.trim(), max) }
}

private fun cut(text: String, max: Int): List<String> {
    val pieces = mutableListOf<String>()
    var from = 0
    while (text.length - from > max) {
        val end = from + max
        val at = lastCut(text, from, end) { isSentenceEnd(text, it) }
            ?: lastCut(text, from, end) { text[it - 1] in COMMAS }
            ?: lastCut(text, from, end) { text[it].isWhitespace() }
            // One long word: cut it, but not inside a surrogate pair.
            ?: if (Character.isHighSurrogate(text[end - 1])) end - 1 else end
        pieces += text.substring(from, at).trim()
        from = at
        while (from < text.length && text[from].isWhitespace()) from++
    }
    pieces += text.substring(from).trim()
    return pieces.filter { it.isNotEmpty() }
}

/** The last index in (from, end] before which [text] may be cut. */
private inline fun lastCut(text: String, from: Int, end: Int, isCut: (Int) -> Boolean): Int? {
    for (at in end downTo from + 1) if (isCut(at)) return at
    return null
}

private fun isSentenceEnd(text: String, at: Int): Boolean {
    if (text[at] == '\n') return true
    var last = at - 1
    while (last > 0 && text[last] in CLOSERS) last--
    val mark = text[last]
    // "3.14" is not the end of a sentence.
    return mark in WIDE_ENDS && text[at] !in CLOSERS ||
        mark in SENTENCE_ENDS && text[at].isWhitespace()
}
