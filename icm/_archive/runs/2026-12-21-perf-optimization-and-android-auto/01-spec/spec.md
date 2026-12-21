# Specification — Performance Optimization (700+ Chapter Libraries) & Android Auto Support

- Status: auto-approved 2026-12-21 (auto-proceed)
- Run slug: `perf-optimization-and-android-auto`
- Audit reference: [`icm/docs/audits/2026-12-21-performance-and-android-auto-audit.md`](../../../docs/audits/2026-12-21-performance-and-android-auto-audit.md)

## Goal

Eliminate multi-second stalls on warm resume and cold start when the library holds multiple novels with 700+ chapters each (modeled at 10 novels × 700–1,000 chapters) without losing any existing feature, and add full Android Auto media browsing, playback, voice search, auto-resumption, and Now Playing controls on top of the existing Media3 `1.5.1` service.

## Requirements

1. **R1 — Room schema v2 & non-destructive migration**: Add `dirSignature: String` column to `novels` (`NovelEntity` & domain `Novel`) with a real `Migration(1, 2)` (`ALTER TABLE novels ADD COLUMN dirSignature TEXT NOT NULL DEFAULT ''`), targeted single-novel DAO queries/upserts, single-row chapter updates, and `app_meta` reads without loading all chapters.
2. **R2 — Lazy per-novel cache & zero lock starvation**: Replace eager all-novel `LibraryDatabase` cold loading and global `dbMutex` disk scans with a lazy per-novel in-memory cache (`novelsCache` + `chaptersCache: ConcurrentHashMap<String, List<Chapter>>`). Deduplication runs only at import/scan write time, never on hot `getNovels()` / `getChapters()` reads.
3. **R3 — Debounced off-lock `.progress.json` & backup writes**: Move `.progress.json` serialization and `BackupRestoreManager.saveLibraryBackup()` out of `dbMutex` into a single-flight debounced background writer using compact JSON (no pretty-print overhead on hot path).
4. **R4 — O(1) directory-fingerprint delta scanning & calm `ON_RESUME`**: Compute a deterministic folder signature (`childCount|latestModified|totalNameHash`) for local novel directories so unchanged novels are skipped during refresh. Raise `ON_RESUME` cooldown to 30 seconds, remove double UI refresh, and never show a blocking `isLoading` overlay on warm resume or before cached Room novels appear on cold start.
5. **R5 — Offload Main-thread startup I/O**: `SettingsRepository.init` checks local file existence before scanning backup roots. `UserscriptRepository`, `BrowserHistoryRepository`, and `DownloadHistoryRepository` load/sync off the Main thread without blocking first frame composition.
6. **R6 — Smooth 700+ chapter Compose rendering**: Split lightweight `ProgressUpdated` events from structural `LibraryChanged` events so TTS paragraph ticks never trigger full chapter list re-fetches or full-list copies. Add stable `key` and `contentType` to `ReaderChaptersTab` and `ReaderNovelsTab`, use instant `scrollToItem` for far jumps, and pause the chapter heartbeat infinite animation when the drawer is closed.
7. **R7 — Android Auto discovery, binding & cold start**: Add `res/xml/automotive_app_desc.xml` + manifest `<meta-data android:name="com.google.android.gms.car.application" .../>`, add `android.media.browse.MediaBrowserService` and `androidx.media3.session.MediaLibraryService` intent-filter actions, upgrade `NovelAudioPlaybackService` to `MediaLibraryService`, fix `onBind()` so it returns `super.onBind(intent)` for Media3/Auto intents, initialize `AudioPlaybackCoordinator.initialize(applicationContext)` inside `onCreate()`, and configure `ExoPlayer` with `AUDIO_CONTENT_TYPE_SPEECH` and `handleAudioFocus = false`.
8. **R8 — Android Auto browse tree with 100-chapter chunking**: Expose 3 root tabs: `Continue Listening`, `Novels` (pinned Continue item + direct chapters when `<= 100`, or range folders `Chapters 1–100`, `101–200`, ... when `> 100`, with `(page, pageSize)` pagination), and `Audio Studio` (MP3 folders and standalone files).
9. **R9 — Headless playback, voice search, auto-resumption & custom actions**: Add `AudioPlaybackCoordinator.playNovelChapterById(novelId, chapterId, startParagraphIndex?)` for headless playback from Android Auto, implement `onSearch` / `onGetSearchResult`, implement `onPlaybackResumption`, and expose Now Playing custom actions (`-1 ¶`, `+1 ¶`, Speed cycle). Avoid returning `PLAYBACK_TYPE_REMOTE` to external/Auto controllers.
10. **R10 — Zero functionality loss & quality gates**: All existing features (auto-discovery, `.progress.json` cross-device sync, backup restore, SAF imports, deduplication, drag-reorder, Audio Studio playback, hardware volume shortcuts on device) remain intact. New/edited source files stay `<= 500` lines, use `AppLogger` near logging with zero empty catches, and pass `./gradlew testDebugUnitTest`.

## Edge cases

- **Room v1 → v2 migration**: Existing user libraries on `version = 1` must migrate cleanly to `version = 2` with `dirSignature = ''` and zero lost novels/chapters/progress (verified by Robolectric/unit test).
- **External files added while backgrounded**: New chapters copied into a linked folder modify `childCount` or `latestModified`, changing `dirSignature` and triggering a single-novel delta sync.
- **Revoked SAF tree permissions**: Catch `SecurityException`, log via `AppLogger.w`, preserve existing Room records.
- **Android Auto cold start (app killed)**: Starting `NovelAudioPlaybackService` without `MainActivity` must initialize `AudioPlaybackCoordinator`, repositories, and `TtsManager` cleanly.
- **Google Maps / navigation audio focus ducking**: Keep `setWillPauseWhenDucked(true)` and `CONTENT_TYPE_SPEECH` in `TelephonyAudioInterruptionCoordinator` so TTS pauses cleanly during turn-by-turn prompts and auto-resumes after.
- **Empty library / empty Audio Studio on Android Auto**: Return empty media item lists gracefully (no crashes or null returns).
- **Hardware volume button setting enabled**: Phone volume button overrides continue working in-app while Android Auto receives local playback volume behavior (`PLAYBACK_TYPE_LOCAL`).
- **Large 700–1,000 chapter novel in Auto**: Chunked ranges of 100 chapters prevent distraction-limit truncation and binder payload bloat.

## Out of scope

- Refactoring unrelated pre-existing >500-line legacy `.kt` files not touched by this plan.
- Cloud/remote account sync.
- Car App Library (`androidx.car.app`) screen/map templates (Android Auto media uses Media3 `MediaLibraryService`).
- Changing the release keystore or CI workflow structure beyond the required version bump.

## Acceptance

- `cd android-app && ./gradlew testDebugUnitTest` exits `0` with all new and existing unit tests passing.
- `cd android-app && ./gradlew assembleDebug` exits `0` and produces a signed APK containing `automotive_app_desc.xml` and `MediaLibraryService`.
- `python3 -I icm/_tools/links.py`, `python3 -I icm/_tools/check_caps.py --skip assets --skip source`, and `python3 -I icm/_tools/check_icm.py` exit `0` with no new cap violations.
- Version bump (`4.6.1` → `4.7.0`, `versionCode` `59` → `60`) applied synchronously across all 3 canonical files only upon final explicit approval.
