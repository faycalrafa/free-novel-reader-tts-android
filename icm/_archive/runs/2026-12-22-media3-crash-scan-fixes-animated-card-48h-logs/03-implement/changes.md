## Slice 1 — Fix Media3 crash, toolbar churn, and TTS voice reset

- Files changed:
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoForwardingListener.kt` (created)
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoForwardingPlayer.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/QuickToolbarForegroundService.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/QuickToolbarNotificationManager.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorVoiceEngine.kt` (edited)
  - `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoParagraphTimelineIntegrationTest.kt` (edited)
- Tests added:
  - `basePlayerTimelineCallback_forwardsParagraphTimelineWithConsistentIndex`
  - `notifyMetadataOnlyChanged_emitsMetadataWithoutTimelineChanged`
  - `coordinatorVoiceEngine_skipsRedundantDefaultVoiceReset`
- Deviations: none. Added `CoordinatorVoiceEngine.Companion.shouldApplyVoice` as noted in Slice 1 step 7 so voice-dedup is unit-tested without altering `TtsManager.kt`.


## Slice 2 — Fix root dedup, multi-root delta scan, and concurrent scans

- Files changed:
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/FileIdentityDeduplicator.kt` (created)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/backup/BackupRestoreManager.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/FolderProgressSync.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/WebNovelDownloadHandler.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt` (edited)
  - `android-app/app/src/test/java/com/novelarrow/reader/data/repository/WebNovelDeltaScanDedupTest.kt` (created)
- Tests added:
  - `fileIdentityDeduplicator_deduplicatesSymlinksAndDuplicates`
  - `scanDownloadedWebNovelsWithDelta_skipsUnchangedMultiRootNovel`
  - `scanDownloadedWebNovelsWithDelta_coalescesConcurrentNonForcedScans`
- Deviations:
  - `FileIdentityDeduplicator.identityKey` checks `st.st_ino != 0L` before returning `"ino:..."`, falling back to canonical path key when inode is `0` (e.g., Robolectric/virtual filesystems where different dirs return stub `st_ino == 0`). Also logs stat/canonical errors with `AppLogger.d` to avoid silent catches.
  - `WebNovelDownloadHandler` adds `@Volatile private var completedScanEpoch: Long = 0L` alongside `lastCompletedScanMs` so a sequential call arriving within the same millisecond as a completed scan is not falsely coalesced.


## Slice 3 — Add 5 media-card animation themes, Settings picker, and title removal

- Files changed:
  - `android-app/app/src/main/java/com/novelarrow/reader/data/model/Models.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/repository/SettingsRepository.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/delegate/ReaderSettingsDelegate.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/settings/MediaCardAnimationPickerCard.kt` (created)
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/settings/GlobalSettingsScreen.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/AppNavHost.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphAnimationOverlay.kt` (created)
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphArtworkRenderer.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/PlaybackNotificationBuilder.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/ServicePlaybackStateCoordinator.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt` (edited)
  - `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoParagraphArtworkRendererTest.kt` (edited)
- Tests added:
  - `renderAnimatedFrame_allThemesProduceValid512JpegsAndDistinctFromStatic`
  - `rainThunder_isThunderFrameFollowsPeriodicWindow`
  - `invisibleMediaTitle_isNonBlankZeroWidthSpace`
- Deviations: none. Extracted `buildNotification(...)` helper in `ServicePlaybackStateCoordinator.kt` to keep the file at 440 lines (under the 500-line cap).


## Slice 4 — Add 48-hour persistent error and crash logs

- Files changed:
  - `android-app/app/src/main/java/com/novelarrow/reader/util/PersistentErrorLogStore.kt` (created)
  - `android-app/app/src/main/java/com/novelarrow/reader/util/AppLogger.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/ReaderApplication.kt` (edited)
  - `android-app/app/src/main/java/com/novelarrow/reader/ui/about/DevLogsScreen.kt` (edited)
  - `android-app/app/src/test/java/com/novelarrow/reader/util/PersistentErrorLogStoreTest.kt` (created)
- Tests added:
  - `loadAndPrune_retains47hEntryAndDrops49hEntry`
  - `loadAndPrune_skipsMalformedJsonLinesSafely`
  - `appLoggerPurgeAndCap_retainsOldErrorsWhileDroppingOldDebug`
  - `clear_removesPersistedFileEntries`
- Deviations: none. Added Robolectric SDK 33 runner on `PersistentErrorLogStoreTest` so `android.util.Log.w` works when skipping malformed JSON lines, and logged `fd.sync()` failures via `android.util.Log.w` to avoid silent catches.

## Slice 5 — Version bump 4.9.0, Context Sync, and checks

- Files changed:
  - `android-app/app/build.gradle.kts` (edited: fallback `"4.9.0"`, `versionCode = 62`)
  - `.github/workflows/release.yml` (edited: `DATE_TAG`, `APP_VERSION_NAME`, `-PappVersionName`, release `name`, prepended v4.9.0 `body` section; 494 lines)
  - `android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt` (edited: both `getInstalledVersionName()` fallbacks to `"4.9.0"`)
  - `android-app/CONTEXT.md` (edited: noted `AutoForwardingListener`, `AutoParagraphAnimationOverlay`, `FileIdentityDeduplicator`, and 48h `PersistentErrorLogStore`; 42 lines)
  - `icm/_rules/11-stack-adapters.md` (edited: Delivery version sources to `versionCode = 62`, `"4.9.0"`)
  - `icm/docs/history.md` (edited: prepended `2026-12-22` v4.9.0 row)
- Tests added: none (full suite `testDebugUnitTest` run).
- Deviations: none. `check_caps.py` exited 1 solely due to the 16 pre-existing legacy violations (0 new violations), so `check_icm.py` was executed separately and exited 0 (`2 archived runs, 0 violations`).
