# Specification — Media3 crash fix, scan/toolbar/TTS fixes, clean reading card with rain/thunder animation, and 48h error/crash logs

Status: approved 2026-12-22

## Goal

Fix the fatal Media3 `PlayerInfo.Builder.build()` `IllegalStateException` crash and the delta-scan, duplicate-refresh, quick-toolbar, and TTS voice-reset bugs observed in v4.8.0 debug logs (SM-F946B / Android 17 and Pixel 5 / Android 14). Remove the overlapping title/subtitle overlays on the mobile media control card and Android Auto Now Playing card (including the top-left header colliding with the Android Auto app icon badge), add 5 selectable non-obscuring ambient animation themes (plus `Static (Off)`) on the media card artwork while actively reading via TTS — configurable from Settings — persist error and fatal crash logs across restarts for 48 hours, and ship the verified update as v4.9.0 (`versionCode = 62`) on `main`.

## Requirements

1. **R1 — Media3 crash fix (`AutoForwardingPlayer` listener consistency):**
   `AutoForwardingPlayer` must intercept `addListener` / `removeListener` with its own forwarding wrapper so callbacks emitted by `basePlayer` (`SilenceMediaSource`) — specifically `onTimelineChanged`, `onMediaItemTransition`, `onPositionDiscontinuity`, `onMediaMetadataChanged`, `onPlaylistMetadataChanged`, `onPlaybackParametersChanged`, and `onEvents` — always present `AutoForwardingPlayer`'s consistent `currentTimeline` and bounded `currentMediaItemIndex` (`timeline.isEmpty || mediaItemIndex < timeline.windowCount`), eliminating the `PlayerInfo$Builder.build()` `IllegalStateException` crash.

2. **R2 — Case-insensitive root dedup & multi-root delta-scan fix:**
   Deduplicate NovelReader roots and novel subfolders across `BackupRestoreManager.getNovelReaderRoots`, `WebNovelDownloadHandler`, and `FolderProgressSync` using filesystem identity (`Os.stat` `(st_dev, st_ino)` with canonical/lowercase path fallback on shared storage) so `novelreader` and `NovelReader` on Android FUSE are treated as one directory. Group candidate directories per normalized novel key in `WebNovelDownloadHandler.scanDownloadedWebNovelsWithDelta` and compute a single combined deterministic `dirSignature` across all candidate directories for that novel so unchanged novels are skipped (`0 changed`) without re-reading `.progress.json` or rewriting Room.

3. **R3 — Prevent concurrent duplicate scans on startup/resume:**
   Coalesce/serialize concurrent `forceFullRescan = false` web-novel scans in `WebNovelDownloadHandler` so overlapping callers share or skip redundant work instead of running in parallel. Record `lastResumeRefreshTimeMs` in `ReaderViewModel.loadInitialLibrary()` when the initial scan starts so an immediate `onAppResumed()` does not launch a second simultaneous scan.

4. **R4 — Toolbar FGS & TTS voice-reset cleanup:**
   In `QuickToolbarNotificationManager.updateToolbar`, avoid dispatching `startForegroundService` when `QuickToolbarForegroundService` is already active in the foreground. In `QuickToolbarForegroundService`, cache the `SettingsRepository` reference and deduplicate identical rendered notification states to avoid redundant SystemUI updates. In `TtsManager.setVoiceByName(null)`, skip redundant default-voice resets and debug log spam when `activeCustomVoice` is already `null`.

5. **R5 — Remove overlapping title/subtitle on mobile & Android Auto views:**
   When `isTtsReading == true` (3-paragraph artwork card active):
   - Set `MediaMetadata` `title` / `displayTitle` and notification `contentTitle` to zero-width space (`"\u200B"`) — non-blank so SystemUI `MediaDataManager` does not fall back to the app name — and clear `artist`, `subtitle`, `albumTitle`, `contentText`, and `subText` to `""`.
   - Remove the top-left chapter header text drawn inside `AutoParagraphArtworkRenderer` that collided with the Android Auto app icon badge (seen in `media_1797966997893_1d524e08.jpg`) and mobile media control overlay (seen in `media_1797966794183_8116d29c.jpg`).
   - Preserve normal title/artist/subtitle metadata for `AUDIO_FILE` and idle (`NONE`) states.

6. **R6 — 5 selectable non-obscuring media-card animation themes while actively reading:**
   Scope is strictly the mobile & Android Auto media card artwork (NOT the in-app Compose reader). Provide 5 ambient themes plus `NONE` via `MediaCardAnimationTheme`: `RAIN_THUNDER` (`Rain & Thunder`, default), `SNOWFALL` (`Snowfall`), `FIREFLIES` (`Fireflies`), `STARLIGHT` (`Starlight`), `EMBERS` (`Embers`), and `NONE` (`Static (Off)`). Persist the selection in `ReaderSettings.mediaCardAnimationTheme`, expose a `MediaCardAnimationPickerCard` picker under `APPEARANCE` in `GlobalSettingsScreen`, and apply changes live during active playback. When `isPlaying && isTtsReading && theme != NONE`, run a lightweight ~2 FPS (~500 ms interval) animation loop in `ServicePlaybackStateCoordinator` that composites the selected theme's background glow/effects strictly behind the cached transparent text-and-card layer and subtle low-alpha foreground particles above it without obscuring text, pushing updated `MediaMetadata` artwork and notification large icon without calling `onTimelineChanged` or `exoPlayer.seekTo`. Cancel immediately on pause, stop, switch to `AUDIO_FILE`, or service destroy, and restore a clean static card when paused.

7. **R7 — 48-hour persistent error & crash logs:**
   Persist all `LogLevel.ERROR` entries (including `AppErrorBus` errors) and uncaught crashes (`ReaderApplication.setupCrashHandler`, flushed synchronously before chaining to `defaultHandler`) to an on-disk 48-hour rolling store inside `context.filesDir`. Keep `DEBUG`, `INFO`, and `WARN` entries in memory for 60 minutes only. Retain persisted error/crash entries for 48 hours across app restarts and even after `latest_crash.txt` recovery dialog dismissal. Load and prune entries older than 48 hours on `AppLogger.initialize(applicationContext)`. Display date+time in `DevLogsScreen` and `AppLogger.formatForExport`, and clear persisted error/crash logs when the user taps Clear Logs.

8. **R8 — Version bump, Context Sync, archive, and push to `main`:**
   Bump all three version sources synchronously from `4.8.0` (`versionCode = 61`) to `4.9.0` (`versionCode = 62`): `android-app/app/build.gradle.kts`, `.github/workflows/release.yml`, and `android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt`. Update owning `CONTEXT.md` files and run archive, verify all checks, and push to `origin/main` after verification and approval.

## Edge cases

- **Empty or transitioning timelines:** Switching between `READER`, `BROWSER`, `AUDIO_FILE`, and `NONE` while `ExoPlayer` emits `onTimelineChanged` or `onPositionDiscontinuity` must never yield `mediaItemIndex >= timeline.windowCount` when the timeline is non-empty.
- **Filesystem casing & JVM tests:** Android FUSE shared storage is case-insensitive (`novelreader` and `NovelReader` resolve to the same inode), whereas Linux JVM unit test environments are case-sensitive; filesystem-identity dedup must degrade cleanly when `Os.stat` is unavailable or returns distinct inodes.
- **Concurrent scans & force rescan:** A `forceFullRescan = true` request must still run even while or after a coalesced `forceFullRescan = false` scan runs.
- **Persistent 48h log robustness:** Rapid consecutive crashes, partial/corrupted JSON/lines on disk, missing file on first install, and entries exactly at the 48h cutoff must not throw or crash startup.
- **Rain/thunder animation lifecycle & RTL legibility:** Rapid paragraph changes, pause/resume bursts, and `onDestroy()` must cleanly cancel the animation job with no leaked coroutines or stale frames overwriting a newer paragraph or paused static card. Rain/flash opacity must keep both LTR and RTL paragraph text legible.
- **`AUDIO_FILE` & idle states:** Non-TTS playback and idle sessions must retain their real title/artist/subtitle metadata and show no rain overlay.
- **Backward compatibility:** Existing `.progress.json`, Room schema v2, and settings files remain unchanged with zero migrations required.

## Affected layers

- `data.model` (`Models.kt`)
- `data.backup` (`BackupRestoreManager`)
- `data.repository` (`WebNovelDownloadHandler`, `FolderProgressSync`, `FileIdentityDeduplicator`, `SettingsRepository`)
- `playback` (`AutoForwardingListener`, `AutoForwardingPlayer`, `AutoParagraphAnimationOverlay`, `AutoParagraphArtworkRenderer`, `PlaybackNotificationBuilder`, `ServicePlaybackStateCoordinator`, `NovelAudioPlaybackService`, `QuickToolbarNotificationManager`, `QuickToolbarForegroundService`, `CoordinatorVoiceEngine`)
- `ui.reader` (`ReaderViewModel`, `ReaderSettingsDelegate`)
- `ui.settings` (`GlobalSettingsScreen`, `MediaCardAnimationPickerCard`)
- `ui.about` (`DevLogsScreen`)
- `util` (`AppLogger`, `PersistentErrorLogStore`)
- App root (`ReaderApplication`, `AppNavHost`)
- Release/versioning & docs (`android-app/app/build.gradle.kts`, `.github/workflows/release.yml`, `AppUpdateManager.kt`, `android-app/CONTEXT.md`, `icm/_rules/11-stack-adapters.md`, `icm/docs/history.md`)

## Out of scope

- In-app Compose `ReaderContentView` rain/thunder canvas animation (confirmed out of scope by user: media card only).
- Room database schema migrations or changes.
- Persisting `DEBUG`, `INFO`, or `WARN` logs to disk.
- Altering Android Auto browse tree structure or playback speed controls.

## Acceptance

- `cd android-app && ./gradlew testDebugUnitTest` passes (exit 0) with new/updated unit tests covering R1–R7.
- `cd android-app && ./gradlew assembleDebug assembleRelease` succeeds (exit 0) with permanent `release.keystore` signing.
- `python3 -I icm/_tools/links.py`, `python3 -I icm/_tools/check_caps.py --skip assets --skip source`, and `python3 -I icm/_tools/check_icm.py --require-clean-specs` (post-archive) all pass (exit 0).
- On-device / visual verification confirms clean mobile & Android Auto text cards without overlapping titles, subtle rain + occasional thunder while actively reading (static when paused), zero `PlayerInfo.Builder.build()` crashes, `0 changed` on unchanged delta scans, and 48h persistence of errors/crashes in Developer Logs across restarts.
