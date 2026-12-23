# BookReader TTS — Android Architecture Guidelines

Contracts that hold for every feature. How each feature works is in [`icm/docs/features/CONTEXT.md`](../features/CONTEXT.md). Exact versions, commands, keystore details, and version sources live in [`icm/_rules/11-stack-adapters.md`](../../_rules/11-stack-adapters.md).

## 1. Core Principles

1. **Single Source of Truth (SSOT)**: Each state domain has one owner. Never duplicate state across multiple ViewModels or Services.
2. **Unidirectional Data Flow (UDF)**: ViewModels emit immutable `StateFlow<UiState>`; user actions flow up as intents; one-off side effects use buffered `Channel` / `Flow`.
3. **Zero Context Leaks**: Never retain `Context`, `Activity`, `View`, or `WebView` references inside ViewModels, singletons, or long-lived coroutines.
4. **Thread Isolation**: All file I/O, JSON parsing, DOM extraction, and Room queries MUST run on `Dispatchers.IO`. Keep the Main thread strictly for UI rendering and event dispatch.
5. **Near Logging & Zero Silent Bugs**: Log errors, warnings, and key transitions immediately at the callsite with `AppLogger` (`com.novelarrow.reader.util.AppLogger`). Empty `catch` blocks are strictly forbidden.
6. **500-Line File Cap**: Never write, create, or expand source files past 500 lines. Decouple into focused delegates/helpers. `DefaultUserscriptTemplates.kt` and `WebScriptInjector.kt` declare a `cap-exception` for embedded JS.

## 2. Audio Subsystem (`com.novelarrow.reader.playback`)

- **Single Entry Point**: All audio commands (`play()`, `pause()`, `seekToParagraph()`, `nextParagraph()`, `nextChapter()`, speed, sleep timer) MUST go through `AudioPlaybackCoordinator`.
- **No Direct TTS in ViewModels/UI**: `ReaderViewModel` and `BrowserViewModel` must never instantiate or call `TtsManager`; observe `AudioPlaybackCoordinator.playbackProgressState`.
- **Lean Foreground Service**: `NovelAudioPlaybackService` hosts the Media3 session, notification, and `ExoPlayer`. It delegates playback logic to `AudioPlaybackCoordinator` and must initialize the coordinator on cold start (critical for Android Auto).
- **Audio Focus & Loudspeaker Protection**: Immediately pause on `AUDIO_BECOMING_NOISY` (unplugged headphones) or permanent audio focus loss. Preserve `USAGE_MEDIA` + `CONTENT_TYPE_SPEECH` audio attributes.
- **TtsManager Chunking & Safe Locales**: Split text over 3,500 characters at sentence ends, honoring quotes and CJK punctuation. Handle missing voices/locales cleanly.
- **Sessions and Epochs**: Anything that replaces the player's session calls `beginSession()`; anything that empties the speech queue starts a new epoch first. Late loads and callbacks are recognised by these and dropped.
- **One Parse per Chapter**: Player and reader load chapters through `ChapterPreloader`, so paragraph indexes always match. Call `invalidate` after editing a chapter file.

## 3. Browser Engine & Userscripts (`browser.engine` & `data.userscript`)

- **No Raw JS in UI/ViewModels**: All JavaScript templates live in `WebScriptInjector.kt` and `WebContentExtractor.kt`.
- **Safe JS Bridge**: `BrowserBridge` `@JavascriptInterface` methods must stay lightweight, debounce high-frequency events (300–500ms), and post callbacks to `Handler(Looper.getMainLooper())` or a coroutine.
- **Userscript Isolation**: Parse headers via `UserscriptMetadataParser`. Wrap scripts in isolated IIFEs with `try-catch`. Route Greasemonkey polyfills (`GM_notification`, etc.) through `BrowserBridge`.

## 4. Data Persistence & Concurrency (`data.db`, `data.repository`)

- **Mutex Synchronization**: Guard repository state mutations with Kotlin `Mutex` (`withLock`), but never hold `dbMutex` across slow recursive disk/SAF directory scans or multi-root backup writes.
- **Cache Coherency**: Update in-memory caches immediately on modification so subsequent reads never see stale data during async writes.
- **Atomic File Writes**: Write critical JSON files (`novel_settings_v1.json`, `novel_browser_settings_v1.json`, `novel_shared_tts_settings_v1.json`, history DBs) via `androidx.core.util.AtomicFile`.
- **Room Best Practices**: Prefer targeted DAO updates and single-novel diffed upserts over wiping/re-inserting entire tables. Provide real `Migration` objects instead of destructive wipes when bumping schema versions.
- **Scoped Storage Compliance**: Prioritize app-specific storage (`context.filesDir` / `getExternalFilesDir()`). Handle revoked SAF permissions gracefully with `AppLogger.w`.

## 5. UI & Jetpack Compose (`com.novelarrow.reader.ui`)

- **WebView Teardown**: Always dispose WebViews cleanly inside `DisposableEffect` (`stopLoading()`, `loadUrl("about:blank")`, `destroy()`, null reference).
- **Decoupled Commands**: Pass one-off WebView commands from `BrowserViewModel` via `Channel<BrowserAction>` exposed as `Flow<BrowserAction>`.
- **Lazy List Performance**: Provide stable `key` and `contentType` on `LazyColumn` `items(...)` for large lists (700+ chapters). Avoid running infinite animations when a drawer/sheet is closed.
- **Unified Settings UI**: Reuse `UnifiedAudioSettingsDialog` for shared Reader/Browser audio settings.

- **Theme**: Two themes, Dark (default) and Light. Take colours from the scheme, `LocalAppTokens` and the helpers in `theme/AppTokens.kt`; no fixed colours in screens, one-pixel borders instead of shadows.
- **Code Text**: Use `CodeEditorDialog` (`ui/common/code/`) wherever code is shown or edited.

## 6. Ambient Scenes (`com.novelarrow.reader.ambient`)

- **Pure Drawing**: A scene is a function of elapsed seconds, size and `AmbientStyle` on an `android.graphics.Canvas`. It must not import Compose, playback or repositories. Its only model is `MediaCardAnimationTheme`.
- **Drivers Outside**: Clocks and frame loops belong to `CardAnimationController` (card) and `ui/ambient/` (Compose). Both respect battery saver; the Compose side also respects "Remove animations".
- **Readable Text**: Contrast is tested on rendered frames. Keep it that way for new scenes.

## 7. Logging & Error Capture (`com.novelarrow.reader.util.AppLogger`)

- Always log rich context (novel ID/title, chapter index/id, file path/URL, exception stack trace).
- Expected/non-fatal errors: log at `AppLogger.w(TAG, ..., e)` and execute a safe fallback.
- User-disrupting errors: log at `AppLogger.e(TAG, ..., e)` and surface via `AppErrorBus` or UI toast/state.
- Wrap background coroutines with explicit `try/catch` or `CoroutineExceptionHandler`.

## 8. Versioning, Release & Git Workflow

- Always run `git pull origin main` before starting work.
- On runtime code changes, increment `versionCode` by +1 and update SemVer synchronously across all 3 version sources listed in [`icm/_rules/11-stack-adapters.md`](../../_rules/11-stack-adapters.md).
- Keep BOTH `debug` and `release` signed with `android-app/app/keystore/release.keystore`.
- The release build is shrunk (R8, resources too). Add a keep rule with a one-line reason to `android-app/app/proguard-rules.pro` for code reached only by name, and test the feature on the release build.
- Verify `cd android-app && ./gradlew testDebugUnitTest` exits `0` before pushing.
