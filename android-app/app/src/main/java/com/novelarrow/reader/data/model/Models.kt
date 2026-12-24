package com.novelarrow.reader.data.model

import androidx.annotation.StringRes
import com.novelarrow.reader.R
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@Serializable
data class Novel(
    val id: String,
    val title: String,
    val rootTreeUri: String = "",
    val chapterCount: Int = 0,
    val completedCount: Int = 0,
    val currentChapterIndex: Int = 0,
    val lastUpdated: Long = System.currentTimeMillis(),
    val isWebNovel: Boolean = false,
    val webUrl: String? = null,
    val isArchived: Boolean = false,
    val subfolderPath: String? = null,
    val folderDocId: String? = null,
    val isLooseRootFiles: Boolean = false,
    val currentChapterId: String? = null,
    val dirSignature: String = ""
)

@Serializable
data class Chapter(
    val id: String,
    val novelId: String,
    val title: String,
    val fileUri: String,
    val orderIndex: Int,
    val isCompleted: Boolean = false,
    val lastReadParagraphIndex: Int = 0,
    val lastScrollOffset: Int = 0,
    val sizeBytes: Long = 0,
    val webSourceUrl: String? = null
) {
    /** For display only: files are matched and sorted by [title], which can start with the number of the file. */
    val displayTitle: String
        get() = title.replaceFirst(FILE_NUMBER, "").ifBlank { title }
}

private val FILE_NUMBER = Regex("^\\d{4} - ")

fun Chapter.isTextBased(): Boolean {
    val uri = fileUri.lowercase()
    val t = title.lowercase()
    val nonText = listOf(".pdf", ".epub", ".mobi", ".azw", ".cbz", ".cbr", ".zip", ".rar")
    if (nonText.any { uri.endsWith(it) || t.endsWith(it) }) return false
    val textExts = listOf(".html", ".htm", ".xhtml", ".mhtml", ".txt", ".text", ".md", ".markdown", ".xml", ".json", ".csv", ".log", ".rtf")
    return textExts.any { uri.endsWith(it) || t.endsWith(it) } || (!uri.contains(".") && !t.contains("."))
}

fun Chapter.detectEditorLanguage(): String {
    val uri = fileUri.lowercase()
    val t = title.lowercase()
    return when {
        uri.endsWith(".html") || uri.endsWith(".htm") || uri.endsWith(".xhtml") || uri.endsWith(".mhtml") || t.endsWith(".html") || t.endsWith(".htm") -> "html"
        uri.endsWith(".md") || uri.endsWith(".markdown") || t.endsWith(".md") -> "markdown"
        uri.endsWith(".json") || t.endsWith(".json") -> "json"
        uri.endsWith(".xml") || t.endsWith(".xml") -> "xml"
        else -> "plaintext"
    }
}

data class Paragraph(
    val index: Int,
    val rawText: String,
    val spokenText: String,
    val isHeading: Boolean = false,
    val sourceIndices: List<Int> = listOf(index)
)

/** Settings and backups written before v5 may name a theme that no longer exists; it loads as [DARK]. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
enum class ThemeMode {
    @JsonNames("SEPIA")
    DARK,
    LIGHT
}

@Serializable
enum class PronunciationScopeType {
    GLOBAL,
    FOLDER,
    URL_PATTERN
}

@Serializable
data class PronunciationRule(
    val id: String = java.util.UUID.randomUUID().toString(),
    val from: String,
    val to: String,
    val exactMatch: Boolean = true,
    val enabled: Boolean = true,
    val scopeType: PronunciationScopeType = PronunciationScopeType.GLOBAL,
    val scopePattern: String = ""
) {
    constructor(from: String, to: String, exactMatch: Boolean = true) : this(
        id = java.util.UUID.randomUUID().toString(),
        from = from,
        to = to,
        exactMatch = exactMatch,
        enabled = true,
        scopeType = PronunciationScopeType.GLOBAL,
        scopePattern = ""
    )
}

@Serializable
data class SkipWord(
    val id: String = java.util.UUID.randomUUID().toString(),
    val text: String,
    val exactMatch: Boolean = true,
    val enabled: Boolean = true
) {
    constructor(text: String, exactMatch: Boolean = true) : this(
        id = java.util.UUID.randomUUID().toString(),
        text = text,
        exactMatch = exactMatch,
        enabled = true
    )
}

@Serializable
data class SkipRule(
    val id: String = java.util.UUID.randomUUID().toString(),
    val text: String,
    val exactMatch: Boolean = false,
    val enabled: Boolean = true
) {
    constructor(text: String, exactMatch: Boolean = false) : this(
        id = java.util.UUID.randomUUID().toString(),
        text = text,
        exactMatch = exactMatch,
        enabled = true
    )
}

@Serializable
data class ContentSelectorRule(
    val id: String = java.util.UUID.randomUUID().toString(),
    val selector: String,
    val enabled: Boolean = true,
    val scopeType: PronunciationScopeType = PronunciationScopeType.GLOBAL,
    val scopePattern: String = ""
) {
    constructor(selector: String, enabled: Boolean = true) : this(
        id = java.util.UUID.randomUUID().toString(),
        selector = selector,
        enabled = enabled,
        scopeType = PronunciationScopeType.GLOBAL,
        scopePattern = ""
    )
}

@Serializable
data class QuickToolbarSettings(
    val enabled: Boolean = true,
    val showSpeedButton: Boolean = true,
    val showSleepTimerButton: Boolean = true,
    val showPrevChapButton: Boolean = true,
    val showPlayPauseButton: Boolean = true,
    val showNextChapButton: Boolean = true,
    val showSiteNextButton: Boolean = true,
    val showCloseButton: Boolean = true
)

@Serializable
enum class HardwareButtonAction(@param:StringRes val labelRes: Int) {
    NONE(R.string.model_button_none),
    DEFAULT_VOLUME(R.string.model_button_default_volume),
    PLAY_PAUSE(R.string.model_button_play_pause),
    NEXT_PARAGRAPH(R.string.model_button_next_paragraph),
    PREV_PARAGRAPH(R.string.model_button_previous_paragraph),
    NEXT_CHAPTER(R.string.model_button_next_chapter),
    PREV_CHAPTER(R.string.model_button_previous_chapter),
    INCREASE_SPEED(R.string.model_button_faster),
    DECREASE_SPEED(R.string.model_button_slower),
    SKIP_FORWARD_5(R.string.model_button_forward_5),
    SKIP_BACKWARD_5(R.string.model_button_back_5)
}

@Serializable
enum class HardwareButtonScreenCondition(@param:StringRes val labelRes: Int) {
    ALWAYS(R.string.model_condition_always),
    SCREEN_OFF_ONLY(R.string.model_condition_screen_off),
    SCREEN_ON_ONLY(R.string.model_condition_screen_on)
}

@Serializable
data class HardwareButtonSettings(
    val enabled: Boolean = false,
    val screenCondition: HardwareButtonScreenCondition = HardwareButtonScreenCondition.ALWAYS,
    val hapticFeedback: Boolean = true,
    // Volume Up (+)
    val volUpSinglePress: HardwareButtonAction = HardwareButtonAction.DEFAULT_VOLUME,
    val volUpDoublePress: HardwareButtonAction = HardwareButtonAction.NEXT_PARAGRAPH,
    val volUpLongPress: HardwareButtonAction = HardwareButtonAction.NEXT_CHAPTER,
    // Volume Down (-)
    val volDownSinglePress: HardwareButtonAction = HardwareButtonAction.DEFAULT_VOLUME,
    val volDownDoublePress: HardwareButtonAction = HardwareButtonAction.PREV_PARAGRAPH,
    val volDownLongPress: HardwareButtonAction = HardwareButtonAction.PREV_CHAPTER
)

@Serializable
enum class MediaCardAnimationTheme(@param:StringRes val labelRes: Int) {
    RAIN_THUNDER(R.string.model_scene_rain),
    SNOWFALL(R.string.model_scene_snow),
    FIREFLIES(R.string.model_scene_fireflies),
    STARLIGHT(R.string.model_scene_starlight),
    EMBERS(R.string.model_scene_embers),
    NONE(R.string.model_scene_none)
}

@Serializable
data class ReaderSettings(
    val theme: ThemeMode = ThemeMode.DARK,
    val fontSizeSp: Float = 16f,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val selectedVoiceName: String? = null,
    val favoriteVoiceEnglish: String? = null,
    val favoriteVoiceArabic: String? = null,
    val favoriteVoiceFrench: String? = null,
    val selectedEngineType: String = "ANDROID_SYSTEM",
    val selectedTtsEnginePackage: String? = null,
    val autoNextChapter: Boolean = true,
    val autoScroll: Boolean = true,
    val rememberProgress: Boolean = true,
    val loopCount: Int = 10,
    val countdownDelayMs: Long = 1000L,
    val autoNextOnScrollBottom: Boolean = false,
    val contentSelector: String = "",
    val contentSelectorEnabled: Boolean = true,
    val contentSelectors: List<ContentSelectorRule> = emptyList(),
    val headerSkipString: String = "",
    val headerSkipEnabled: Boolean = true,
    val footerSkipString: String = "",
    val footerSkipEnabled: Boolean = true,
    val headerSkipRules: List<SkipRule> = emptyList(),
    val footerSkipRules: List<SkipRule> = emptyList(),
    val skipWords: List<SkipWord> = emptyList(),
    val skipWordsEnabled: Boolean = true,
    val skipWordsIgnoreSymbols: Boolean = true,
    val pronunciationRules: List<PronunciationRule> = emptyList(),
    val pronunciationRulesEnabled: Boolean = true,
    val sleepTimerMinutes: Int = 0,
    val quickToolbarSettings: QuickToolbarSettings = QuickToolbarSettings(),
    val hardwareButtonSettings: HardwareButtonSettings = HardwareButtonSettings(),
    val ignoredSelectors: List<String> = emptyList(),
    val soundCuesEnabled: Boolean = true,
    val mediaCardAnimationTheme: MediaCardAnimationTheme = MediaCardAnimationTheme.RAIN_THUNDER,
    val readerAmbientEnabled: Boolean = true,
    /** Reading size on a car screen, on a page that is always 520 units high. */
    val carTextSizeSp: Float = 24f
)

@Serializable
enum class RuleType(@param:StringRes val labelRes: Int) {
    SKIP_WORD(R.string.model_rule_skip_word),
    HEADER_SKIP(R.string.model_rule_header_skip),
    FOOTER_SKIP(R.string.model_rule_footer_skip),
    PRONUNCIATION(R.string.model_rule_pronunciation),
    CONTENT_SELECTOR(R.string.model_rule_content_selector),
    CONTENT_CONTAINER(R.string.model_rule_content_container),
    IGNORED_SELECTOR(R.string.model_rule_ignored_element)
}

@Serializable
data class RuleImpact(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val ruleType: RuleType,
    val charsFiltered: Int,
    val enabled: Boolean = true,
    val details: String = ""
)

@Serializable
data class NextChapterSelectorRule(
    val id: String = java.util.UUID.randomUUID().toString(),
    val selector: String,
    val enabled: Boolean = true,
    val domain: String = "", // empty = global
    val name: String = ""
)

@Serializable
data class BrowserNavbarShortcut(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val selector: String,
    val iconName: String = "Mouse", // Preset: Mouse, Next, Star, Play, Link, Bookmark, Code
    val domain: String = "", // empty = global
    val enabled: Boolean = true
)

@Serializable
data class CustomToolbarButton(
    val id: String,
    val title: String,
    val icon: String = "Extension",
    val badge: String = "",
    val scriptId: String = ""
)

@Serializable
data class BrowserHistoryEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val tabId: String = "",
    val url: String,
    val title: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class BrowserTab(
    val id: String = java.util.UUID.randomUUID().toString(),
    val url: String = "https://www.google.com",
    val title: String = "Google",
    val preventRedirects: Boolean = true,
    val lastDownloadTitle: String? = null,
    val lastDownloadChapter: String? = null
)

@Serializable
data class WebBrowserSettings(
    val lastUrl: String = "https://www.google.com",
    val tabs: List<BrowserTab> = listOf(BrowserTab()),
    val currentTabId: String = "",
    val defaultPreventRedirects: Boolean = true,
    val nextSelector: String = "button[title*=\"Next Chapter\"], a[title*=\"Next Chapter\"], button[title=\"Next chapter\"], a[title=\"Next chapter\"], #next_chap, .next-chap, .next-chapter, .btn-next, a.next",
    val nextChapterRules: List<NextChapterSelectorRule> = listOf(
        NextChapterSelectorRule(
            selector = "button[title*=\"Next Chapter\"], a[title*=\"Next Chapter\"], button[title=\"Next chapter\"], a[title=\"Next chapter\"], #next_chap, .next-chap, .next-chapter, .btn-next, a.next",
            name = "Default Next Buttons"
        )
    ),
    val contentSelector: String = "",
    val contentSelectors: List<ContentSelectorRule> = emptyList(),
    val countdownDelayMs: Long = 1000L,
    val loopCount: Int = 100,
    val autoClickOnScroll: Boolean = false,
    val autoNextOnFinishedPage: Boolean = true,
    val autoReadNextChapter: Boolean = true,
    val ttsAutoStart: Boolean = false,
    val ttsVoice: String? = null,
    val ttsRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val ttsAutoScroll: Boolean = true,
    val ttsSynthByParagraph: Boolean = true,
    val sleepTimerMinutes: Int = 0,
    val ignoredSelectors: List<String> = listOf(
        "nav", "footer", "header", "aside", "button", "a",
        "[role=\"navigation\"]", ".ads", ".ad", ".advertisement",
        "script", "style", "noscript", "iframe",
        "form", "input", "textarea", "select",
        "#custom-floating-bar", "#na-root", "#na-floating-next",
        "#na-player-bar", "#na-modal-backdrop-el",
        ".comments", "#comments", ".sidebar", "#sidebar"
    ),
    val skipWords: List<SkipWord> = emptyList(),
    val skipWordsEnabled: Boolean = true,
    val skipWordsIgnoreSymbols: Boolean = true,
    val pronunciationRules: List<PronunciationRule> = emptyList(),
    val pronunciationRulesEnabled: Boolean = true,
    val headerSkipRules: List<SkipRule> = emptyList(),
    val headerSkipEnabled: Boolean = true,
    val footerSkipRules: List<SkipRule> = emptyList(),
    val footerSkipEnabled: Boolean = true,
    val navbarShortcuts: List<BrowserNavbarShortcut> = emptyList(),
    val toolbarButtonOrder: List<String> = emptyList()
)
