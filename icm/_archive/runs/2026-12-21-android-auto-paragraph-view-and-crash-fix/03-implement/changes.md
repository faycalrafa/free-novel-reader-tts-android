## Slice 1 — Crash-safe `AutoForwardingPlayer`, speed icons, and callbacks

**Files changed**
- Created `android-app/app/src/main/res/drawable/ic_auto_speed_1x.xml` (24dp white `#FFFFFF` `1x` badge)
- Created `android-app/app/src/main/res/drawable/ic_auto_speed_125x.xml` (24dp white `#FFFFFF` `1.25` badge)
- Created `android-app/app/src/main/res/drawable/ic_auto_speed_15x.xml` (24dp white `#FFFFFF` `1.5x` badge)
- Created `android-app/app/src/main/res/drawable/ic_auto_speed_175x.xml` (24dp white `#FFFFFF` `1.75` badge)
- Created `android-app/app/src/main/res/drawable/ic_auto_speed_2x.xml` (24dp white `#FFFFFF` `2x` badge)
- Created `android-app/app/src/main/res/drawable/ic_auto_speed.xml` (24dp white `#FFFFFF` gauge fallback)
- Created `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphWindowTimeline.kt` (158 lines; `ParagraphQueueEntry`, `AutoParagraphWindowTimeline`, `build`, `paragraphIndexForWindow`, `formatSpeedLabel`)
- Created `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoForwardingPlayer.kt` (460 lines; playlist mutation guards, paragraph timeline overrides, speed control, guarded lifecycle calls, listener broadcast)
- Edited `android-app/app/src/main/java/com/novelarrow/reader/playback/MediaSessionPlayerDelegate.kt` (287 lines; delegates `createForwardingPlayer` to `AutoForwardingPlayer`, adds `resolveSpeedIconRes`, updates `buildAutoCustomLayout(speechRate)`, adds `buildSessionExtras`)
- Edited `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaLibraryCallback.kt` (341 lines; adds `customLayoutProvider`, wraps `onConnect`/`onGetLibraryRoot`/`onCustomCommand`/`onMediaButtonEvent` in `try/catch`, adds `dispatchOrFallback` with `searchQuery` and blank-`mediaId` session restore)
- Edited `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoMediaLibraryCallbackTest.kt` (373 lines)

**Tests added / updated**
- Updated `customCommands_includeParagraphStepAndSpeedCycle` for `[0]=ACTION_CYCLE_SPEED ("1.0x", SLOT_FORWARD_SECONDARY)`, `[1]=ACTION_PREV_PARA (SLOT_OVERFLOW)`, `[2]=ACTION_NEXT_PARA (SLOT_OVERFLOW)`
- Added `urilessAndBlankMediaItems_triggerRestoreLastSession`
- Added `searchQueryItem_usesSearchBranchInsteadOfRestoreFallback`
- Added `paragraphWindowTimeline_handlesStartMiddleEndAndSingleBounds`
- Added `autoForwardingPlayer_blocksPlaylistMutationsAndDispatchesSpeedAndTimelineSeek`

**Deviations**
- None (verified with `JAVA_HOME=/home/faycal/Android/jdk ANDROID_HOME=/home/faycal/Android/Sdk` because `JAVA_HOME` was unset in the non-interactive shell; `AutoMediaLibraryCallbackTest` tests `dispatchOrFallback` directly via `runTest` to avoid adding mocking dependencies).

## Slice 2 — Three-paragraph card renderer and window state

**Files changed**
- Created `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphArtworkRenderer.kt` (250 lines; `AutoParagraphCardInput`, `RenderedArtwork`, `AutoParagraphArtworkRenderer` with 512×512 `#0F172A` card rendering, `#1E293B`/`#38BDF8` center card, RTL support, JPEG quality 88, memoization, fallback, `clearCacheForTesting`)
- Edited `android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt` (473 lines; added `previousParagraphText` and `nextParagraphText` to `PlaybackProgress` only)
- Edited `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorPlaybackNavigator.kt` (491 lines; added `neighborText` helper and populated `previousParagraphText`/`nextParagraphText` in all 7 `playbackProgressFlow.update` calls, condensing formatting to stay `<= 498` lines)
- Edited `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorSessionRestorer.kt` (317 lines; populated `previousParagraphText`/`nextParagraphText` in all 3 `playbackProgressFlow.update` calls)
- Edited `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorVoiceEngine.kt` (181 lines; added `onSpeechRateChanged: (Float) -> Unit = {}` constructor param and invocations in `initSettings` on change, `updateSpeechRate`, and `updateTtsSettings`)
- Edited `android-app/app/src/main/java/com/novelarrow/reader/playback/AudioPlaybackCoordinator.kt` (488 lines; passed `onSpeechRateChanged = { updateServiceState() }` to `CoordinatorVoiceEngine`)
- Created `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoParagraphArtworkRendererTest.kt` (104 lines)

**Tests added / updated**
- Added `render_returns512BitmapAndNonEmptyJpegBytes`
- Added `render_identicalInputReturnsCachedInstance`
- Added `render_changingCurrentParagraphOrSpeedInvalidatesCache`
- Added `render_blankBoundariesLongParagraphAndRtlRenderSafely`

**Deviations**
- None (verified with `JAVA_HOME=/home/faycal/Android/jdk` because `JAVA_HOME` was unset in the non-interactive shell).

## Slice 3 — Wire live artwork, timeline, speed, and notification fix

**Files changed**
- Edited `android-app/app/src/main/java/com/novelarrow/reader/playback/ServicePlaybackStateCoordinator.kt` (367 lines; added `forwardingPlayerProvider`, `mainHandler`, `artworkScope`, `artworkGeneration`, `lastAppliedSpeedLabel`, `lastBuiltNotification`, live speed layout updates, 3-paragraph `MediaMetadata.description`, `AutoParagraphWindowTimeline` notifications, async memoized `AutoParagraphArtworkRenderer` rendering, guarded `postForegroundOrNotify`/`safeNotify`, `refreshNotificationIfActive`, and `release`)
- Edited `android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt` (457 lines; added `forwardingPlayer` field, wired `forwardingPlayerProvider`, `dispatchSeekToPara`/`dispatchSetSpeed`/`speechRateProvider`/`dispatchPrepareRestore`, dynamic `customLayoutProvider`, `buildSessionExtras()`, `onUpdateNotification` override without `super`, guarded `onBind`/`onStartCommand`, and `stateCoordinator.release()` + `forwardingPlayer = null` in `onDestroy`; condensed companion forwarding helpers to stay `<= 496` lines)
- Created `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoParagraphTimelineIntegrationTest.kt` (222 lines)

**Tests added / updated**
- Added `urilessPlaylistMutations_areBlockedWithoutForwarding`
- Added `paragraphWindowTimeline_handlesMiddleStartAndEnd`
- Added `queueSeekTo_dispatchesNeighborParagraphOrVirtualSeek`
- Added `speedControl_dispatchesRateAndUpdatesCustomLayoutButton`
- Added `buildSessionExtras_setsListContentStylesAndReservesSeekSlots`

**Deviations**
- None (verified with `JAVA_HOME=/home/faycal/Android/jdk ANDROID_HOME=/home/faycal/Android/Sdk` because `JAVA_HOME` was unset in the non-interactive shell).


## Slice 4 — Version bump 4.8.0, Context Sync, and checks

**Files changed**
- Edited `android-app/app/build.gradle.kts` (150 lines; bumped fallback `appVersionName` to `"4.8.0"` and `versionCode = 61`)
- Edited `.github/workflows/release.yml` (481 lines; bumped `DATE_TAG="v4.8.0"`, `APP_VERSION_NAME: "4.8.0"`, `-PappVersionName=4.8.0`, release `name: BookReader v4.8.0 (Stable)`, prepended v4.8.0 notes, trimmed legacy v3.2.0 M1–M5 section to stay `<= 495` lines)
- Edited `android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt` (497 lines; updated both `getInstalledVersionName()` fallbacks from `"4.7.0"` to `"4.8.0"`)
- Edited `android-app/CONTEXT.md` (updated `NovelAudioPlaybackService` public interface summary with `AutoParagraphArtworkRenderer`, `AutoParagraphWindowTimeline`, `AutoForwardingPlayer`, visible live Speed toggle, overflow `-1 ¶`/`+1 ¶`, and `onUpdateNotification` channel ownership)
- Edited `icm/_rules/11-stack-adapters.md` (updated Delivery version sources row to `versionCode = 61`, `"4.8.0"`)
- Edited `icm/docs/history.md` (prepended `2026-12-21` shipped row for `v4.8.0`)

**Tests added / updated**
- None (full suite of 324 unit tests + release build + ICM checks verified passing)

**Deviations**
- None (verified with `JAVA_HOME=/home/faycal/Android/jdk ANDROID_HOME=/home/faycal/Android/Sdk` because `JAVA_HOME` was unset in the non-interactive shell).