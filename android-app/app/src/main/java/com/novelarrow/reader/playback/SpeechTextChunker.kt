package com.novelarrow.reader.playback

/** Cuts text that is longer than an engine takes in one go. */
internal object SpeechTextChunker {

    private val PUNCT_BREAK_REGEX = Regex("""[.!?。！？\n]\s*["'”’」』）］｝»\)\}\]]*\s*""")

    /**
     * Splits long text into chunks that do not exceed the TTS engine max input length.
     */
    fun split(text: String, maxChunkSize: Int): List<String> {
        if (text.length <= maxChunkSize) return listOf(text)
        val chunks = mutableListOf<String>()
        var remaining = text
        while (remaining.isNotEmpty()) {
            if (remaining.length <= maxChunkSize) {
                chunks.add(remaining)
                break
            }
            var breakIdx = -1
            val candidate = remaining.substring(0, maxChunkSize)
            val punctMatch = PUNCT_BREAK_REGEX.findAll(candidate).lastOrNull()
            if (punctMatch != null && punctMatch.range.last > maxChunkSize / 3) {
                breakIdx = punctMatch.range.last + 1
            } else {
                val lastSpace = candidate.lastIndexOf(' ')
                if (lastSpace > maxChunkSize / 3) {
                    breakIdx = lastSpace + 1
                }
            }
            if (breakIdx <= 0) {
                breakIdx = maxChunkSize
            }
            val chunk = remaining.substring(0, breakIdx).trim()
            if (chunk.isNotEmpty()) chunks.add(chunk)
            remaining = remaining.substring(breakIdx).trim()
        }
        return chunks.ifEmpty { listOf(text) }
    }
}
