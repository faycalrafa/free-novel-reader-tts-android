## Slice 1 — Room schema v2, targeted DAOs, and lazy per-novel cache

- Status: fail (deviation) — Slice 1 box left unchecked (`- [ ]`) in `master-plan.md`.
- Files changed:
  - `android-app/app/src/main/java/com/novelarrow/reader/data/model/Models.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/db/NovelEntity.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/db/AppDatabase.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/db/NovelDao.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/db/ChapterDao.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryStateManager.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRoomDelegate.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRepository.kt`
- Tests added:
  - `android-app/app/src/test/java/com/novelarrow/reader/data/db/DatabaseMigrationV1ToV2Test.kt`
- Deviations:
  - Adding `LibraryUpdateEvent.ProgressUpdated` to sealed class `LibraryUpdateEvent` in `LibraryRepository.kt` causes `:app:compileDebugKotlin` to fail at `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt:232:17` (`'when' expression must be exhaustive. Add the 'is ProgressUpdated' branch or an 'else' branch.`).
  - `ui/` is explicitly on Slice 1's do-not-touch list (`ReaderViewModel.kt` is scheduled for Slice 4), so stopped without editing `ReaderViewModel.kt` or omitting `ProgressUpdated`.


## Slice 1 — Room schema v2, targeted DAOs, and lazy per-novel cache (completed)

- Status: pass
- Files changed:
  - `android-app/app/src/main/java/com/novelarrow/reader/data/model/Models.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/db/NovelEntity.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/db/AppDatabase.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/db/NovelDao.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/db/ChapterDao.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryStateManager.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRoomDelegate.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRepository.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt` (added `is LibraryUpdateEvent.ProgressUpdated -> Unit` branch)
- Tests added:
  - `android-app/app/src/test/java/com/novelarrow/reader/data/db/DatabaseMigrationV1ToV2Test.kt`
- Deviations:
  - None beyond the plan-approved 1-line `ReaderViewModel.kt:232` exhaustive `when` branch.
  - Note: synchronized `LibraryStateManager.cachedDb` custom setter with `novelsCache`, `chaptersCache`, and `lastActiveNovelIdCache` (using referential equality checks) so existing callers that write `LibraryStateManager.cachedDb` directly (`ChapterMutationHandler.kt`, `WebNovelDownloadHandler.kt`) stay consistent with the lazy cache until Slice 2 refactors them.


## Slice 2 — Non-blocking background sync and targeted chapter mutations

- Status: pass
- Files changed:
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/BackgroundPersistenceQueue.kt` (created)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/FolderProgressSync.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/backup/BackupRestoreManager.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/ChapterMutationHandler.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRoomDelegate.kt`
- Tests added:
  - `android-app/app/src/test/java/com/novelarrow/reader/data/repository/ChapterMutationTargetedSyncTest.kt`
- Deviations:
  - None. (`BackgroundPersistenceQueue` exposes both `flushNow()` and `flushForTesting()` delegating to it; `ChapterMutationHandler.buildFolderProgress` maps progress and passes it into `enqueueFolderProgress` outside `dbMutex`; `LibraryRoomDelegate.saveDatabase()` routes backup through `BackgroundPersistenceQueue.enqueueLibraryBackup`.)


## Slice 3 — Directory-fingerprint scanner and non-blocking incremental resume

- Status: pass
- Files changed:
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/DirectoryFingerprint.kt` (created)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/WebNovelDownloadHandler.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/RootDirectoryScanner.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRefreshScanner.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/LibraryRepository.kt`
- Tests added:
  - `android-app/app/src/test/java/com/novelarrow/reader/data/repository/DirectoryFingerprintTest.kt`
- Deviations:
  - None. (`forceFullRescan: Boolean = false` is placed before the trailing `onProgress` lambda in `LibraryRepository.refreshAllLinkedFolders` and `refreshEntireLibrary` to preserve existing trailing-lambda call sites; `DirectoryFingerprintTest` specifies `@Config(sdk = [33])` to match the repo's Robolectric test suite.)


## Slice 4 — Offload main-thread startup I/O and optimize Compose lists

- Status: pass
- Files changed:
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/SettingsRepository.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/userscript/UserscriptRepository.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/BrowserHistoryRepository.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/DownloadHistoryRepository.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/delegate/ReaderContentLoader.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/delegate/ReaderNovelOperationsDelegate.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/components/ReaderDrawerContent.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/components/ReaderChaptersTab.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/components/ReaderNovelsTab.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/MainActivity.kt`
- Tests added:
  - `android-app/app/src/test/java/com/novelarrow/reader/ui/reader/ReaderStartupAndResumePerfTest.kt`
- Deviations:
  - None. (`ReaderStartupAndResumePerfTest` registers a test-only `TestShadowEnvironment` extending `ShadowEnvironment` for `isExternalStorageManager()` under Robolectric SDK 33; `ReaderContentLoader.syncActiveProgress` guards chapter updates on `state.currentNovel?.id == novelId` to avoid mutating another novel's chapter list.)


## Slice 5 — Android Auto manifest, MediaLibraryService upgrade, and headless playback

- Status: pass
- Files changed:
  - `android-app/app/src/main/res/xml/automotive_app_desc.xml` (created)
  - `android-app/app/src/main/AndroidManifest.xml`
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorSessionRestorer.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorPlaybackNavigator.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/AudioPlaybackCoordinator.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt`
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/MediaSessionPlayerDelegate.kt`
- Tests added:
  - `android-app/app/src/test/java/com/novelarrow/reader/playback/HeadlessPlaybackByIdTest.kt`
- Deviations:
  - None. (`NovelAudioPlaybackService` uses a placeholder `MediaLibrarySession.Callback` delegating `onConnect`/`onMediaButtonEvent`/`onCustomCommand` to `MediaSessionPlayerDelegate.createSessionCallback` until Slice 7 wires `AutoMediaLibraryCallback`; `MediaSessionPlayerDelegate.createForwardingPlayer` adds `isCarOrExternalController: () -> Boolean = { true }` so `getDeviceInfo()` defaults to `PLAYBACK_TYPE_LOCAL` unless only the local app controller is connected.)


## Slice 6 — Android Auto browse tree with chunked chapters and Audio Studio

- Status: pass
- Files changed:
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaIds.kt` (created, 124 lines)
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaLibraryProvider.kt` (created, 418 lines)
- Tests added:
  - `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoMediaLibraryProviderTest.kt` (created, 253 lines)
- Deviations:
  - None. (`AutoMediaIds` uses `URLEncoder`/`URLDecoder` UTF-8 for safe segment encoding across JVM and Android; `AutoMediaLibraryProvider` includes standalone Audio Studio MP3 files alongside folders under `TAB_AUDIO_STUDIO` and uses overflow-safe `Long` math for pagination.)

## Slice 7 — Android Auto session callback, voice search, resumption, and custom actions

- Files changed:
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/MediaSessionPlayerDelegate.kt` (added `ACTION_CYCLE_SPEED`, `buildAvailableSessionCommands()`, `buildAutoCustomLayout()`, `handleCustomAction()`, `dispatchCustomAction()`, `handleMediaButtonEvent()`, and reused them in `createSessionCallback()`; 401 lines)
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaLibraryCallback.kt` (created `MediaLibrarySession.Callback` implementing `onConnect`, `onGetLibraryRoot`, `onGetChildren`, `onGetItem`, `onAddMediaItems`, `onSetMediaItems`, `onSearch`, `onGetSearchResult`, `onPlaybackResumption`, `onCustomCommand`, `onMediaButtonEvent`, plus `futureFromSuspend` and `dispatchMediaItemId`; 289 lines)
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt` (wired `AutoMediaLibraryProvider`, `AutoMediaLibraryCallback`, and `buildAutoCustomLayout()` into `MediaLibrarySession.Builder`; removed unused inline callbacks and imports; 471 lines)
  - `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoMediaLibraryCallbackTest.kt` (created; 120 lines)
- Tests added:
  - `AutoMediaLibraryCallbackTest.customCommands_includeParagraphStepAndSpeedCycle`
  - `AutoMediaLibraryCallbackTest.parseSpeedAction_cyclesExpectedRates`
  - `AutoMediaLibraryCallbackTest.mediaIdDispatch_handlesNovelContinueChapterAndAudioFile`
- Deviations: none (`buildAutoCustomLayout()` placed in `MediaSessionPlayerDelegate.kt` to keep `NovelAudioPlaybackService.kt` comfortably below 500 lines).


## Slice 8 — Context sync, version bump to 4.7.0, and full verification

- Status: pass
- Files changed:
  - `android-app/app/build.gradle.kts` (`versionCode = 60`, fallback `"4.7.0"`; 150 lines)
  - `.github/workflows/release.yml` (`DATE_TAG="v4.7.0"`, `APP_VERSION_NAME: "4.7.0"`, `-PappVersionName=4.7.0`, `name: BookReader v4.7.0 (Stable)`, concise v4.7.0 release notes prepended above v4.6.1; 497 lines)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt` (`getInstalledVersionName()` fallbacks `"4.7.0"`; 497 lines)
  - `android-app/CONTEXT.md` (updated `NovelAudioPlaybackService` to `MediaLibraryService`, Room DB schema v2 + `dirSignature`, `BackgroundPersistenceQueue`, `DirectoryFingerprint`; 42 lines)
  - `icm/_rules/11-stack-adapters.md` (Room schema v2, version sources `4.7.0` / `versionCode = 60`; 87 lines)
  - `icm/docs/history.md` (prepended `2026-12-21` shipped row for `v4.7.0`; 10 lines)
- Tests added: none (ran full `testDebugUnitTest` suite).
- Deviations: none.
