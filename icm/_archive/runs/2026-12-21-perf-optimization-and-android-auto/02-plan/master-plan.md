# Master plan — Performance Optimization & Android Auto Support

- Run slug: `perf-optimization-and-android-auto` (the archive folder becomes `icm/_archive/runs/YYYY-MM-DD-perf-optimization-and-android-auto/`)
- Spec: `icm/specs/01-spec/output/spec.md`
- Status: auto-approved 2026-12-21 (auto-proceed)

## Goal

Optimize BookReader TTS for libraries containing multiple novels with 700+ chapters each (sub-50 ms warm resume, instant cached cold start, non-blocking mutations, smooth keyed Compose lists) without losing any feature, and add full Android Auto support (`MediaLibraryService`, chunked 100-chapter browse tree, Audio Studio MP3 browsing, voice search, auto-resumption, and custom Now Playing actions).

## Inputs read

- `android-app/CONTEXT.md`
- `icm/_rules/02-auto-plan.md`
- `icm/_rules/07-file-size-and-boundaries.md`
- `icm/_rules/11-stack-adapters.md`
- `icm/docs/audits/2026-12-21-performance-and-android-auto-audit.md`
- Source files: `AppDatabase.kt`, `NovelEntity.kt`, `NovelDao.kt`, `ChapterDao.kt`, `LibraryStateManager.kt`, `LibraryRoomDelegate.kt`, `LibraryRepository.kt`, `ChapterMutationHandler.kt`, `FolderProgressSync.kt`, `WebNovelDownloadHandler.kt`, `LibraryRefreshScanner.kt`, `RootDirectoryScanner.kt`, `SettingsRepository.kt`, `SettingsBackupDelegate.kt`, `UserscriptRepository.kt`, `BrowserHistoryRepository.kt`, `DownloadHistoryRepository.kt`, `MainActivity.kt`, `ReaderViewModel.kt`, `ReaderContentLoader.kt`, `ReaderDrawerContent.kt`, `ReaderChaptersTab.kt`, `ReaderNovelsTab.kt`, `ReaderUiState.kt`, `NovelAudioPlaybackService.kt`, `MediaSessionPlayerDelegate.kt`, `AudioPlaybackCoordinator.kt`, `CoordinatorPlaybackNavigator.kt`, `BackupRestoreManager.kt`, `AudioLibraryScanner.kt`, `AndroidManifest.xml`, `AppUpdateManager.kt`, `build.gradle.kts`, `release.yml`.

## Slice checklist

Executed top to bottom, one fresh subagent or session per slice (`icm/_rules/01-change-pipeline.md` §4). The executor ticks a box only after that slice's verification passes.

- [x] Slice 1 — Room schema v2, targeted DAOs, and lazy per-novel cache
- [x] Slice 2 — Non-blocking background sync and targeted chapter mutations
- [x] Slice 3 — Directory-fingerprint scanner and non-blocking incremental resume
- [x] Slice 4 — Offload main-thread startup I/O and optimize Compose lists
- [x] Slice 5 — Android Auto manifest, MediaLibraryService upgrade, and headless playback
- [x] Slice 6 — Android Auto browse tree with chunked chapters and Audio Studio
- [x] Slice 7 — Android Auto session callback, voice search, resumption, and custom actions
- [x] Slice 8 — Context sync, version bump to 4.7.0, and full verification

---

## Slice 1 — Room schema v2, targeted DAOs, and lazy per-novel cache

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/java/com/novelarrow/reader/data/model/Models.kt` | edit | `Novel` (add `dirSignature: String = ""`) |
| `android-app/app/src/main/java/com/novelarrow/reader/data/db/NovelEntity.kt` | edit | `NovelEntity`, `toDomain()`, `toEntity()` (add `dirSignature: String = ""`) |
| `android-app/app/src/main/java/com/novelarrow/reader/data/db/AppDatabase.kt` | edit | `version = 2`, `MIGRATION_1_2: Migration`, remove destructive fallback for v1→v2 path |
| `android-app/app/src/main/java/com/novelarrow/reader/data/db/NovelDao.kt` | edit | `updateDirSignature`, `updateLastUpdated`, `getActiveNovelsOrdered`, `searchNovelsByTitle` |
| `android-app/app/src/main/java/com/novelarrow/reader/data/db/ChapterDao.kt` | edit | `deleteChaptersByIds`, `updateOrderIndex`, `searchChaptersByTitle`, `getChaptersRangeForNovel` |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryStateManager.kt` | edit | `novelsCache`, `chaptersCache`, `lastActiveNovelIdCache`, `cacheInitialized`, `invalidateNovelChapters`, `clearCache`, `LibraryUpdateEvent.ProgressUpdated` |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRoomDelegate.kt` | edit | `loadNovelsOnly`, `loadChaptersForNovel`, `loadLastActiveNovelId`, `saveNovelWithChaptersDiffed`, `updateChapterCompleted`, `updateNovelMeta` |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRepository.kt` | edit | `getNovels`, `getNovel`, `getArchivedNovels`, `getChapters`, `getChaptersRange`, `getLastActiveNovelId`, `setLastActiveNovelId`, `searchNovels`, `searchChapters` |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt` | edit | `observeLibraryUpdates()` (add 1-line exhaustive branch `is LibraryUpdateEvent.ProgressUpdated -> Unit`; full lightweight handler lands in Slice 4) |
| `android-app/app/src/test/java/com/novelarrow/reader/data/db/DatabaseMigrationV1ToV2Test.kt` | create | `migration1To2_preservesNovelsChaptersAndSetsEmptyDirSignature`, `lazyCache_loadsOnlyRequestedNovelChapters` |

**Edit instructions**

1. In `Models.kt`, add `val dirSignature: String = ""` at the end of `data class Novel(...)` so existing positional/named callers stay source-compatible. Update `NovelEntity.kt` (`NovelEntity`, `toDomain()`, `toEntity()`) with the same `dirSignature: String = ""` field.
2. In `AppDatabase.kt`, bump `version = 2`, add `val MIGRATION_1_2 = object : Migration(1, 2) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE novels ADD COLUMN dirSignature TEXT NOT NULL DEFAULT ''"); AppLogger.i(TAG, "Migrated Room schema v1 -> v2 (added novels.dirSignature)") } }`, and register `.addMigrations(MIGRATION_1_2)` inside `buildDatabase()`.
3. In `NovelDao.kt`, add:
   - `@Query("UPDATE novels SET dirSignature = :signature WHERE id = :novelId") suspend fun updateDirSignature(novelId: String, signature: String)`
   - `@Query("SELECT * FROM novels WHERE isArchived = 0 AND title LIKE '%' || :query || '%' ORDER BY lastUpdated DESC LIMIT :limit") suspend fun searchNovelsByTitle(query: String, limit: Int = 25): List<NovelEntity>`
   In `ChapterDao.kt`, add:
   - `@Query("DELETE FROM chapters WHERE id IN (:chapterIds)") suspend fun deleteChaptersByIds(chapterIds: List<String>)`
   - `@Query("UPDATE chapters SET orderIndex = :orderIndex WHERE id = :chapterId") suspend fun updateOrderIndex(chapterId: String, orderIndex: Int)`
   - `@Query("SELECT * FROM chapters WHERE novelId = :novelId ORDER BY orderIndex ASC LIMIT :limit OFFSET :offset") suspend fun getChaptersRangeForNovel(novelId: String, offset: Int, limit: Int): List<ChapterEntity>`
   - `@Query("SELECT * FROM chapters WHERE title LIKE '%' || :query || '%' ORDER BY orderIndex ASC LIMIT :limit") suspend fun searchChaptersByTitle(query: String, limit: Int = 40): List<ChapterEntity>`
4. In `LibraryStateManager.kt`, keep `dbMutex` and legacy `cachedDb` compatibility, and add `@Volatile var novelsCache: List<Novel>? = null`, `val chaptersCache = ConcurrentHashMap<String, List<Chapter>>()`, `@Volatile var lastActiveNovelIdCache: String? = null`, `@Volatile var lastActiveLoaded: Boolean = false`, plus `fun invalidateNovelChapters(novelId: String) { chaptersCache.remove(novelId) }`. Clear all new fields inside `clearCache()`.
5. In `LibraryRoomDelegate.kt`, add `suspend fun` methods (no `runBlocking` in new methods!): `loadNovelsOnly(): List<Novel>`, `loadChaptersForNovel(novelId: String): List<Chapter>`, `loadLastActiveNovelId(): String?`, `saveLastActiveNovelId(novelId: String?)`, `updateChapterCompleted(chapterId: String, isCompleted: Boolean, novelId: String, completedCount: Int, timestamp: Long)`, and `saveNovelWithChaptersDiffed(novel: Novel, chapters: List<Chapter>)` (deletes removed IDs via `deleteChaptersByIds` in chunks of 500, upserts only new or changed `ChapterEntity` rows). Keep existing `loadDatabase()`/`saveDatabase()` delegating cleanly with `AppLogger.e` on errors.
6. In `LibraryRepository.kt`, update `getNovels()`, `getNovel()`, `getArchivedNovels()`, `getChapters(novelId)`, `getLastActiveNovelId()`, and `setLastActiveNovelId()` to read/update `novelsCache` and `chaptersCache` via `loadNovelsOnly()` / `loadChaptersForNovel(novelId)` instead of loading all novels + all chapters. Remove `deduplicateNovels()` and `deduplicateChapters()` from the hot read path in `getNovels()`, `getArchivedNovels()`, and `getChapters()`. Add `suspend fun getChaptersRange(novelId: String, offset: Int, limit: Int): List<Chapter>`, `suspend fun searchNovels(query: String): List<Novel>`, and `suspend fun searchChapters(query: String): List<Chapter>`. Add `LibraryUpdateEvent.ProgressUpdated(val novelId: String, val chapterIndex: Int, val chapterId: String?, val paragraphIndex: Int, val isCompleted: Boolean)` in `LibraryRepository.kt`.
7. Create `DatabaseMigrationV1ToV2Test.kt` (Robolectric) verifying v1 SQL table creates cleanly, `MIGRATION_1_2` preserves existing `novels`/`chapters` rows with `dirSignature == ""`, and `LibraryRepository.getChapters(novelId)` only queries Room for the requested `novelId` once (second call served from `chaptersCache`).

**Do not touch**

- `LibraryRefreshScanner.kt`, `RootDirectoryScanner.kt`, `WebNovelDownloadHandler.kt`, `ChapterMutationHandler.kt`, `FolderProgressSync.kt` (Slice 2 & Slice 3).
- Any other file under `android-app/app/src/main/java/com/novelarrow/reader/ui/` or `playback/` (only the 1-line `is LibraryUpdateEvent.ProgressUpdated -> Unit` branch in `ReaderViewModel.kt:232` is permitted here).

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.data.db.DatabaseMigrationV1ToV2Test" --tests "com.novelarrow.reader.data.repository.*"
```

Pass when: exit code `0`, `DatabaseMigrationV1ToV2Test` passes both tests, and all existing `data.repository.*` tests pass with 0 failures.

**Line cap and boundaries**

- `Models.kt`: ~351 lines (<= 500). `NovelEntity.kt`: ~70 lines. `AppDatabase.kt`: ~85 lines. `NovelDao.kt`: ~80 lines. `ChapterDao.kt`: ~85 lines. `LibraryStateManager.kt`: ~95 lines. `LibraryRoomDelegate.kt`: ~285 lines. `LibraryRepository.kt`: ~335 lines. `DatabaseMigrationV1ToV2Test.kt`: ~130 lines.
- Layer: `data.model` imports only stdlib/serialization; `data.db` may import `data.model` and `util.AppLogger`; `data.repository` may import `data.db` and `data.model`. Neither may import `ui.*` or `playback.*`.

**Context Sync and rollback**

- Sync: none (batched into Slice 8).
- Rollback: `git checkout -- android-app/app/src/main/java/com/novelarrow/reader/data/model/Models.kt android-app/app/src/main/java/com/novelarrow/reader/data/db/ android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryStateManager.kt android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRoomDelegate.kt android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRepository.kt && rm -f android-app/app/src/test/java/com/novelarrow/reader/data/db/DatabaseMigrationV1ToV2Test.kt`.

---

## Slice 2 — Non-blocking background sync and targeted chapter mutations

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/BackgroundPersistenceQueue.kt` | create | `BackgroundPersistenceQueue` (`enqueueFolderProgress`, `enqueueLibraryBackup`, `flushForTesting`) |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/FolderProgressSync.kt` | edit | `writeFolderProgress` (compact JSON, `skipFallbackRoots: Boolean = false` default fast path) |
| `android-app/app/src/main/java/com/novelarrow/reader/data/backup/BackupRestoreManager.kt` | edit | `saveLibraryBackup` (compact JSON, single primary root unless `mirrorAllRoots = true`) |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/ChapterMutationHandler.kt` | edit | `deleteChapter`, `reorderChapters`, `sortChapters`, `toggleChapterReadStatus`, `updateChapterProgress`, `deleteNovel` |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRoomDelegate.kt` | edit | Remove unconditional `BackupRestoreManager.saveLibraryBackup()` launch inside `saveDatabase()`, route to `BackgroundPersistenceQueue` |
| `android-app/app/src/test/java/com/novelarrow/reader/data/repository/ChapterMutationTargetedSyncTest.kt` | create | `updateChapterProgress_emitsProgressUpdatedNotLibraryChanged`, `toggleChapterReadStatus_preservesOtherNovelCaches` |

**Edit instructions**

1. Create `BackgroundPersistenceQueue.kt` (singleton object with `CoroutineScope(SupervisorJob() + Dispatchers.IO)` and compact `Json { ignoreUnknownKeys = true; prettyPrint = false }`):
   - Maintain `pendingProgress = ConcurrentHashMap<String, ProgressWriteTask>()` keyed by `novelId` and a `@Volatile var pendingBackup: BackupWriteTask? = null`.
   - `enqueueFolderProgress(context, novel, chapters)`: stores task, launches a debounced job (`delay(1500L)` if none scheduled for that key), writes `.progress.json` once outside `dbMutex` with `try/catch` + `AppLogger.w`.
   - `enqueueLibraryBackup(context, novels, lastActiveNovelId)`: debounces 3,000 ms across rapid mutations, writes once via `BackupRestoreManager.saveLibraryBackup(...)` outside `dbMutex` with `AppLogger.w`.
   - Expose `internal suspend fun flushNow()` for unit test determinism.
2. In `FolderProgressSync.kt`, update `writeFolderProgress(...)` to accept `compactJson: Json = json` and `writeFallbackRoots: Boolean = false`. When `writeFallbackRoots` is `false`, write only to the primary folder (`folderUriOrPath`), skipping the 12-root loop. Keep `readFolderProgress` fallback checks unchanged so cross-device discovery still works.
3. In `BackupRestoreManager.kt`, use compact `Json { ignoreUnknownKeys = true; prettyPrint = false }` for writes (`compactJson`), add `mirrorAllRoots: Boolean = false` parameter to `saveLibraryBackup(...)`: when `false`, write only to the first existing writable NovelReader root (fallback to `context.filesDir/NovelReader`). When `true` (explicit restore/export), mirror all roots.
4. In `ChapterMutationHandler.kt`, refactor `deleteChapter`, `reorderChapters`, `sortChapters`, `toggleChapterReadStatus`, and `updateChapterProgress`:
   - Read/update only `LibraryStateManager.novelsCache` + `chaptersCache[novelId]` (loaded via `roomDelegate.loadChaptersForNovel(novelId)` on cache miss) — never call `saveDatabaseLocked()` for single-novel mutations; call `roomDelegate.saveNovelWithChaptersDiffed(updatedNovel, reindexedChapters)` or `roomDelegate.updateChapterCompleted(...)`.
   - Never call `FolderProgressSync.writeFolderProgress(...)` inside `dbMutex`; call `BackgroundPersistenceQueue.enqueueFolderProgress(context, updatedNovel, chapters)` **after** releasing `dbMutex`.
   - In `updateChapterProgress()`, emit `LibraryUpdateEvent.ProgressUpdated(novelId, chapterIndex, targetChapterId, paragraphIndex, newIsCompleted)` instead of `LibraryUpdateEvent.LibraryChanged`. Keep `LibraryChanged` for structural edits (`deleteChapter`, `reorderChapters`, `sortChapters`, `toggleChapterReadStatus`, `deleteNovel`).
   - Extract repeated `NovelFolderProgress` mapping into a private helper `buildFolderProgress(novel, chapters)` inside `ChapterMutationHandler.kt` to stay well under 500 lines.
5. In `LibraryRoomDelegate.kt`, replace the inline `CoroutineScope(Dispatchers.IO).launch { BackupRestoreManager.saveLibraryBackup(...) }` inside `saveDatabase()` with `BackgroundPersistenceQueue.enqueueLibraryBackup(context.applicationContext, db.novels, db.lastActiveNovelId)`.
6. Create `ChapterMutationTargetedSyncTest.kt` verifying `updateChapterProgress()` emits `ProgressUpdated` (not `LibraryChanged`) and `toggleChapterReadStatus()` leaves another novel's `chaptersCache` entry untouched.

**Do not touch**

- `RootDirectoryScanner.kt`, `LibraryRefreshScanner.kt`, `WebNovelDownloadHandler.kt` (Slice 3).
- `ReaderViewModel.kt`, `MainActivity.kt` (Slice 4).

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.data.repository.*"
```

Pass when: exit code `0`, `ChapterMutationTargetedSyncTest` passes, and all existing `data.repository.*` tests pass with 0 failures.

**Line cap and boundaries**

- `BackgroundPersistenceQueue.kt`: ~115 lines. `FolderProgressSync.kt`: ~205 lines. `BackupRestoreManager.kt`: ~410 lines. `ChapterMutationHandler.kt`: ~380 lines (reduced via helper extraction). `LibraryRoomDelegate.kt`: ~285 lines. `ChapterMutationTargetedSyncTest.kt`: ~120 lines.
- Layer: `data.repository` / `data.backup` may import `data.db`, `data.model`, `util.AppLogger`; must not import `ui.*` or `playback.*`.

**Context Sync and rollback**

- Sync: none (batched into Slice 8).
- Rollback: `git checkout -- android-app/app/src/main/java/com/novelarrow/reader/data/repository/ android-app/app/src/main/java/com/novelarrow/reader/data/backup/BackupRestoreManager.kt && rm -f android-app/app/src/main/java/com/novelarrow/reader/data/repository/BackgroundPersistenceQueue.kt android-app/app/src/test/java/com/novelarrow/reader/data/repository/ChapterMutationTargetedSyncTest.kt`.

---

## Slice 3 — Directory-fingerprint scanner and non-blocking incremental resume

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/DirectoryFingerprint.kt` | create | `DirectoryFingerprint.computeLocal(dir: File): String`, `computeSafCountSignature(count: Int, latestModMs: Long): String` |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/WebNovelDownloadHandler.kt` | edit | `scanDownloadedWebNovels(forceFullRescan: Boolean = false)` (release `dbMutex` during disk walk; skip unchanged novels via `dirSignature`; targeted commit per changed novel) |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRefreshScanner.kt` | edit | `refreshAllLinkedFolders(forceFullRescan: Boolean = false)`, `refreshEntireLibrary(forceFullRescan: Boolean = false)` |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/RootDirectoryScanner.kt` | edit | `scanRootDirectoryInternal(..., forceFullRescan: Boolean = false)` (compute & store `dirSignature`, skip unchanged subdirectories when `!forceFullRescan`) |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRepository.kt` | edit | Expose `forceFullRescan: Boolean = false` default parameter on `scanDownloadedWebNovels`, `refreshAllLinkedFolders`, `refreshEntireLibrary` |
| `android-app/app/src/test/java/com/novelarrow/reader/data/repository/DirectoryFingerprintTest.kt` | create | `unchangedDirectory_returnsSameSignature`, `addedChapterFile_changesSignature`, `scanDownloadedWebNovels_skipsUnchangedNovel` |

**Edit instructions**

1. Create `DirectoryFingerprint.kt`:
   - `computeLocal(dir: File): String`: calls `dir.listFiles()` **once** (non-recursive fast path for flat chapter dirs; falls back to shallow child check only if a subdirectory exists), skips dot-files, aggregates `fileCount`, `maxLastModified`, and `nameHash` (`31 * h + f.name.hashCode()`), returning `"$fileCount|$maxLastModified|$nameHash"`. On exception, logs `AppLogger.w` and returns `""` (forces safe rescan).
   - `computeSafCountSignature(count: Int, latestModMs: Long): String`: returns `"saf|$count|$latestModMs"`.
2. In `WebNovelDownloadHandler.kt`, refactor `scanDownloadedWebNovels(forceFullRescan: Boolean = false)`:
   - Step A (lock ~1 ms): snapshot `currentNovels = LibraryStateManager.novelsCache ?: roomDelegate.loadNovelsOnly()` inside `dbMutex`, then **immediately release `dbMutex`**.
   - Step B (no lock): iterate `rootCandidates` (deduplicated by `canonicalPath`), compute `DirectoryFingerprint.computeLocal(sub)` for each candidate novel directory. If `!forceFullRescan && existingNovel != null && existingNovel.dirSignature.isNotBlank() && existingNovel.dirSignature == sig`, **skip** recursive listing, `.progress.json` reading, sorting, and Room writing!
   - Step C (lock only if `changedNovels.isNotEmpty()`): inside `dbMutex`, commit only the changed novels via `roomDelegate.saveNovelWithChaptersDiffed(novel.copy(dirSignature = sig), chapters)`, update `novelsCache` & `chaptersCache[novel.id]`, and enqueue backup via `BackgroundPersistenceQueue`.
   - Log scanned vs skipped count via `AppLogger.i(TAG, "Delta scan complete: ${changedNovels.size} changed, $skippedCount unchanged")`.
3. In `RootDirectoryScanner.kt`, add `forceFullRescan: Boolean = false` parameter. For each local subdirectory when `!forceFullRescan`, compute `DirectoryFingerprint.computeLocal(subDir)`; if it matches `existingDbNovel?.dirSignature` (non-blank) and `existingDbNovel.chapterCount > 0`, skip re-copying, `.progress.json` re-read, sorting, and DB rewrite for that novel. Otherwise reconcile, set `dirSignature = sig`, and commit only changed novels via `roomDelegate.saveNovelWithChaptersDiffed(...)`.
4. In `LibraryRefreshScanner.kt`, pass `forceFullRescan` through to `rootScanner.scanRootDirectoryInternal(...)` and `webDownloader.scanDownloadedWebNovels(forceFullRescan)`. Emit `LibraryUpdateEvent.LibraryRefreshed` **only** when at least one novel actually changed (or `forceFullRescan == true`).
5. In `LibraryRepository.kt`, add `forceFullRescan: Boolean = false` default parameter to `scanDownloadedWebNovels()`, `refreshAllLinkedFolders()`, and `refreshEntireLibrary()`. Manual user "Refresh Folders" can pass `forceFullRescan = true`; automatic `ON_RESUME` uses default `false`.
6. Create `DirectoryFingerprintTest.kt` asserting signature stability, signature change on added file, and that `scanDownloadedWebNovels(forceFullRescan = false)` skips rewriting unchanged novels while detecting a newly added chapter file.

**Do not touch**

- `ReaderViewModel.kt`, `MainActivity.kt`, `ReaderChaptersTab.kt` (Slice 4).
- `playback/` package (Slices 5–7).

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.data.repository.DirectoryFingerprintTest" --tests "com.novelarrow.reader.data.repository.*"
```

Pass when: exit code `0`, `DirectoryFingerprintTest` passes all 3 tests, and all existing `data.repository.*` tests pass with 0 failures.

**Line cap and boundaries**

- `DirectoryFingerprint.kt`: ~65 lines. `WebNovelDownloadHandler.kt`: ~440 lines. `RootDirectoryScanner.kt`: ~375 lines. `LibraryRefreshScanner.kt`: ~245 lines. `LibraryRepository.kt`: ~345 lines. `DirectoryFingerprintTest.kt`: ~135 lines.
- Layer: `data.repository` only; no `ui.*` or `playback.*` imports.

**Context Sync and rollback**

- Sync: none (batched into Slice 8).
- Rollback: `git checkout -- android-app/app/src/main/java/com/novelarrow/reader/data/repository/ && rm -f android-app/app/src/main/java/com/novelarrow/reader/data/repository/DirectoryFingerprint.kt android-app/app/src/test/java/com/novelarrow/reader/data/repository/DirectoryFingerprintTest.kt`.

---

## Slice 4 — Offload main-thread startup I/O and optimize Compose lists

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/SettingsRepository.kt` | edit | `init` (check `isFirstInstall` BEFORE calling `SettingsBackupDelegate.restoreBackupFromNovelReaderRoots()`) |
| `android-app/app/src/main/java/com/novelarrow/reader/data/userscript/UserscriptRepository.kt` | edit | `init` (move `syncFromDiskInternal()` and `seedDefaultScripts()` into `CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {}` with `repoMutex.withLock`) |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/BrowserHistoryRepository.kt` | edit | `init` (initialize empty `MutableStateFlow`, load `loadHistorySync()` asynchronously on `Dispatchers.IO`) |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/DownloadHistoryRepository.kt` | edit | `init` (initialize empty `MutableStateFlow`, load `loadHistorySync()` asynchronously on `Dispatchers.IO`) |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt` | edit | `RESUME_DEBOUNCE_MS = 30_000L`, `loadInitialLibrary()`, `onAppResumed()`, `observeLibraryUpdates()` (handle `ProgressUpdated` without re-fetching all chapters; avoid double UI refresh) |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/delegate/ReaderContentLoader.kt` | edit | `syncActiveProgress()` (update only `currentNovel` and `currentChapter` + `currentParagraphIndex` without `.map` copying all 700+ `chapters` on every TTS tick; update list row only when `isCompleted` flips or chapter changes) |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/delegate/ReaderNovelOperationsDelegate.kt` | edit | `refreshLinkedFolders()` (pass `forceFullRescan = true` on explicit user refresh) |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/components/ReaderDrawerContent.kt` | edit | `isDrawerOpen: Boolean` parameter, instant `scrollToItem` when distance > 20 items, pass `isDrawerOpen` to `ReaderChaptersTab` |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/components/ReaderChaptersTab.kt` | edit | Add `key = { i -> chapters[i].id }` and `contentType = { "chapter_row" }`, gate `rememberInfiniteTransition` on `isCurrent && isDrawerOpen` |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/components/ReaderNovelsTab.kt` | edit | Add `key = { i -> novels[i].id }` and `contentType = { "novel_row" }` |
| `android-app/app/src/main/java/com/novelarrow/reader/MainActivity.kt` | edit | Pass `isDrawerOpen = drawerState.isOpen` into `LibraryDrawerContent(...)` |
| `android-app/app/src/test/java/com/novelarrow/reader/ui/reader/ReaderStartupAndResumePerfTest.kt` | create | `onAppResumed_debouncesWithin30Seconds`, `syncActiveProgress_doesNotCopyUnchangedChaptersList` |

**Edit instructions**

1. In `SettingsRepository.kt` `init`, compute `val isFirstInstall = !settingsFile.exists() && !browserSettingsFile.exists() && !sharedTtsFile.exists()` **before** calling `SettingsBackupDelegate.restoreBackupFromNovelReaderRoots(context, json)`. Only call `restoreBackupFromNovelReaderRoots` when `isFirstInstall` is `true`.
2. In `UserscriptRepository.kt` `init`, load the lightweight `userscripts_db_v1.json` metadata (or empty list) without touching `.user.js` files synchronously, then launch `CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { repoMutex.withLock { UserscriptFileManager.ensureScriptsDirectory(context); syncFromDiskInternal(); seedDefaultScripts() } }` with `try/catch` + `AppLogger.w`.
3. In `BrowserHistoryRepository.kt` and `DownloadHistoryRepository.kt` `init`, initialize `sharedHistoryFlow = MutableStateFlow(emptyList())` if null, and launch `CoroutineScope(SupervisorJob() + Dispatchers.IO).launch` guarded by `repoMutex.withLock` to populate `_historyFlow.value = loadHistorySync()` only if still empty (preserving any test or concurrent writes).
4. In `ReaderViewModel.kt`:
   - Change `onAppResumed()` debounce threshold from `4000L` to `30_000L` (constant `RESUME_DEBOUNCE_MS = 30_000L`).
   - Run `libraryRepository.refreshEntireLibrary(forceFullRescan = false)` silently in the background (no `isLoading = true`, no duplicate manual `_uiState.update` if `LibraryRefreshed` event already updates state).
   - In `loadInitialLibrary()`: immediately read `getNovels()`, `getArchivedNovels()`, `getLastActiveNovelId()` from Room, set `_uiState.update { it.copy(novels = sortedNovels, archivedNovels = archivedNovels, isLoading = false) }`, auto-restore `targetNovel`, and **then** launch `libraryRepository.scanDownloadedWebNovels(forceFullRescan = false)` in the background without blocking first render.
   - In `observeLibraryUpdates()`: add branch `is LibraryUpdateEvent.ProgressUpdated -> { /* update only matching novel/currentNovel/currentChapter in-memory fields without calling getNovels()/getChapters() */ }`.
5. In `ReaderContentLoader.kt` `syncActiveProgress()`, only copy `state.chapters` when `chapter.orderIndex` changed or `isCompleted` transitioned from `false` to `true`; otherwise update only `currentParagraphIndex`, `currentChapter`, and `currentNovel` in O(1).
6. In `ReaderNovelOperationsDelegate.kt` `refreshLinkedFolders()`, pass `forceFullRescan = true` so the manual Refresh button still performs a full rescan.
7. In `ReaderDrawerContent.kt`, add `isDrawerOpen: Boolean = true`, use `if (kotlin.math.abs(chapterListState.firstVisibleItemIndex - target) > 20) chapterListState.scrollToItem(target) else chapterListState.animateScrollToItem(target)`, and pass `isDrawerOpen` to `ReaderChaptersTab`. Update `MainActivity.kt` to pass `isDrawerOpen = drawerState.isOpen`.
8. In `ReaderChaptersTab.kt` and `ReaderNovelsTab.kt`, switch `items(chapters.size)` → `items(count = chapters.size, key = { i -> chapters[i].id }, contentType = { "chapter_row" })` and `items(novels.size)` → `items(count = novels.size, key = { i -> novels[i].id }, contentType = { "novel_row" })`. In `ReaderChaptersTab.kt`, wrap the `rememberInfiniteTransition` heartbeat inside `if (isCurrent && isDrawerOpen)` (rendering a static dot when closed).
9. Create `ReaderStartupAndResumePerfTest.kt` verifying the 30 s resume debounce and O(1) chapter list identity preservation (`===`) on paragraph index ticks.

**Do not touch**

- `BrowserViewModel.kt`, `WebScriptInjector.kt`, `AudioPlaybackCoordinator.kt`, `NovelAudioPlaybackService.kt`.

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.ui.reader.*" --tests "com.novelarrow.reader.data.repository.*"
```

Pass when: exit code `0`, `ReaderStartupAndResumePerfTest` passes both tests, and all existing `ui.reader.*` and `data.repository.*` tests pass with 0 failures.

**Line cap and boundaries**

- `SettingsRepository.kt`: ~405 lines. `UserscriptRepository.kt`: ~380 lines. `BrowserHistoryRepository.kt`: ~178 lines. `DownloadHistoryRepository.kt`: ~156 lines. `ReaderViewModel.kt`: ~475 lines. `ReaderContentLoader.kt`: ~285 lines. `ReaderNovelOperationsDelegate.kt`: ~342 lines. `ReaderDrawerContent.kt`: ~432 lines. `ReaderChaptersTab.kt`: ~322 lines. `ReaderNovelsTab.kt`: ~315 lines. `MainActivity.kt`: ~444 lines.
- Layer: `ui.reader.*` may import `data.repository`, `data.model`, `playback.AudioPlaybackCoordinator`, `util.AppLogger`; must never instantiate `TtsManager`.

**Context Sync and rollback**

- Sync: none (batched into Slice 8).
- Rollback: `git checkout -- android-app/app/src/main/java/com/novelarrow/reader/MainActivity.kt android-app/app/src/main/java/com/novelarrow/reader/data/repository/SettingsRepository.kt android-app/app/src/main/java/com/novelarrow/reader/data/userscript/UserscriptRepository.kt android-app/app/src/main/java/com/novelarrow/reader/data/repository/BrowserHistoryRepository.kt android-app/app/src/main/java/com/novelarrow/reader/data/repository/DownloadHistoryRepository.kt android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ && rm -f android-app/app/src/test/java/com/novelarrow/reader/ui/reader/ReaderStartupAndResumePerfTest.kt`.

---

## Slice 5 — Android Auto manifest, MediaLibraryService upgrade, and headless playback

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/res/xml/automotive_app_desc.xml` | create | `<automotiveApp><uses name="media" /></automotiveApp>` |
| `android-app/app/src/main/AndroidManifest.xml` | edit | Add `<meta-data android:name="com.google.android.gms.car.application" android:resource="@xml/automotive_app_desc" />`; add `android.media.browse.MediaBrowserService` and `androidx.media3.session.MediaLibraryService` to `NovelAudioPlaybackService` intent-filter |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorSessionRestorer.kt` | edit | Add `playNovelChapterById(scope, navigator, contextProvider, libraryRepositoryProvider, settingsRepositoryProvider, isPlayingFlow, playbackProgressFlow, onSpeakParagraph, updateServiceState, ensureServiceRunning, novelId, chapterId, startParagraphIndex, autoPlay, onComplete)` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorPlaybackNavigator.kt` | edit | Add 3-line forwarder `playNovelChapterById(...)` delegating to `CoordinatorSessionRestorer` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AudioPlaybackCoordinator.kt` | edit | Expose `playNovelChapterById(...)` delegating to `navigator` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt` | edit | Extend `MediaLibraryService` (not `MediaSessionService`); call `AudioPlaybackCoordinator.initialize(applicationContext)` in `onCreate()`; fix `onBind()` to return `super.onBind(intent)` for Media3/Auto actions; switch `mediaSession` to `MediaLibrarySession` (using placeholder `MediaLibrarySession.Callback`); configure `ExoPlayer.Builder(this).setAudioAttributes(speechAttrs, /* handleAudioFocus = */ false).build()`; remove unused `LocalBinder` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/MediaSessionPlayerDelegate.kt` | edit | Keep `getDeviceInfo()` returning `super.getDeviceInfo()` (`PLAYBACK_TYPE_LOCAL`) for non-hardware-button/external Media3 controllers (add `isCarOrExternalController: () -> Boolean` guard or `PLAYBACK_TYPE_LOCAL` default) |
| `android-app/app/src/test/java/com/novelarrow/reader/playback/HeadlessPlaybackByIdTest.kt` | create | `playNovelChapterById_loadsAndStartsCorrectChapter`, `novelAudioPlaybackService_extendsMediaLibraryService` |

**Edit instructions**

1. Create `android-app/app/src/main/res/xml/automotive_app_desc.xml`:
   ```xml
   <?xml version="1.0" encoding="utf-8"?>
   <automotiveApp>
       <uses name="media" />
   </automotiveApp>
   ```
2. In `AndroidManifest.xml`:
   - Inside `<application>`, add `<meta-data android:name="com.google.android.gms.car.application" android:resource="@xml/automotive_app_desc" />`.
   - Inside `NovelAudioPlaybackService`'s `<intent-filter>`, add `<action android:name="androidx.media3.session.MediaLibraryService" />` and `<action android:name="android.media.browse.MediaBrowserService" />` alongside existing actions.
3. In `CoordinatorSessionRestorer.kt`, add `playNovelChapterById(...)` (called via a 3-line forwarder in `CoordinatorPlaybackNavigator.kt`):
   - Runs on `scope.launch(Dispatchers.IO)` with `try/catch` + `AppLogger.e`.
   - Resolves `novel = repo.getNovel(novelId)` and `chapters = repo.getChapters(novelId)`; picks `targetChap` matching `chapterId`, else `novel.currentChapterId`, else `chapters.getOrNull(novel.currentChapterIndex) ?: chapters.firstOrNull()`.
   - Reads and parses content via `repo.readChapterContent(targetChap)` + `ChapterParser.parseWithSettings(...)` + `mergeShortParagraphs(..., 10)`.
   - Uses `startParagraphIndex ?: targetChap.lastReadParagraphIndex`, switches to `Dispatchers.Main`, invokes `playReaderChapter(..., isPreMerged = true)` (if `autoPlay`), and updates `lastActiveNovelId` via `repo.setLastActiveNovelId(novelId)`. Invokes `onComplete?.invoke(true/false)`.
4. In `AudioPlaybackCoordinator.kt`, expose `fun playNovelChapterById(...)` forwarding to `navigator.playNovelChapterById(...)`.
5. In `NovelAudioPlaybackService.kt`:
   - Change superclass to `MediaLibraryService()`.
   - At the top of `onCreate()`, call `AudioPlaybackCoordinator.initialize(applicationContext)` so cold-start from Android Auto initializes repositories, `TelephonyAudioInterruptionCoordinator`, and `TtsManager`.
   - Build `exoPlayer` with `AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).setUsage(C.USAGE_MEDIA).build()` and `handleAudioFocus = false`.
   - Replace `MediaSession` field/builder with `MediaLibrarySession` (`MediaLibrarySession.Builder(this, forwardingPlayer, libraryCallback)`). Return `mediaLibrarySession` from `onGetSession(controllerInfo)`.
   - **Fix `onBind(intent)`**: return `super.onBind(intent)` directly and remove unused `LocalBinder` (verified zero callers in repo).
6. In `MediaSessionPlayerDelegate.kt`, update `getDeviceInfo()` so it returns `super.getDeviceInfo()` (`PLAYBACK_TYPE_LOCAL`) unless a Media3 controller specifically matches the local app activity — preventing Android Auto head units from seeing a remote volume sink.
7. Create `HeadlessPlaybackByIdTest.kt` verifying `NovelAudioPlaybackService` is a subtype of `MediaLibraryService` and testing `playNovelChapterById` chapter resolution with fake/test repo data.

**Do not touch**

- `TelephonyAudioInterruptionCoordinator.kt` (keep `setWillPauseWhenDucked(true)` for Google Maps turn-by-turn nav prompts!).
- `ui/` package files.

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.playback.*" && ./gradlew assembleDebug
```

Pass when: both Gradle tasks exit `0`, all `playback.*` tests pass, and `assembleDebug` builds cleanly with the manifest and `automotive_app_desc.xml`.

**Line cap and boundaries**

- `NovelAudioPlaybackService.kt`: ~460 lines (<= 500). `AudioPlaybackCoordinator.kt`: ~495 lines (<= 500). `CoordinatorSessionRestorer.kt`: ~250 lines (<= 500). `CoordinatorPlaybackNavigator.kt`: ~495 lines (<= 500). `MediaSessionPlayerDelegate.kt`: ~315 lines.
- Layer: `playback` may import `data.repository`, `data.model`, `data.parser`, `util.AppLogger`; must not import `ui.*`.

**Context Sync and rollback**

- Sync: none (batched into Slice 8).
- Rollback: `git checkout -- android-app/app/src/main/AndroidManifest.xml android-app/app/src/main/java/com/novelarrow/reader/playback/ && rm -f android-app/app/src/main/res/xml/automotive_app_desc.xml android-app/app/src/test/java/com/novelarrow/reader/playback/HeadlessPlaybackByIdTest.kt`.

---

## Slice 6 — Android Auto browse tree with chunked chapters and Audio Studio

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaIds.kt` | create | Stable typed ID builder/parser (`ROOT_ID`, `CONTINUE_ID`, `NOVELS_ID`, `AUDIO_STUDIO_ID`, `novelId`, `novelContinueId`, `chapterChunkId`, `chapterId`, `audioFolderId`, `audioFileId`, `parse()`) |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaLibraryProvider.kt` | create | `AutoMediaLibraryProvider` (`getRootItem`, `getChildren(parentId, page, pageSize)`, `getItem(mediaId)`, `search(query, page, pageSize)`, `buildResumptionPlaylist`) |
| `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoMediaLibraryProviderTest.kt` | create | `rootReturnsThreeTabs`, `largeNovel750Chapters_chunksIntoRangesOf100WithPinnedContinue`, `smallNovel_listsChaptersDirectly`, `pagination_respectsPageAndPageSize`, `audioStudio_listsFoldersAndTracks`, `emptyLibrary_returnsEmptyList` |

**Edit instructions**

1. Create `AutoMediaIds.kt` defining unambiguous prefix-based media IDs:
   - `ROOT_ID = "root"`
   - `TAB_CONTINUE = "tab_continue"`
   - `TAB_NOVELS = "tab_novels"`
   - `TAB_AUDIO_STUDIO = "tab_audio_studio"`
   - `NOVEL_PREFIX = "novel:"`, `NOVEL_CONTINUE_PREFIX = "novel_continue:"`, `CHUNK_PREFIX = "chunk:"` (`chunk:<novelId>:<startIdx>:<endIdx>`), `CHAPTER_PREFIX = "chapter:"` (`chapter:<novelId>:<chapterId>`), `AUDIO_FOLDER_PREFIX = "audio_folder:"`, `AUDIO_FILE_PREFIX = "audio_file:"`.
   - `sealed class ParsedAutoMediaId` + `fun parse(mediaId: String): ParsedAutoMediaId`.
2. Create `AutoMediaLibraryProvider.kt` (depends on `Context`, `LibraryRepository`, `AudioLibraryScanner` provider lambda for easy unit testing):
   - `const val CHAPTER_CHUNK_SIZE = 100`.
   - `getRootItem()`: browsable `MediaItem` with `ROOT_ID`, title `"BookReader"`, `MEDIA_TYPE_FOLDER_MIXED`.
   - `getChildren(ROOT_ID, ...)`: returns 3 browsable folders:
     1. `TAB_CONTINUE` (`"Continue Listening"`, `isPlayable = false`, `isBrowsable = true`)
     2. `TAB_NOVELS` (`"Novels"`, `isPlayable = false`, `isBrowsable = true`)
     3. `TAB_AUDIO_STUDIO` (`"Audio Studio"`, `isPlayable = false`, `isBrowsable = true`)
   - `getChildren(TAB_CONTINUE, ...)`: returns 1 playable `MediaItem` for `lastActiveNovelId` (or first active novel) showing `"Continue: <Novel Title>"` and subtitle `"Ch. X/Y"`, or empty list if library is empty.
   - `getChildren(TAB_NOVELS, page, pageSize)`: returns paginated active novels (sorted `lastUpdated DESC`) with `chapterCount` in subtitle (`"750 chapters • Ch. 12/750"`).
   - `getChildren(novel:<id>, page, pageSize)`: always pins `novel_continue:<id>` (`"Continue: Ch. X"`, playable) first on page 0. If `novel.chapterCount <= 100`, returns direct playable chapters (`chapter:<novelId>:<chapterId>`); if `novel.chapterCount > 100`, returns browsable chunk folders (`chunk:<novelId>:0:99` → `"Chapters 1–100"`, `100:199` → `"Chapters 101–200"`, …, clamping `endIdx` to `chapterCount - 1`).
   - `getChildren(chunk:<novelId>:<start>:<end>, page, pageSize)`: loads only the slice via `libraryRepository.getChaptersRange(novelId, start, end - start + 1)` and paginates with `(page, pageSize)`.
   - `getChildren(TAB_AUDIO_STUDIO, page, pageSize)` & `getChildren(audio_folder:<name>, page, pageSize)`: delegates to `AudioLibraryScanner.scan(context)` and returns playable `MediaItem`s with `file.canonicalPath` encoded safely in `audio_file:<path>`.
   - `search(query, page, pageSize)`: returns playable matches across `libraryRepository.searchNovels(query)`, `libraryRepository.searchChapters(query)`, and Audio Studio MP3 file names.
   - Use `AppLogger.w` / `AppLogger.e` on any lookup/parse failure; never return null items inside lists.
3. Create `AutoMediaLibraryProviderTest.kt` covering all 6 test cases listed in the table.

**Do not touch**

- `NovelAudioPlaybackService.kt` or `MediaSessionPlayerDelegate.kt` (Slice 7 wires the provider in).
- Any file under `ui/` or `data/repository/`.

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.playback.AutoMediaLibraryProviderTest"
```

Pass when: exit code `0`, all 6 tests in `AutoMediaLibraryProviderTest` pass with 0 failures.

**Line cap and boundaries**

- `AutoMediaIds.kt`: ~95 lines. `AutoMediaLibraryProvider.kt`: ~285 lines. `AutoMediaLibraryProviderTest.kt`: ~195 lines.
- Layer: `playback` may import `data.repository`, `data.export.AudioLibraryScanner`, `data.model`, `util.AppLogger`; must not import `ui.*`.

**Context Sync and rollback**

- Sync: none (batched into Slice 8).
- Rollback: `rm -f android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaIds.kt android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaLibraryProvider.kt android-app/app/src/test/java/com/novelarrow/reader/playback/AutoMediaLibraryProviderTest.kt`.

---

## Slice 7 — Android Auto session callback, voice search, resumption, and custom actions

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaLibraryCallback.kt` | create | `AutoMediaLibraryCallback` implementing `MediaLibrarySession.Callback`: `onConnect`, `onGetLibraryRoot`, `onGetChildren`, `onGetItem`, `onAddMediaItems`, `onSetMediaItems`, `onSearch`, `onGetSearchResult`, `onPlaybackResumption`, `onCustomCommand`, `onMediaButtonEvent` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt` | edit | Wire `AutoMediaLibraryProvider` + `AutoMediaLibraryCallback` into `MediaLibrarySession.Builder`, add custom layout `CommandButton`s (`-1 ¶`, `+1 ¶`, Speed cycle) |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/MediaSessionPlayerDelegate.kt` | edit | Expose reusable `handleCustomAction(...)` and `buildAvailableSessionCommands()` helpers shared with `AutoMediaLibraryCallback` |
| `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoMediaLibraryCallbackTest.kt` | create | `customCommands_includeParagraphStepAndSpeedCycle`, `parseSpeedAction_cyclesExpectedRates`, `mediaIdDispatch_handlesNovelContinueChapterAndAudioFile` |

**Edit instructions**

1. In `MediaSessionPlayerDelegate.kt`, add `const val ACTION_CYCLE_SPEED = "com.novelarrow.reader.CYCLE_SPEED"` helper constant (or on `NovelAudioPlaybackService.companion`) and extract `fun buildAvailableSessionCommands(): SessionCommands` (adding `ACTION_CYCLE_SPEED`) and `fun dispatchCustomAction(action: String, ...)`.
2. Create `AutoMediaLibraryCallback.kt` (extending `MediaLibrarySession.Callback`) running all repository/scanner calls on `CoroutineScope(SupervisorJob() + Dispatchers.IO)` and returning `ListenableFuture` via a small `futureFromSuspend` helper (using `SettableFuture` or Guava `Futures.immediateFuture` wrapped safely with `AppLogger.e` on errors):
   - `onConnect`: accept connection with `buildAvailableSessionCommands()` and `DEFAULT_LIBRARY_COMMANDS`.
   - `onGetLibraryRoot`: return `LibraryResult.ofItem(provider.getRootItem(), params)`.
   - `onGetChildren(session, browser, parentId, page, pageSize, params)`: return `LibraryResult.ofItemList(provider.getChildren(parentId, page, pageSize), params)`.
   - `onGetItem`: return `LibraryResult.ofItem(item, params)` or `LibraryResult.ofError(RESULT_ERROR_INVALID_STATE)`.
   - `onAddMediaItems` / `onSetMediaItems`: inspect `AutoMediaIds.parse(item.mediaId)`:
     - `Chapter(novelId, chapterId)` → `AudioPlaybackCoordinator.playNovelChapterById(novelId, chapterId, autoPlay = true)`
     - `NovelContinue(novelId)` → `AudioPlaybackCoordinator.playNovelChapterById(novelId, null, autoPlay = true)`
     - `AudioFile(path)` → `AudioPlaybackCoordinator.playAudioFile(File(path))`
   - `onSearch`: compute matches via `provider.search(query, 0, 50)`, call `session.notifySearchResultChanged(browser, query, total, params)`.
   - `onGetSearchResult`: return `LibraryResult.ofItemList(provider.search(query, page, pageSize), params)`.
   - `onPlaybackResumption`: call `AudioPlaybackCoordinator.restoreLastHearingSession(autoPlay = true)` and return `MediaSession.MediaItemsWithStartPosition` with the active/resumed item.
   - `onCustomCommand`: handle `ACTION_PREV_PARA`, `ACTION_NEXT_PARA`, `ACTION_CYCLE_SPEED` (calling `AudioPlaybackCoordinator.cycleSpeechRate()`), plus existing `PLAY`/`PAUSE`/`STOP`/`PREV_CHAP`/`NEXT_CHAP`.
   - `onMediaButtonEvent`: reuse existing hardware button handling safely.
3. In `NovelAudioPlaybackService.kt`, build `customLayout` with 3 `CommandButton`s (`-1 ¶` → `ACTION_PREV_PARA`, `+1 ¶` → `ACTION_NEXT_PARA`, `Speed` → `ACTION_CYCLE_SPEED`) and attach `AutoMediaLibraryCallback` + `AutoMediaLibraryProvider` to `MediaLibrarySession.Builder`.
4. Create `AutoMediaLibraryCallbackTest.kt` verifying custom commands list, speed cycle action wiring, and `AutoMediaIds` dispatch mapping.

**Do not touch**

- `TelephonyAudioInterruptionCoordinator.kt`, `AudioCueManager.kt`, `ui/`.

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.playback.*" && ./gradlew assembleDebug
```

Pass when: both Gradle tasks exit `0` and all `playback.*` tests (including `AutoMediaLibraryCallbackTest`) pass with 0 failures.

**Line cap and boundaries**

- `AutoMediaLibraryCallback.kt`: ~240 lines. `NovelAudioPlaybackService.kt`: ~475 lines (<= 500). `MediaSessionPlayerDelegate.kt`: ~330 lines. `AutoMediaLibraryCallbackTest.kt`: ~140 lines.
- Layer: `playback` only; must not import `ui.*`.

**Context Sync and rollback**

- Sync: none (batched into Slice 8).
- Rollback: `git checkout -- android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt android-app/app/src/main/java/com/novelarrow/reader/playback/MediaSessionPlayerDelegate.kt && rm -f android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaLibraryCallback.kt android-app/app/src/test/java/com/novelarrow/reader/playback/AutoMediaLibraryCallbackTest.kt`.

---

## Slice 8 — Context sync, version bump to 4.7.0, and full verification

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/build.gradle.kts` | edit | `versionCode = 60`, fallback `appVersionName` `"4.7.0"` |
| `.github/workflows/release.yml` | edit | `DATE_TAG="v4.7.0"`, `APP_VERSION_NAME: "4.7.0"`, `-PappVersionName=4.7.0`, `name: BookReader v4.7.0 (Stable)`, release `body` |
| `android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt` | edit | `getInstalledVersionName()` fallback `"4.7.0"` (lines 377 & 380) |
| `android-app/CONTEXT.md` | edit | Update `NovelAudioPlaybackService` to `MediaLibraryService`, Room DB to schema v2 (`dirSignature`), add `BackgroundPersistenceQueue` & `DirectoryFingerprint` notes |
| `icm/_rules/11-stack-adapters.md` | edit | Update Room schema to `v2`, current version reference to `4.7.0` (`versionCode = 60`) |
| `icm/docs/history.md` | edit | Prepend shipped row for `2026-12-21` performance optimization & Android Auto (`v4.7.0`) |

**Edit instructions**

1. Update version synchronously across all 3 canonical files (`59` → `60`, `"4.6.1"` → `"4.7.0"`): `android-app/app/build.gradle.kts`, `.github/workflows/release.yml` (add concise v4.7.0 release notes above v4.6.1), and `AppUpdateManager.kt` (both fallback strings in `getInstalledVersionName()`). Keep `signingConfig = signingConfigs.getByName("release")` intact on BOTH `debug` and `release`.
2. Update `android-app/CONTEXT.md`, `icm/_rules/11-stack-adapters.md`, and `icm/docs/history.md` to reflect Room v2, delta scanning, off-lock persistence, and Android Auto `MediaLibraryService`.
3. Run the full test suite, debug build, and all three ICM checks from repository root.

**Do not touch**

- `android-app/app/keystore/release.keystore` or any `signingConfigs` block.
- Any pre-existing legacy >500-line file outside Slices 1–7.

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest && ./gradlew assembleDebug && cd .. && \
python3 -I icm/_tools/links.py && \
python3 -I icm/_tools/check_caps.py --skip assets --skip source && \
python3 -I icm/_tools/check_icm.py
```

Pass when: Gradle unit tests and `assembleDebug` exit `0`, `links.py` reports `0 broken`, `check_icm.py` reports `0 violations`, and `check_caps.py` reports zero violations on any new or edited file (only the 16 pre-existing untouched legacy `.kt` files may appear).

**Line cap and boundaries**

- `android-app/CONTEXT.md`: < 80 lines. `icm/_rules/11-stack-adapters.md`: < 200 lines. `build.gradle.kts`: 150 lines. `AppUpdateManager.kt`: 497 lines (<= 500).

**Context Sync and rollback**

- Sync: `android-app/CONTEXT.md`, `icm/_rules/11-stack-adapters.md`, `icm/docs/history.md` (and archive run during `04-verify` to `icm/_archive/runs/YYYY-MM-DD-perf-optimization-and-android-auto/`).
- Rollback: `git checkout -- android-app/app/build.gradle.kts .github/workflows/release.yml android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt android-app/CONTEXT.md icm/_rules/11-stack-adapters.md icm/docs/history.md`.

---

## Final gated step (irreversible — fresh explicit approval required)

- [x] Bump version to `4.7.0` (`versionCode = 60`), archive run to `icm/_archive/runs/`, commit all verified changes, and push to `origin main` (triggers `.github/workflows/release.yml` release publish).

## Risks

- **Room migration v1 → v2**: If a column mismatch occurred, existing libraries would fail to open. Mitigated by `ALTER TABLE` with `DEFAULT ''`, preserving existing data, and automated `DatabaseMigrationV1ToV2Test` verification.
- **Directory fingerprint false-negative on FAT32/SAF timestamp granularity**: Some external filesystems have 1–2 s timestamp resolution. Mitigated by including `fileCount` AND `nameHash` alongside `maxLastModified`, plus keeping manual "Refresh Folders" wired to `forceFullRescan = true`.
- **Android Auto cold-start audio focus**: Starting `NovelAudioPlaybackService` without `MainActivity` must not fight with `ExoPlayer` focus handling. Mitigated by `handleAudioFocus = false` on `ExoPlayer` so `TelephonyAudioInterruptionCoordinator` stays the single audio focus owner.
- **Pre-existing `CoordinatorPlaybackNavigator.kt` line count (492 lines)**: Placing `playNovelChapterById` directly inside it would breach the 500-line cap. Mitigated in Slice 5 by putting the logic in `CoordinatorSessionRestorer.kt` with a thin forwarder.
- **Android Auto `Unknown sources` testing requirement**: Sideloaded APKs signed with `release.keystore` require enabling "Unknown sources" inside Android Auto Developer Settings on device or Desktop Head Unit (DHU) for manual testing.
