# Audit Report — Performance (700+ Chapter Libraries) & Android Auto Support

- **Date**: 2026-12-21
- **Repository**: `free-novel-reader-tts-android` (`v4.6.1`, `versionCode = 59`)
- **Scope**: Read-only codebase audit (no application source code modified)
- **Workload modeled**: 10 novels × 700–1,000 chapters = **7,000–10,000 chapter records** (plus linked SAF folders, `.progress.json` files, and backup roots)

## Executive Summary

Even while the app process remains alive in the background, returning to BookReader triggers a multi-second stall because `ON_RESUME` initiates a full recursive filesystem and SAF rescan, holds a single global `dbMutex` across all I/O, reads and rewrites all 7,000–10,000 chapters in Room, rewrites up to 24 backup JSON files, and triggers redundant Compose recompositions. With targeted Room queries, lazy per-novel caching, directory-signature dirty checking, backgrounded startup I/O, and keyed Compose lists, **zero functionality is lost** while expected latency drops to:

- **Warm resume (`ON_RESUME`)**: < 50 ms UI response (delta scan runs silently off-lock only for dirty folders)
- **Cold start to interactive Library/Reader**: < 150 ms (cached Room library renders immediately before background delta check)
- **TTS paragraph tick / drawer scroll**: zero DB mutex blocking, zero full-list copies, zero offscreen infinite animations

For **Android Auto**, the app already has a solid Media3 `1.5.1` foundation (`NovelAudioPlaybackService`, `TelephonyAudioInterruptionCoordinator` with `USAGE_MEDIA` + `CONTENT_TYPE_SPEECH` + pause-on-duck, and `AudioLibraryScanner`), but **7 concrete blockers** prevent Android Auto from discovering, connecting to, browsing, or cold-starting playback.

---

## Part 1 — Performance Audit (6 Root Causes)

### P0-1: `ON_RESUME` Runs Full Recursive Disk + SAF Re-Scan Every 4 Seconds

- **Locations**:
  - `android-app/app/src/main/java/com/novelarrow/reader/MainActivity.kt:153-163` (`Lifecycle.Event.ON_RESUME` → `viewModel.onAppResumed()`)
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt:263-292` (4,000 ms debounce; calls `scanDownloadedWebNovels()` + `refreshAllLinkedFolders()`)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/WebNovelDownloadHandler.kt:213-406`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRefreshScanner.kt:25-222`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/RootDirectoryScanner.kt:28-335`
- **What happens every time the user leaves and returns (>4 s)**:
  1. `scanDownloadedWebNovels()` walks up to **12 candidate roots** from `BackupRestoreManager.getNovelReaderRoots()` (`BackupRestoreManager.kt:71-116`), lists subdirectories, recursively stats all 7,000–10,000 files, reads/decodes every `.progress.json`, deduplicates, natural-sorts, and writes Room unconditionally when any novel is discovered.
  2. `refreshAllLinkedFolders()` immediately walks all distinct `rootTreeUri` roots via `RootDirectoryScanner.scanRootDirectoryInternal()` — re-scanning, re-reading `.progress.json`, re-deduplicating, re-sorting, and rewriting Room a **second time** in the same resume cycle.
  3. `LibraryRefreshScanner` emits `LibraryUpdateEvent.LibraryRefreshed`, causing `ReaderViewModel.observeLibraryUpdates()` (`lines 208-261`) to call `getNovels()`, `getArchivedNovels()`, and `refreshCurrentNovelState()`, while `onAppResumed()` **also** updates `_uiState` and calls `refreshCurrentNovelState()` directly (double UI refresh).
- **Complexity**: O(N_roots × N_chapters) disk/Binder IPC + 2× Room full-table write per resume.

### P0-2: Monolithic `LibraryDatabase`, Global `dbMutex` Starvation & Full-Table Room Re-Insert

- **Locations**:
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryStateManager.kt:10-41` (`dbMutex`, `cachedDb: LibraryDatabase?`)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRoomDelegate.kt:32-110`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRepository.kt:101-196`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/NovelDeduplicator.kt:17-84`
- **What happens**:
  1. **N+1 cold load inside `runBlocking`**: `loadDatabase()` executes `getAllNovels()` then loops `for (n in novels) chapterDao.getChaptersForNovel(n.id)` — loading all 7,000–10,000 `Chapter` objects into memory even to render the novels list or read `lastActiveNovelId`.
  2. **Full-table `REPLACE` on every save**: `saveDatabase()` loops over **every novel** in `db.novels`, fetches all existing chapter entities from Room, and calls `chapterDao.insertChapters(currentChapters)` with `OnConflictStrategy.REPLACE`. In SQLite, `REPLACE` deletes and re-inserts all 7,000–10,000 rows and rebuilds both `chapters` indexes (`(novelId, orderIndex)` and `(novelId)`).
  3. **24 backup JSON writes per save**: At the end of every `saveDatabase()` (`lines 96-106`), a coroutine calls `BackupRestoreManager.saveLibraryBackup()`, which writes **both** `.novelreader_library.json` and `.novelreader_folders.json` to up to 12 roots (24 files).
  4. **Global lock starvation**: `scanDownloadedWebNovels()` holds `LibraryStateManager.dbMutex` across the **entire** filesystem walk (`WebNovelDownloadHandler.kt:214-405`). While it runs, tapping any novel, chapter, or play button blocks on `dbMutex`.
  5. **Repeated deduplication on every read**: `LibraryRepository.getChapters(novelId)` (`lines 178-183`) invokes `NovelDeduplicator.deduplicateChapters(raw)`, which constructs `File(rawUri)` and runs regex normalization on all 700+ chapters on every single read (plus `f.exists() && f.length() > 0` disk I/O whenever duplicates exist). `getNovels()` similarly runs `deduplicateNovels()` on every read.

### P0-3: Synchronous `.progress.json` Full-Novel Serialization Inside `dbMutex`

- **Locations**:
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/ChapterMutationHandler.kt:382-412` (also `lines 64-89`, `141-166`, `224-249`, `287-312`)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/FolderProgressSync.kt:108-193`
- **What happens**:
  - On chapter switch, status change, or every 15 s during TTS playback, `updateChapterProgress()` maps all 700+ chapters into `ChapterProgressEntry` (calling `File(ch.fileUri).name` per chapter), pretty-prints the JSON string, writes `.progress.json` to the primary folder, AND writes fallback copies to up to 12 `BackupRestoreManager.getNovelReaderRoots()` candidates — **all synchronously while holding `dbMutex`**.
  - On SAF folders, it also calls `SafTreeScanner.querySafChildrenFast()` + `openOutputStream("wt")` inside `dbMutex`.

### P1-4: Main-Thread Synchronous Disk I/O on Startup & Activity Recreation

- **Locations**:
  - `android-app/app/src/main/java/com/novelarrow/reader/MainActivity.kt:108-117` (creates `ReaderViewModel` and `BrowserViewModel` inside `setContent {}`)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/SettingsRepository.kt:81-131`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/SettingsBackupDelegate.kt:39-60`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/userscript/UserscriptRepository.kt:52-70`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/BrowserHistoryRepository.kt:55-64`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/DownloadHistoryRepository.kt:56-65`
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt:108-109, 294-319`
- **What happens**:
  1. `SettingsRepository.init` calls `SettingsBackupDelegate.restoreBackupFromNovelReaderRoots()` **unconditionally before checking `isFirstInstall`** (`line 90` before `line 91`). Every cold start walks up to 12 roots and reads/parses backup JSON synchronously on the Main thread.
  2. `UserscriptRepository.init` loads `userscripts_db_v1.json`, calls `syncFromDiskInternal()`, reads `.user.js` files, and runs `seedDefaultScripts()` (which may write multi-KB files like `Multi-Download.user.js`) synchronously on the Main thread when `BrowserViewModel` is constructed.
  3. `BrowserHistoryRepository.init` and `DownloadHistoryRepository.init` read and JSON-decode up to 500 and 1,000 entries synchronously on the Main thread.
  4. `ReaderViewModel.loadInitialLibrary()` sets `isLoading = true` and **awaits `libraryRepository.scanDownloadedWebNovels()` before displaying the cached Room library**, forcing users to stare at a loading overlay even when all novels are already stored in Room.

### P1-5: Compose Recomposition & 700-Item Drawer Overhead

- **Locations**:
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/delegate/ReaderContentLoader.kt:32-73`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/ChapterMutationHandler.kt:413`
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/components/ReaderChaptersTab.kt:112, 237-262`
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/components/ReaderNovelsTab.kt:93`
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/components/ReaderDrawerContent.kt:142-148`
- **What happens**:
  1. On **every TTS paragraph tick**, `ReaderContentLoader.syncActiveProgress()` allocates new copies of `state.novels` and the entire 700+ item `state.chapters` list (`state.chapters.map { ... }`).
  2. Every `updateChapterProgress()` emits `LibraryUpdateEvent.LibraryChanged` (`ChapterMutationHandler.kt:413`), causing `observeLibraryUpdates()` to re-fetch `getNovels()`, `getArchivedNovels()`, and all 700+ chapters.
  3. `ReaderChaptersTab` (`items(chapters.size)`) and `ReaderNovelsTab` (`items(novels.size)`) lack stable `key = { ... }` and `contentType = { ... }`, forcing unnecessary recomposition across visible rows.
  4. `ReaderDrawerContent` runs `chapterListState.animateScrollToItem(...)` across up to 700 items instead of instant `scrollToItem(...)` when jumping far away.
  5. `ReaderChaptersTab` starts `rememberInfiniteTransition` (heartbeat scale/alpha) for the current chapter even while the drawer is closed.

### P2-6: Room Schema Missing `dirSignature` & Targeted DAO Operations

- **Locations**:
  - `android-app/app/src/main/java/com/novelarrow/reader/data/db/AppDatabase.kt` (schema `version = 1`, `fallbackToDestructiveMigration(dropAllTables = true)`)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/db/NovelEntity.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/db/ChapterDao.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/db/NovelDao.kt`
- **What happens**:
  - No `dirSignature: String` column on `novels` to perform O(1) directory dirty-checking before reading/sorting/deduplicating files.
  - No targeted DAO methods for single-novel diffed chapter upserts, single-row completion toggle, or `updateOrderIndex`, nor an `app_meta` key-value shortcut without loading all chapters.

---

## Part 2 — Optimization Strategy (Zero Functionality Loss)

| Existing Feature | How It Is 100% Preserved While Becoming Blazing Fast |
|---|---|
| Auto-discovery of newly dropped chapters | Background delta scanner checks O(1) `dirSignature` (`childCount\|latestModified\|totalNameHash` for local dirs; `lastModified` / doc count for SAF) and skips unchanged novels completely |
| `.progress.json` cross-device sync | Moves out of `dbMutex` to a debounced background `Channel`/worker queue writing compact JSON (single writer, no multi-root fanout on paragraph tick) |
| Backup restore on fresh install | `SettingsRepository` checks `settingsFile.exists()` FIRST; only scans backup roots when truly missing (first install or explicit restore) |
| SAF folder imports & downloads | Kept intact; `scanDownloadedWebNovels()` releases `dbMutex` during filesystem walks and only locks briefly to commit changed novels via targeted single-novel upsert |
| Novel & chapter deduplication | Runs **at import/scan write time**, never inside hot read paths (`getNovels()`, `getChapters()`) |
| Chapter reorder / read toggle / delete | Targeted DAO updates + in-memory cache update; never re-inserts unrelated novels |
| Instant UI on cold start & resume | Show cached Room novels + active chapter immediately (`< 150 ms`); run delta scan silently in background with 30 s resume cooldown and no loading overlay |
| Smooth 700+ chapter drawer | Stable `key` + `contentType`, instant `scrollToItem` for far jumps, heartbeat animation gated on drawer open state, lightweight `ProgressUpdated` event that does not re-fetch chapter lists |

---

## Part 3 — Android Auto Architecture & Gap Audit

### What Already Exists
- **Media3 `1.5.1`**: `media3-session`, `media3-exoplayer`, `media3-common` already in `android-app/gradle/libs.versions.toml`.
- **`NovelAudioPlaybackService`**: Foreground `mediaPlayback` service with `MediaSession`, `ForwardingPlayer`, `SilenceMediaSource`, `WAKE_LOCK`, and `AUDIO_BECOMING_NOISY` receiver.
- **`TelephonyAudioInterruptionCoordinator`**: Uses `USAGE_MEDIA` + `CONTENT_TYPE_SPEECH` + `setWillPauseWhenDucked(true)` — already ideal for pausing TTS during Google Maps turn-by-turn navigation prompts.
- **`PlaybackNotificationBuilder`**: Already caches cover bitmap and JPEG artwork bytes.
- **`AudioLibraryScanner`**: Already enumerates Audio Studio MP3 folders and standalone tracks.

### 7 Critical Blockers Found
1. **Missing automotive descriptor & manifest metadata**: No `res/xml/automotive_app_desc.xml` (`<uses name="media" />`) and no `<meta-data android:name="com.google.android.gms.car.application" android:resource="@xml/automotive_app_desc" />` in `AndroidManifest.xml`.
2. **Missing MediaBrowser/MediaLibrary intent-filter actions**: `NovelAudioPlaybackService` only declares `androidx.media3.session.MediaSessionService` and `android.intent.action.MEDIA_BUTTON` — missing `android.media.browse.MediaBrowserService` and `androidx.media3.session.MediaLibraryService`.
3. **`onBind()` discards Media3's binder (`NovelAudioPlaybackService.kt:361-364`)**: Calls `super.onBind(intent)` and throws away its return value, returning an unused `LocalBinder`! This completely breaks external `MediaController` / `MediaBrowser` / Android Auto binding. (Confirmed via grep: zero callers use `LocalBinder`.)
4. **Cold-start missing initialization (`NovelAudioPlaybackService.kt:277-281`)**: `onCreate()` never calls `AudioPlaybackCoordinator.initialize(applicationContext)`. If Android Auto starts the service while the UI process was killed, `libraryRepository`, `settingsRepository`, and `ttsManager` are all `null`.
5. **Service extends `MediaSessionService` instead of `MediaLibraryService`**: No browse tree (`onGetLibraryRoot`, `onGetChildren`, `onGetItem`), no voice search (`onSearch`, `onGetSearchResult`), no playback resumption (`onPlaybackResumption`), and no `playNovelChapterById(novelId, chapterId)` headless entrypoint on `AudioPlaybackCoordinator`.
6. **Remote volume `DeviceInfo` conflict (`MediaSessionPlayerDelegate.kt:159-168`)**: Returning `DeviceInfo.PLAYBACK_TYPE_REMOTE` when `hardwareButtonSettings.enabled` is true can confuse Android Auto head-unit volume controls and should stay local for car/external controllers.
7. **`ExoPlayer` audio attributes (`NovelAudioPlaybackService.kt:289`)**: `ExoPlayer.Builder(this).build()` does not configure `AUDIO_CONTENT_TYPE_SPEECH` with `handleAudioFocus = false` (since `TelephonyAudioInterruptionCoordinator` owns audio focus).

### Target Android Auto UX Design
- **Browse Tree** (`AutoMediaLibraryProvider`, max 3 root tabs):
  - `root` →
    1. `continue_listening` — Single resumable item for last active novel/chapter/paragraph (or last Audio Studio item)
    2. `novels` — Active novels (sorted by `lastUpdated DESC`). Opening a novel shows a pinned **Continue: Ch. X** playable item followed by:
       - Direct playable chapters if `chapterCount <= 100`
       - Chunked range folders (**Chapters 1–100**, **101–200**, …, **701–750**) if `chapterCount > 100`, with Media3 `(page, pageSize)` pagination support so 700+ chapter novels remain instant and safe under car UI distraction limits.
    3. `audio_studio` — MP3 folders and standalone files from `AudioLibraryScanner`.
- **Voice Search**: `onSearch` / `onGetSearchResult` matching novel titles, chapter titles, and Audio Studio file names.
- **Auto-Resumption**: `onPlaybackResumption` restores the last hearing session seamlessly when connecting to the car.
- **Now Playing Custom Actions**: `-1 ¶` (`ACTION_PREV_PARA`), `+1 ¶` (`ACTION_NEXT_PARA`), and Speed cycle (`1.0x` → `1.25x` → `1.5x` → `1.75x` → `2.0x` → `0.75x`).

---

## Verification Baseline

- Existing `check_caps.py` baseline on `android-app/` (prior to ICM changes): **16 pre-existing legacy `.kt` files** exceed 500 lines (plus `DefaultUserscriptTemplates.kt` and `WebScriptInjector.kt` template exemptions). None of those files will be expanded without refactoring/splitting in the master plan.
- Historical execution plan is archived at [`icm/_archive/runs/2026-12-21-perf-optimization-and-android-auto/02-plan/master-plan.md`](../../_archive/runs/2026-12-21-perf-optimization-and-android-auto/02-plan/master-plan.md) (8 sequential slices, shipped in v4.7.0).
