package com.novelarrow.reader.playback

import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.ContentSelectorRule
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.model.Paragraph
import com.novelarrow.reader.data.model.PronunciationRule
import com.novelarrow.reader.data.model.ReaderSettings
import com.novelarrow.reader.data.model.RuleImpact
import com.novelarrow.reader.data.model.SkipRule
import com.novelarrow.reader.data.model.SkipWord
import com.novelarrow.reader.data.parser.ChapterParser
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import java.io.File

/** A chapter split the way every player and reader path shows it, so paragraph indexes always match. */
internal data class ParsedChapter(
    val chapterId: String,
    val paragraphs: List<Paragraph>,
    val ruleImpacts: List<RuleImpact>
)

/** Every setting that changes how a chapter is parsed. */
internal data class ParseKey(
    val contentSelector: String,
    val contentSelectorEnabled: Boolean,
    val contentSelectors: List<ContentSelectorRule>,
    val ignoredSelectors: List<String>,
    val headerSkipString: String,
    val headerSkipEnabled: Boolean,
    val headerSkipRules: List<SkipRule>,
    val footerSkipString: String,
    val footerSkipEnabled: Boolean,
    val footerSkipRules: List<SkipRule>,
    val skipWords: List<SkipWord>,
    val skipWordsEnabled: Boolean,
    val skipWordsIgnoreSymbols: Boolean,
    val pronunciationRules: List<PronunciationRule>,
    val pronunciationRulesEnabled: Boolean
) {
    constructor(settings: ReaderSettings) : this(
        contentSelector = settings.contentSelector,
        contentSelectorEnabled = settings.contentSelectorEnabled,
        contentSelectors = settings.contentSelectors,
        ignoredSelectors = settings.ignoredSelectors,
        headerSkipString = settings.headerSkipString,
        headerSkipEnabled = settings.headerSkipEnabled,
        headerSkipRules = settings.headerSkipRules,
        footerSkipString = settings.footerSkipString,
        footerSkipEnabled = settings.footerSkipEnabled,
        footerSkipRules = settings.footerSkipRules,
        skipWords = settings.skipWords,
        skipWordsEnabled = settings.skipWordsEnabled,
        skipWordsIgnoreSymbols = settings.skipWordsIgnoreSymbols,
        pronunciationRules = settings.pronunciationRules,
        pronunciationRulesEnabled = settings.pronunciationRulesEnabled
    )
}

/**
 * Parses chapters for the player, the session restorer and the reader screen, and keeps the last few,
 * so a chapter is parsed once no matter who asks first.
 */
internal object ChapterPreloader {

    private const val TAG = "ChapterPreloader"
    private const val MAX_CHAPTERS = 3

    private class Entry(
        val fileUri: String,
        val key: ParseKey,
        val fileStamp: Pair<Long, Long>,
        val parsed: Deferred<ParsedChapter>
    )

    // Loads outlive the caller: a cancelled reader load must not cancel the one the player joined.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val entries = LinkedHashMap<String, Entry>(8, 0.75f, true)

    /** Grows with every [invalidate], so holders of a parsed chapter can tell that it may be outdated. */
    @Volatile
    var editCount: Int = 0
        private set

    /** Returns [chapter] parsed with [settings], joining a running load. Throws when it cannot be read. */
    suspend fun getOrLoad(
        repository: LibraryRepository,
        settings: ReaderSettings,
        chapter: Chapter,
        knownNovel: Novel? = null
    ): ParsedChapter = withContext(Dispatchers.IO) {
        val key = ParseKey(settings)
        val stamp = fileStamp(chapter)
        val entry = synchronized(entries) {
            entries[chapter.id]
                ?.takeIf { it.fileUri == chapter.fileUri && it.key == key && it.fileStamp == stamp }
                ?: Entry(chapter.fileUri, key, stamp, startLoad(repository, settings, chapter, knownNovel)).also {
                    entries[chapter.id] = it
                    while (entries.size > MAX_CHAPTERS) entries.remove(entries.keys.first())
                }
        }
        entry.parsed.await()
    }

    /** Forgets [chapterId] after its file was edited. */
    fun invalidate(chapterId: String) {
        synchronized(entries) {
            entries.remove(chapterId)
            editCount++
        }
    }

    private fun startLoad(
        repository: LibraryRepository,
        settings: ReaderSettings,
        chapter: Chapter,
        knownNovel: Novel?
    ): Deferred<ParsedChapter> = scope.async {
        try {
            val parsed = load(repository, settings, chapter, knownNovel)
            // An empty file may still be being written, so it is read again next time.
            if (parsed.paragraphs.isEmpty()) forget(chapter.id, coroutineContext[Job])
            parsed
        } catch (e: CancellationException) {
            forget(chapter.id, coroutineContext[Job])
            throw e
        } catch (e: Exception) {
            AppLogger.w(TAG, "Loading chapter ${chapter.title} failed: ${e.message}", e)
            forget(chapter.id, coroutineContext[Job])
            throw e
        }
    }

    private fun forget(chapterId: String, load: Job?) {
        synchronized(entries) {
            if (entries[chapterId]?.parsed === load) entries.remove(chapterId)
        }
    }

    /** Changes when a chapter file is replaced, for example by a new download. Content URIs have none. */
    private fun fileStamp(chapter: Chapter): Pair<Long, Long> {
        val file = File(chapter.fileUri.removePrefix("file://"))
        return file.lastModified() to file.length()
    }

    private suspend fun load(
        repository: LibraryRepository,
        settings: ReaderSettings,
        chapter: Chapter,
        knownNovel: Novel?
    ): ParsedChapter {
        val content = repository.readChapterContent(chapter)
        if (content.isBlank()) return ParsedChapter(chapter.id, emptyList(), emptyList())
        val novel = knownNovel ?: repository.getNovel(chapter.novelId)
        val result = ChapterParser.parseWithDiagnostics(
            content = content,
            fileName = chapter.title,
            contentSelector = settings.contentSelector,
            contentSelectorEnabled = settings.contentSelectorEnabled,
            pronunciationRules = settings.pronunciationRules,
            pronunciationRulesEnabled = settings.pronunciationRulesEnabled,
            skipWords = settings.skipWords,
            skipWordsEnabled = settings.skipWordsEnabled,
            skipWordsIgnoreSymbols = settings.skipWordsIgnoreSymbols,
            headerSkipString = settings.headerSkipString,
            headerSkipEnabled = settings.headerSkipEnabled,
            footerSkipString = settings.footerSkipString,
            footerSkipEnabled = settings.footerSkipEnabled,
            headerSkipRules = settings.headerSkipRules,
            footerSkipRules = settings.footerSkipRules,
            folderPath = chapter.fileUri.ifBlank { novel?.rootTreeUri },
            novelUrl = chapter.webSourceUrl ?: novel?.webUrl,
            contentSelectors = settings.contentSelectors,
            ignoredSelectors = settings.ignoredSelectors
        )
        return ParsedChapter(
            chapterId = chapter.id,
            paragraphs = ChapterParser.mergeShortParagraphs(result.paragraphs, minWordThreshold = 10),
            ruleImpacts = result.ruleImpacts
        )
    }
}
