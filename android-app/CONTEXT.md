# Android App — context

One job: BookReader TTS Android application (Kotlin, Jetpack Compose M3, Room SQLite, Media3, Native Android TTS, Userscript WebView).

The speech engine app is a separate module with its own contract, [`phonon/CONTEXT.md`](phonon/CONTEXT.md).

## Public interfaces

- `MainActivity` — `AppScreen` navigation host, `ON_RESUME` lifecycle hook, share and "Open with" intents for text, links and book files, hardware volume key dispatch.
- `AudioPlaybackCoordinator` — the only owner of playback; every screen, notification, tile and car control calls it.
- `NovelAudioPlaybackService` — Media3 `MediaLibraryService`: media session, playback notification with the drawn paragraph card, Android Auto browse tree, `ExoPlayer` (`handleAudioFocus = false`).
- `QuickToolbarForegroundService` — second notification with quick controls.
- `BookReaderCarAppService` — car screen for AutoDroid (`car/`): Compose pages on the host's surface; see `icm/docs/features/car-reader-and-browser.md`.
- `BookReaderTileService` — Quick Settings tile to resume reading.
- `AudioExportService` — Foreground `dataSync` service for WAV/MP3 export, novel fusion, and zipping.
- `BrowserBridge` — `@JavascriptInterface` functions that web pages and userscripts can call.

## Packages

| Package | Holds |
|---|---|
| `data` | Models, Room, repositories, parsing, book import, downloads, export, backup, updates |
| `ambient` | Animated scenes, drawn on a plain `Canvas`; used by `playback` and `ui` |
| `playback` | Speech, media session, notifications, Android Auto |
| `browser.engine` | All injected JavaScript and the page bridge |
| `theme`, `ui` | Colours and shapes; ViewModels, delegates and Compose screens |
| `util` | Logging, permissions, interface language, text direction |

## Data and state

- Room SQLite (`bookreader_room.db`, WAL mode, schema v2 with `MIGRATION_1_2` adding `novels.dirSignature`): `novels`, `chapters`, `app_meta` (`AppDatabase`, `NovelDao`, `ChapterDao`, `AppMetaDao`).
- `LibraryStateManager` (`dbMutex`, lazy `novelsCache` + per-novel `chaptersCache`, `libraryUpdateEvents` `SharedFlow` including lightweight `ProgressUpdated`).
- `BackgroundPersistenceQueue` (debounced off-lock `.progress.json` and compact library backup writes), `DirectoryFingerprint` (multi-root delta directory scanner with mutex-coalesced scans skipping unchanged novels on `ON_RESUME`), and `FileIdentityDeduplicator` (inode/case-insensitive path root dedup).
- `SettingsRepository` (`AtomicFile` JSON files + `StateFlow` shared by all instances: `novel_settings_v1.json`, `novel_browser_settings_v1.json`, `novel_shared_tts_settings_v1.json`).
- `UserscriptRepository` (`userscripts_db_v1.json` + `.user.js` scripts), `BrowserHistoryRepository`, `DownloadHistoryRepository`.
- `FolderProgressSync` (`.progress.json` cross-device sync) and `BackupRestoreManager` (`.novelreader_library.json`, `.novelreader_folders.json`, `.novelreader_preferences.json`).

## Invariants and gotchas

- The release build is shrunk by R8. Code reached only by name needs a keep rule with a reason in `app/proguard-rules.pro`; check features on the release build.
- Single audio SSOT: all playback commands go through `AudioPlaybackCoordinator`; never instantiate `TtsManager` in ViewModels or UI.
- Zero Context leaks: ViewModels must not hold `Activity`, `View`, or `WebView`; send one-off WebView commands via `Channel<BrowserAction>`.
- Thread isolation: all file I/O, JSON parsing, DOM extraction, and Room access must run on `Dispatchers.IO`; never block the Main thread.
- Near logging: use `AppLogger` (`com.novelarrow.reader.util.AppLogger`) at every failure site; zero empty `catch` blocks. Errors and fatal crashes persist 48h across restarts via `PersistentErrorLogStore` (`error_crash_logs_48h.jsonl`); live non-error logs stay 60m.
- Interface texts live in `res/values/` and `res/values-ar/`. Every new text goes to both languages; `UiTextTest` checks it.
- Signing integrity: both `debug` and `release` buildTypes MUST sign with `android-app/app/keystore/release.keystore` (alias `novelarrow`).
- No raw multi-line JavaScript strings in ViewModels or Composables; keep JS in `WebScriptInjector` / `WebContentExtractor`.

## Applies

- [`icm/_rules/00-invariants.md`](../icm/_rules/00-invariants.md) — workspace invariants and archive triage
- [`icm/_rules/06-observability-and-errors.md`](../icm/_rules/06-observability-and-errors.md) — near logging and error capture
- [`icm/_rules/07-file-size-and-boundaries.md`](../icm/_rules/07-file-size-and-boundaries.md) — 500-line cap and layer boundaries
- [`icm/_rules/08-git-and-release.md`](../icm/_rules/08-git-and-release.md) — version bump and git finish rules
- [`icm/_rules/11-stack-adapters.md`](../icm/_rules/11-stack-adapters.md) — exact versions, commands, signing, and delivery facts

## Deep docs

- [`icm/docs/features/CONTEXT.md`](../icm/docs/features/CONTEXT.md) — one page per feature: how it works, key files, invariants, tests, how to extend
- [`icm/docs/architecture/android-guidelines.md`](../icm/docs/architecture/android-guidelines.md) — subsystem contracts, TTS, Browser, Storage, Compose, and signing rules
- [`icm/docs/audits/2026-12-21-performance-and-android-auto-audit.md`](../icm/docs/audits/2026-12-21-performance-and-android-auto-audit.md) — performance bottlenecks and Android Auto gap audit
