# Master plan — Media3 crash fix, scan/toolbar/TTS fixes, animated media card themes, and 48h error/crash logs

- Run slug: `media3-crash-scan-fixes-animated-card-48h-logs` (the archive folder becomes `icm/_archive/runs/2026-12-22-media3-crash-scan-fixes-animated-card-48h-logs/`)
- Spec: `icm/specs/01-spec/output/spec.md`
- Status: auto-approved 2026-12-22 (auto-proceed)

## Goal

Fix the Media3 `PlayerInfo.Builder.build()` `IllegalStateException` crash, duplicate case-insensitive root scans, concurrent startup/resume scans, redundant quick-toolbar foreground-service dispatches, and redundant TTS default-voice resets. Remove overlapping title/subtitle overlays from the mobile and Android Auto media cards, add 5 selectable non-obscuring media-card ambient animation themes (`RAIN_THUNDER`, `SNOWFALL`, `FIREFLIES`, `STARLIGHT`, `EMBERS`) plus `NONE` (`Static (Off)`) configurable in Settings, persist error and fatal crash logs for 48 hours across restarts, and release as v4.9.0 (`versionCode = 62`).

## Inputs read

- `AGENTS.md`
- `android-app/CONTEXT.md`
- `icm/_rules/02-auto-plan.md`
- `icm/_rules/07-file-size-and-boundaries.md`
- `icm/_rules/11-stack-adapters.md`
- `icm/_archive/runs/2026-12-21-android-auto-paragraph-view-and-crash-fix/03-implement/changes.md`
- `android-app/app/src/main/java/com/novelarrow/reader/playback/{AutoForwardingPlayer,AutoParagraphArtworkRenderer,AutoParagraphWindowTimeline,MediaSessionPlayerDelegate,NovelAudioPlaybackService,PlaybackNotificationBuilder,ServicePlaybackStateCoordinator,QuickToolbarForegroundService,QuickToolbarNotificationManager,CoordinatorVoiceEngine,TtsManager,AudioPlaybackCoordinator}.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/data/backup/BackupRestoreManager.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/data/repository/{WebNovelDownloadHandler,LibraryRefreshScanner,FolderProgressSync,DirectoryFingerprint,SettingsRepository}.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/data/model/Models.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/delegate/ReaderSettingsDelegate.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/ui/settings/GlobalSettingsScreen.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/ui/about/DevLogsScreen.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/util/{AppLogger,AppErrorBus}.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/{ReaderApplication,AppNavHost}.kt`
- `android-app/app/build.gradle.kts`, `.github/workflows/release.yml`, `android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt`

## Slice checklist

Executed top to bottom, one fresh subagent or session per slice (`icm/_rules/01-change-pipeline.md` §4). The executor ticks a box only after that slice's verification passes.

- [x] Slice 1 — Fix Media3 crash, toolbar churn, and TTS voice reset
- [x] Slice 2 — Fix root dedup, multi-root delta scan, and concurrent scans
- [x] Slice 3 — Add 5 media-card animation themes, Settings picker, and title removal
- [x] Slice 4 — Add 48-hour persistent error and crash logs
- [x] Slice 5 — Version bump 4.9.0, Context Sync, and checks

## Slice 1 — Fix Media3 crash, toolbar churn, and TTS voice reset

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoForwardingListener.kt` | create | `AutoForwardingListener` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoForwardingPlayer.kt` | edit | `listenerWrappers`, `addListener`, `removeListener`, `isAudioFileSource`, `isUsingParagraphTimeline`, `notifyMetadataOnlyChanged`, `getCurrentMediaItemIndex`, `getCurrentWindowIndex`, `getCurrentPeriodIndex` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/QuickToolbarForegroundService.kt` | edit | `isForegroundRunning`, `settingsRepo`, `lastRenderedStateKey`, `onCreate`, `onStartCommand`, `onDestroy`, `updateForegroundNotification`, `buildToolbarNotification` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/QuickToolbarNotificationManager.kt` | edit | `updateToolbar` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorVoiceEngine.kt` | edit | `hasAppliedVoice`, `lastAppliedVoiceName`, `applyTtsSettings`, `stopVoicePreview`, `switchTtsEngine` |
| `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoParagraphTimelineIntegrationTest.kt` | edit | `basePlayerTimelineCallback_forwardsParagraphTimelineWithConsistentIndex`, `notifyMetadataOnlyChanged_emitsMetadataWithoutTimelineChanged`, `coordinatorVoiceEngine_skipsRedundantDefaultVoiceReset` |

**Edit instructions**

1. Create `AutoForwardingListener.kt` defining `internal class AutoForwardingListener(private val owner: AutoForwardingPlayer, private val delegate: Player.Listener) : Player.Listener` annotated with `@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)`:
   - `onTimelineChanged(timeline: Timeline, reason: Int)`: call `delegate.onTimelineChanged(if (owner.isUsingParagraphTimeline()) owner.currentTimeline else timeline, reason)`.
   - `onMediaItemTransition(mediaItem: MediaItem?, reason: Int)`: call `delegate.onMediaItemTransition(if (owner.isUsingParagraphTimeline()) owner.currentMediaItem else mediaItem, reason)`.
   - `onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int)`: return immediately without calling `delegate` when `owner.isUsingParagraphTimeline()`; otherwise call `delegate.onPositionDiscontinuity(oldPosition, newPosition, reason)`.
   - `onMediaMetadataChanged(mediaMetadata: MediaMetadata)`: call `delegate.onMediaMetadataChanged(if (!owner.isAudioFileSource()) owner.mediaMetadata else mediaMetadata)`.
   - `onPlaylistMetadataChanged(mediaMetadata: MediaMetadata)`: call `delegate.onPlaylistMetadataChanged(if (!owner.isAudioFileSource()) owner.mediaMetadata else mediaMetadata)`.
   - `onPlaybackParametersChanged(playbackParameters: PlaybackParameters)`: call `delegate.onPlaybackParametersChanged(if (!owner.isAudioFileSource()) owner.playbackParameters else playbackParameters)`.
   - `onEvents(player: Player, events: Player.Events)`: call `delegate.onEvents(owner, events)`.
   - Forward `onPlaybackStateChanged`, `onPlayWhenReadyChanged`, `onIsPlayingChanged`, `onRepeatModeChanged`, `onShuffleModeEnabledChanged`, `onPlayerError`, `onPlayerErrorChanged`, `onAvailableCommandsChanged`, `onAudioAttributesChanged`, `onVolumeChanged`, `onDeviceInfoChanged`, `onDeviceVolumeChanged`, `onIsLoadingChanged`, and `onRenderedFirstFrame` directly to `delegate`.
2. In `AutoForwardingPlayer.kt`:
   - Add `private val listenerWrappers = java.util.concurrent.ConcurrentHashMap<Player.Listener, AutoForwardingListener>()`.
   - In `addListener(listener: Player.Listener)`: add `listener` to `sessionListeners`, create or reuse `val wrapper = listenerWrappers.computeIfAbsent(listener) { AutoForwardingListener(this, it) }`, and call `basePlayer.addListener(wrapper)` instead of `super.addListener(listener)`.
   - In `removeListener(listener: Player.Listener)`: remove `listener` from `sessionListeners`, remove `val wrapper = listenerWrappers.remove(listener)`, and if `wrapper != null` call `basePlayer.removeListener(wrapper)` instead of `super.removeListener(listener)`.
   - Add `internal fun isAudioFileSource(): Boolean = isAudioFile()` and `internal fun isUsingParagraphTimeline(): Boolean = !isAudioFile() && paragraphTimeline != null`.
   - Add `internal fun notifyMetadataOnlyChanged(metadata: MediaMetadata)`: iterate `sessionListeners` calling `listener.onMediaMetadataChanged(metadata)` and `listener.onPlaylistMetadataChanged(metadata)` inside `try/catch (e: Exception)` logging with `AppLogger.w(TAG, "Metadata listener notification failed: ${e.message}", e)`. Do not call `onTimelineChanged`.
   - Add helper `private fun clampedIndex(raw: Int): Int`: read `val tl = currentTimeline`; return `if (tl.isEmpty) 0 else raw.coerceIn(0, tl.windowCount - 1)`. Use `clampedIndex(...)` in `getCurrentMediaItemIndex()`, `getCurrentWindowIndex()`, and `getCurrentPeriodIndex()` for both the paragraph-timeline branch (`tl.activeWindowIndex`) and the `super` branch.
3. In `QuickToolbarForegroundService.kt`:
   - Add `@Volatile var isForegroundRunning: Boolean = false` in `companion object`.
   - Add `private lateinit var settingsRepo: SettingsRepository` and `private var lastRenderedStateKey: String? = null`. Initialize `settingsRepo = SettingsRepository(applicationContext)` in `onCreate()` and reuse it in `onCreate()`, `onStartCommand()`, `updateForegroundNotification()`, and `buildToolbarNotification()` instead of constructing `SettingsRepository(applicationContext)` on each call.
   - In `updateForegroundNotification()`: when `!toolbarSettings.enabled`, set `isForegroundActive = false`, `isForegroundRunning = false`, `lastRenderedStateKey = null`, then `stopForeground(STOP_FOREGROUND_REMOVE)` and `stopSelf()`. When enabled, compute `val stateKey = "$toolbarSettings|${AudioPlaybackCoordinator.isPlayingState.value}|$progressText|$speedText|$sleepTimerText"` (using `formatChapterProgress`, `formatSpeed`, `AudioPlaybackCoordinator.formatSleepTimerForNotification()`). If `isForegroundActive && stateKey == lastRenderedStateKey`, return early without rebuilding/posting the notification. After `startForeground(...)`, set both `isForegroundActive = true` and `isForegroundRunning = true`; after `notify(...)`, store `lastRenderedStateKey = stateKey`.
   - In `onStartCommand()`: on `ACTION_STOP` and disabled `ACTION_RESTORE_TOOLBAR`, set `isForegroundRunning = false` and `lastRenderedStateKey = null`. On enabled `ACTION_RESTORE_TOOLBAR`, set `lastRenderedStateKey = null` before calling `updateForegroundNotification()`. In `onDestroy()`, set `isForegroundRunning = false` and `lastRenderedStateKey = null`.
4. In `QuickToolbarNotificationManager.kt`, `updateToolbar(context)`: if `toolbarSettings.enabled && QuickToolbarForegroundService.isForegroundRunning`, return immediately without calling `ContextCompat.startForegroundService`.
5. In `CoordinatorVoiceEngine.kt`:
   - Add `private var hasAppliedVoice: Boolean = false` and `private var lastAppliedVoiceName: String? = null`.
   - In `applyTtsSettings()`: only invoke `tts.setVoiceByName(currentVoiceName)` when `!hasAppliedVoice || currentVoiceName != lastAppliedVoiceName`; then set `hasAppliedVoice = true` and `lastAppliedVoiceName = currentVoiceName`.
   - In `stopVoicePreview()`, set `hasAppliedVoice = false` before `applyTtsSettings()`.
   - In `switchTtsEngine(...)` success branch, set `hasAppliedVoice = false` before `applyTtsSettings()`.
6. Edge case: when `basePlayer` emits `onTimelineChanged` with a 1-window `SilenceMediaSource` timeline while `paragraphTimeline` has 3 windows and `activeWindowIndex = 1`, `AutoForwardingListener` passes the 3-window `paragraphTimeline` so `forwarding.currentMediaItemIndex < receivedTimeline.windowCount` holds (`1 < 3`).
7. Tests in `AutoParagraphTimelineIntegrationTest.kt`:
   - `basePlayerTimelineCallback_forwardsParagraphTimelineWithConsistentIndex`: capture the `Player.Listener` registered on `basePlayer`, set a 3-entry `AutoParagraphWindowTimeline` with `activeWindowIndex = 1`, trigger `capturedListener.onTimelineChanged(Timeline.EMPTY, Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED)` and `capturedListener.onPositionDiscontinuity(...)`, assert the delegate received the 3-window timeline (`windowCount == 3`), `forwarding.currentMediaItemIndex < receivedTimeline.windowCount`, and `onPositionDiscontinuity` was suppressed.
   - `notifyMetadataOnlyChanged_emitsMetadataWithoutTimelineChanged`: attach a listener, invoke `forwarding.notifyMetadataOnlyChanged(newMeta)`, assert `onMediaMetadataChanged` and `onPlaylistMetadataChanged` fired once with `newMeta` and `onTimelineChanged` fired 0 times.
   - `coordinatorVoiceEngine_skipsRedundantDefaultVoiceReset`: verify `applyTtsSettings()` calls `setVoiceByName(null)` only once across consecutive calls while `currentVoiceName` stays `null`, and calls again after `stopVoicePreview()`. (Add an `internal constructor` or pass a `TtsManager` subclass/fake? Note: `TtsManager` is not `open`, so test voice-dedup via a small `internal fun shouldApplyVoice(hasApplied: Boolean, last: String?, next: String?): Boolean` helper on `CoordinatorVoiceEngine.Companion` AND verify `applyTtsSettings` calls it.)

**Do not touch**

- `android-app/app/src/main/java/com/novelarrow/reader/playback/TtsManager.kt` — legacy 543-line file; keep untouched.
- `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphWindowTimeline.kt` — timeline construction already valid.

**Verification**

```bash
JAVA_HOME=/home/faycal/Android/jdk ANDROID_HOME=/home/faycal/Android/Sdk bash -c 'cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.playback.AutoParagraphTimelineIntegrationTest" --tests "com.novelarrow.reader.playback.QuickToolbarFormattingTest"'
```

Pass when: exit code 0 and all tests in both classes pass (`BUILD SUCCESSFUL`).

**Line cap and boundaries**

- `AutoForwardingListener.kt`: ~115 lines (cap 500). No split needed.
- `AutoForwardingPlayer.kt`: ~485 lines (cap 500). No split needed.
- `QuickToolbarForegroundService.kt`: ~448 lines (cap 500). No split needed.
- `QuickToolbarNotificationManager.kt`: ~66 lines (cap 500). No split needed.
- `CoordinatorVoiceEngine.kt`: ~198 lines (cap 500). No split needed.
- `AutoParagraphTimelineIntegrationTest.kt`: ~310 lines (cap 500). No split needed.
- Layer: `playback` files may import `android.*`, `androidx.media3.*`, `com.novelarrow.reader.data.*`, `com.novelarrow.reader.util.*`; must not import `com.novelarrow.reader.ui.*`.

**Context Sync and rollback**

- Sync: none in this slice (batched into Slice 5).
- Rollback: `rm -f android-app/app/src/main/java/com/novelarrow/reader/playback/AutoForwardingListener.kt && git checkout -- android-app/app/src/main/java/com/novelarrow/reader/playback/AutoForwardingPlayer.kt android-app/app/src/main/java/com/novelarrow/reader/playback/QuickToolbarForegroundService.kt android-app/app/src/main/java/com/novelarrow/reader/playback/QuickToolbarNotificationManager.kt android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorVoiceEngine.kt android-app/app/src/test/java/com/novelarrow/reader/playback/AutoParagraphTimelineIntegrationTest.kt`.

## Slice 2 — Fix root dedup, multi-root delta scan, and concurrent scans

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/FileIdentityDeduplicator.kt` | create | `FileIdentityDeduplicator` (`identityKey`, `deduplicateDirectories`) |
| `android-app/app/src/main/java/com/novelarrow/reader/data/backup/BackupRestoreManager.kt` | edit | `getNovelReaderRoots` |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/FolderProgressSync.kt` | edit | `readFolderProgress`, `writeFolderProgress` |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/WebNovelDownloadHandler.kt` | edit | `scanMutex`, `lastCompletedScanMs`, `scanDownloadedWebNovelsWithDelta` |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt` | edit | `loadInitialLibrary` |
| `android-app/app/src/test/java/com/novelarrow/reader/data/repository/WebNovelDeltaScanDedupTest.kt` | create | `WebNovelDeltaScanDedupTest` |

**Edit instructions**

1. Create `FileIdentityDeduplicator.kt` with `internal object FileIdentityDeduplicator`:
   - `fun identityKey(file: File): String`: if `file.exists()`, attempt `val st = android.system.Os.stat(file.absolutePath)` and return `"ino:${st.st_dev}:${st.st_ino}"` (catch `Throwable` and fall back to path key); for non-existing files or stat failure, resolve `val canonical = try { file.canonicalPath } catch (_: Exception) { file.absolutePath }`, and if `canonical.startsWith("/storage/") || canonical.startsWith("/sdcard/")` return `"path:${canonical.lowercase(Locale.ROOT)}"` else return `"path:$canonical"`.
   - `fun deduplicateDirectories(dirs: List<File>): List<File>`: preserve first-seen order using a `LinkedHashSet<String>` of `identityKey(dir)`.
2. In `BackupRestoreManager.getNovelReaderRoots(context)`: change `return roots.distinctBy { it.absolutePath }` to `return FileIdentityDeduplicator.deduplicateDirectories(roots)`. (Add import for `com.novelarrow.reader.data.repository.FileIdentityDeduplicator`.)
3. In `FolderProgressSync.kt`: replace both occurrences of `candidateDirs.distinctBy { it.absolutePath }` (in `readFolderProgress` and `writeFolderProgress`) with `FileIdentityDeduplicator.deduplicateDirectories(candidateDirs)`.
4. In `WebNovelDownloadHandler.kt`:
   - Add `private val scanMutex = Mutex()` and `@Volatile private var lastCompletedScanMs: Long = 0L` (import `kotlinx.coroutines.sync.Mutex`).
   - In `scanDownloadedWebNovelsWithDelta(forceFullRescan: Boolean)`:
     - Capture `val callStartMs = System.currentTimeMillis()`.
     - Wrap the body inside `scanMutex.withLock { ... }`.
     - Immediately after acquiring `scanMutex`: snapshot `currentNovels` under `LibraryStateManager.dbMutex.withLock`. If `!forceFullRescan && lastCompletedScanMs >= callStartMs`, return `Pair(currentNovels.filter { !it.isArchived }, 0)`.
     - Deduplicate `rootCandidates` with `FileIdentityDeduplicator.deduplicateDirectories(rootCandidates)`.
     - Collect candidate subdirectories across all roots into `val novelDirsByNorm = LinkedHashMap<String, MutableList<File>>()`, skipping `archive` and dot-prefixed dirs, and deduplicating each subdir globally using `seenDirKeys.add(FileIdentityDeduplicator.identityKey(sub))`. Key each group by `NovelDeduplicator.normalizeForMatching(sub.name)`.
     - For each `(normKey, dirs)` in `novelDirsByNorm`:
       - Compute `val sortedDirs = dirs.sortedBy { it.absolutePath.lowercase(Locale.ROOT) }`.
       - Compute `val combinedSig = sortedDirs.joinToString(";") { "${it.absolutePath}=${DirectoryFingerprint.computeLocal(it)}" }`.
       - Resolve `dirTitle = sortedDirs.first().name`, `safeTitle = WebNovelDownloader.sanitizeFileName(dirTitle)`, `novelId = "web_novel_${safeTitle}"`.
       - Find `existingDbNovel` matching `novelId`, `normKey`, or any `dir.absolutePath` in `sortedDirs` (with or without `file://`).
       - If `!forceFullRescan && existingDbNovel != null && existingDbNovel.dirSignature.isNotBlank() && existingDbNovel.dirSignature == combinedSig`, increment `skippedCount++` and `continue` (no `.progress.json` read, no Room write).
       - Otherwise, scan all `dir` in `sortedDirs`: collect chapter files across all dirs (skipping duplicate filenames across dirs), read `FolderProgressSync.readFolderProgress` once per dir that contains `.progress.json` (select the `NovelFolderProgress` with the highest `lastUpdated`), merge/deduplicate chapters with `NovelDeduplicator.deduplicateChapters` + `NaturalOrderComparator`, and store `dirSignature = combinedSig` on the resulting `Novel`.
     - Update `lastCompletedScanMs = System.currentTimeMillis()` before returning from `scanMutex.withLock` (including when `changedList.isEmpty()`).
5. In `ReaderViewModel.loadInitialLibrary()`: immediately before `viewModelScope.launch { libraryRepository.scanDownloadedWebNovels(forceFullRescan = false) }`, set `lastResumeRefreshTimeMs = System.currentTimeMillis()` so an immediate `onAppResumed()` is debounced and does not run a concurrent duplicate scan.
6. Edge case: a `forceFullRescan = true` call arriving while a `forceFullRescan = false` call holds `scanMutex` waits on `scanMutex` and still executes its full rescan because the early-return check is gated by `!forceFullRescan`.
7. Create `WebNovelDeltaScanDedupTest.kt` (Robolectric SDK 33, `tempDir` via JUnit `TemporaryFolder`):
   - `fileIdentityDeduplicator_deduplicatesSymlinksAndDuplicates`: verifies symlink pointing to same dir collapses to 1 entry and non-existent case-variant `/storage/emulated/0/Download/novelreader` vs `NovelReader` collapses to 1 entry.
   - `scanDownloadedWebNovelsWithDelta_skipsUnchangedMultiRootNovel`: places chapters for the same novel in two distinct root folders, verifies first scan returns `changed == 1`, second scan with `forceFullRescan = false` returns `changed == 0` with no Room save, and adding a chapter in the second root makes the third scan return `changed == 1`.
   - `scanDownloadedWebNovelsWithDelta_coalescesConcurrentNonForcedScans`: launches two concurrent `forceFullRescan = false` calls and asserts at least one returns `changed == 0` without double-scanning.

**Do not touch**

- `android-app/app/src/main/java/com/novelarrow/reader/data/repository/DirectoryFingerprint.kt` — per-directory hash logic stays unchanged.
- `android-app/app/src/main/java/com/novelarrow/reader/data/db/AppDatabase.kt` — no Room schema change.

**Verification**

```bash
JAVA_HOME=/home/faycal/Android/jdk ANDROID_HOME=/home/faycal/Android/Sdk bash -c 'cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.data.repository.WebNovelDeltaScanDedupTest" --tests "com.novelarrow.reader.data.repository.DirectoryFingerprintTest" --tests "com.novelarrow.reader.data.backup.BackupRestoreManagerTest"'
```

Pass when: exit code 0 and all tests pass (`BUILD SUCCESSFUL`).

**Line cap and boundaries**

- `FileIdentityDeduplicator.kt`: ~55 lines (cap 500). No split needed.
- `BackupRestoreManager.kt`: ~435 lines (cap 500). No split needed.
- `FolderProgressSync.kt`: ~200 lines (cap 500). No split needed.
- `WebNovelDownloadHandler.kt`: ~470 lines (cap 500). No split needed (move helper into `FileIdentityDeduplicator` if nearing 490).
- `ReaderViewModel.kt`: ~471 lines (cap 500). No split needed.
- `WebNovelDeltaScanDedupTest.kt`: ~170 lines (cap 500). No split needed.
- Layer: `data.repository` and `data.backup` may import `data.model`, `data.db`, `data.util`, `util`; must not import `playback` or `ui.*`.

**Context Sync and rollback**

- Sync: none in this slice (batched into Slice 5).
- Rollback: `rm -f android-app/app/src/main/java/com/novelarrow/reader/data/repository/FileIdentityDeduplicator.kt android-app/app/src/test/java/com/novelarrow/reader/data/repository/WebNovelDeltaScanDedupTest.kt && git checkout -- android-app/app/src/main/java/com/novelarrow/reader/data/backup/BackupRestoreManager.kt android-app/app/src/main/java/com/novelarrow/reader/data/repository/FolderProgressSync.kt android-app/app/src/main/java/com/novelarrow/reader/data/repository/WebNovelDownloadHandler.kt android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt`.

## Slice 3 — Add 5 media-card animation themes, Settings picker, and title removal

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/java/com/novelarrow/reader/data/model/Models.kt` | edit | `MediaCardAnimationTheme`, `ReaderSettings.mediaCardAnimationTheme` |
| `android-app/app/src/main/java/com/novelarrow/reader/data/repository/SettingsRepository.kt` | edit | `setMediaCardAnimationTheme` |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/delegate/ReaderSettingsDelegate.kt` | edit | `updateMediaCardAnimationTheme` |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt` | edit | `updateMediaCardAnimationTheme` |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/settings/MediaCardAnimationPickerCard.kt` | create | `MediaCardAnimationPickerCard` |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/settings/GlobalSettingsScreen.kt` | edit | `GlobalSettingsScreen` |
| `android-app/app/src/main/java/com/novelarrow/reader/AppNavHost.kt` | edit | `GlobalSettingsScreen` call site |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphAnimationOverlay.kt` | create | `MediaCardPalette`, `AutoParagraphAnimationOverlay` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphArtworkRenderer.kt` | edit | `AutoParagraphCardInput.animationTheme`, `render`, `renderAnimatedFrame`, `getOrBuildTextLayer` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/PlaybackNotificationBuilder.kt` | edit | `buildForegroundNotification(..., hideOverlayTitles: Boolean = false)` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/ServicePlaybackStateCoordinator.kt` | edit | `INVISIBLE_MEDIA_TITLE`, `animationJob`, `updatePlaybackState`, `startOrRestartAnimation`, `stopAnimation`, `refreshAnimationTheme`, `release` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt` | edit | `refreshMediaCardAnimation` |
| `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoParagraphArtworkRendererTest.kt` | edit | animation theme, thunder frame, header removal, and invisible title tests |

**Edit instructions**

1. In `Models.kt`: add `@Serializable enum class MediaCardAnimationTheme(val label: String, val emoji: String) { RAIN_THUNDER("Rain & Thunder", "⛈️"), SNOWFALL("Snowfall", "❄️"), FIREFLIES("Fireflies", "✨"), STARLIGHT("Starlight", "🌌"), EMBERS("Embers", "🔥"), NONE("Static (Off)", "🚫") }`, and add `val mediaCardAnimationTheme: MediaCardAnimationTheme = MediaCardAnimationTheme.RAIN_THUNDER` to `ReaderSettings` (default keeps existing JSON backward compatible).
2. In `SettingsRepository.kt`: add `suspend fun setMediaCardAnimationTheme(theme: MediaCardAnimationTheme) = updateSettings { it.copy(mediaCardAnimationTheme = theme) }`.
3. In `ReaderSettingsDelegate.kt`: add `fun updateMediaCardAnimationTheme(theme: MediaCardAnimationTheme)` launching on `scope` to call `settingsRepository.setMediaCardAnimationTheme(theme)` and then `NovelAudioPlaybackService.instance?.refreshMediaCardAnimation()`. Expose `fun updateMediaCardAnimationTheme(theme: MediaCardAnimationTheme) = settingsDelegate.updateMediaCardAnimationTheme(theme)` in `ReaderViewModel.kt`.
4. Create `MediaCardAnimationPickerCard.kt`: `@OptIn(ExperimentalLayoutApi::class) @Composable fun MediaCardAnimationPickerCard(selectedTheme: MediaCardAnimationTheme, onSelectTheme: (MediaCardAnimationTheme) -> Unit)` inside a `Card` matching `GlobalSettingsScreen`'s App Theme card (`RoundedCornerShape(16.dp)`, `surfaceVariant.copy(alpha = 0.5f)`). Title: `"Media Card Animation"`, subtitle: `"Ambient animation on mobile & Android Auto reading cards while playing"`. Render `MediaCardAnimationTheme.entries` in a `FlowRow` of `FilterChip` items (or bordered `Surface` chips with `semantics { contentDescription = "${theme.label} media card animation" }`), highlighting the selected chip with `primaryContainer` / `primary` border.
5. In `GlobalSettingsScreen.kt`: add parameters `currentMediaCardTheme: MediaCardAnimationTheme = MediaCardAnimationTheme.RAIN_THUNDER` and `onMediaCardThemeChange: (MediaCardAnimationTheme) -> Unit = {}`. Place `Spacer(Modifier.height(12.dp))` and `MediaCardAnimationPickerCard(selectedTheme = currentMediaCardTheme, onSelectTheme = onMediaCardThemeChange)` immediately below the App Theme `Card` in the `APPEARANCE` section. In `AppNavHost.kt`, pass `currentMediaCardTheme = uiState.settings.mediaCardAnimationTheme` and `onMediaCardThemeChange = { viewModel.updateMediaCardAnimationTheme(it) }` to `GlobalSettingsScreen`.
6. Create `AutoParagraphAnimationOverlay.kt`:
   - `internal data class MediaCardPalette(val bgColor: Int, val cardFillColor: Int, val accentColor: Int, val dividerColor: Int, val headerColor: Int, val mutedTextColor: Int, val currentTextColor: Int)`.
   - `internal object AutoParagraphAnimationOverlay`:
     - `fun paletteFor(theme: MediaCardAnimationTheme): MediaCardPalette`:
       - `RAIN_THUNDER` / `NONE`: `#0F172A`, `#1E293B`, `#38BDF8`, `#1E293B`, `#94A3B8`, `#7C8CA3`, `#F8FAFC`
       - `SNOWFALL`: `#0C1929`, `#162942`, `#BAE6FD`, `#1E3A5F`, `#93C5FD`, `#8AA6C4`, `#F8FAFC`
       - `FIREFLIES`: `#0B1A16`, `#142B24`, `#A3E635`, `#1D3B31`, `#86EFAC`, `#7FA697`, `#F7FEE7`
       - `STARLIGHT`: `#0E0F24`, `#1A1D3D`, `#C4B5FD`, `#272B54`, `#A5B4FC`, `#8B8EB5`, `#F5F3FF`
       - `EMBERS`: `#1A0F0D`, `#2D1915`, `#FB923C`, `#3F221C`, `#FDBA74`, `#A8897E`, `#FFF7ED`
     - `fun isThunderFrame(frameIndex: Int): Boolean = (frameIndex.mod(18)) in 14..15` (peak flash on mod 14, softer afterglow on mod 15; ~9 s cycle at 500 ms interval).
     - `fun drawBackgroundLayer(canvas: Canvas, sizePx: Int, theme: MediaCardAnimationTheme, frameIndex: Int)`:
       - `RAIN_THUNDER`: when `frameIndex.mod(18) == 14`, draw full-canvas soft blue-white flash (`alpha = 46`, `#DBEAFE`) and a thin jagged corner lightning bolt in the top-right margin (`x = 410..495, y = 10..165`, `#E0F2FE`, `strokeWidth = 3f`, `alpha = 180`); when `== 15`, draw softer afterglow (`alpha = 20`, `#BFDBFE`).
       - `STARLIGHT`: subtle purple/indigo radial corner glow and on `frameIndex.mod(16) == 9` a faint diagonal shooting star streak along the top-right margin (`y = 14..115`, `alpha = 120`).
       - `EMBERS`: subtle warm bottom-edge radial gradient glow (`#EA580C`, pulsing `alpha = 28..42`) strictly behind the card.
       - `SNOWFALL` / `FIREFLIES` / `NONE`: no-op.
     - `fun drawForegroundLayer(canvas: Canvas, sizePx: Int, theme: MediaCardAnimationTheme, frameIndex: Int)`: deterministic pseudo-random particle arrays so frames animate smoothly with zero allocations of `Random` per call:
       - `RAIN_THUNDER`: 36 slanted translucent rain streaks (`dx = -8f, dy = 24f`, `#CBD5E1`, `alpha = 48..75`, `strokeWidth = 1.6f`) advancing downward across frames.
       - `SNOWFALL`: 28 small circular snowflakes (`radius = 2f..4.2f`, `#E0F2FE`, `alpha = 55..85`) drifting downward with sinusoidal horizontal sway.
       - `FIREFLIES`: 18 soft glowing orbs confined primarily to outer margins and top/bottom gutters (avoiding center card interior) with pulsing alpha (`alpha = 45..110`, `#D9F99D` core + outer halo `alpha = 24`).
       - `STARLIGHT`: 26 tiny twinkling stars (`radius = 1.2f..2.6f`, `#E9D5FF`/`#FFFFFF`, `alpha = 40..95`) oscillating brightness across frames.
       - `EMBERS`: 22 tiny warm sparks (`radius = 1.6f..3.2f`, `#FB923C`/`#FDE047`, `alpha = 50..90`) drifting upward from the bottom edge with gentle sway.
       - `NONE`: no-op.
7. In `AutoParagraphArtworkRenderer.kt`:
   - Add `val animationTheme: MediaCardAnimationTheme = MediaCardAnimationTheme.RAIN_THUNDER` to `AutoParagraphCardInput`.
   - Remove the top-left chapter header text drawing block and top divider line (`drawLine(..., 48f, ...)`), shifting the top muted zone to `zoneTop = 26f, zoneBottom = 154f` so the Android Auto app icon badge never overlaps text.
   - Cache a transparent-background text-and-card bitmap (`lastTextLayer: Bitmap?`) keyed by `AutoParagraphCardInput` via `private fun getOrBuildTextLayer(input: AutoParagraphCardInput): Bitmap`.
   - `render(input)`: fill `Canvas(bitmap)` with `palette.bgColor`, draw `textLayer`, compress JPEG quality `88`, cache in `lastArtwork`.
   - Add `fun renderAnimatedFrame(input: AutoParagraphCardInput, frameIndex: Int): RenderedArtwork`: get `textLayer` (under `try/catch` falling back to `renderFallback()`), fill `Canvas(bitmap)` with `palette.bgColor`, call `AutoParagraphAnimationOverlay.drawBackgroundLayer(...)`, draw `textLayer`, call `AutoParagraphAnimationOverlay.drawForegroundLayer(...)`, compress JPEG quality `80`.
   - Clear `lastTextLayer = null` inside `clearCacheForTesting()`.
8. In `PlaybackNotificationBuilder.kt`: add `hideOverlayTitles: Boolean = false` parameter to `buildForegroundNotification(...)`. When `hideOverlayTitles` is `true`, set `.setContentTitle("\u200B").setContentText("").setSubText("")`; otherwise keep existing `chapterTitle` / `novelTitle` / `progressText`.
9. In `ServicePlaybackStateCoordinator.kt`:
   - Add `internal const val INVISIBLE_MEDIA_TITLE = "\u200B"` in a `companion object`.
   - Add `private var animationJob: Job? = null`, `private var lastAnimationInput: AutoParagraphCardInput? = null`, `private var lastAnimationIsPlaying = false`, `private var lastAnimationHideTitles = false`, `private var lastAnimationDescription: String? = null`, `private var lastAnimationSpeechRate = 1.0f`, `private var lastAnimationFrameIndex = 0`.
   - Read `val animTheme = AudioPlaybackCoordinator.settingsRepository?.getSettings()?.mediaCardAnimationTheme ?: MediaCardAnimationTheme.RAIN_THUNDER`.
   - Pass `animationTheme = animTheme` into `AutoParagraphCardInput(...)`.
   - In `buildMetadata(artworkBytes, description)`: when `isTtsReading` is `true`, set `title = INVISIBLE_MEDIA_TITLE`, `displayTitle = INVISIBLE_MEDIA_TITLE`, `artist = ""`, `albumTitle = ""`, `subtitle = ""`; when `false` (`AUDIO_FILE` or idle), keep real `chapterTitle` / `novelTitle` / `paragraphProgress`.
   - Pass `hideOverlayTitles = isTtsReading` to every `PlaybackNotificationBuilder.buildForegroundNotification(...)` call inside `updatePlaybackState` and `refreshNotificationIfActive`.
   - Save the latest animation context and call `startOrRestartAnimation(cardInput, isPlaying, isTtsReading, animTheme, descriptionText, speechRate, manager)` after static card rendering completes:
     - Cancel existing `animationJob` first.
     - If `!isPlaying || !isTtsReading || animTheme == MediaCardAnimationTheme.NONE || cardInput == null`, return (leaving the clean static card visible).
     - Launch `animationJob = artworkScope.launch`: loop with `var frame = 0`, `delay(500L)` between frames; render `AutoParagraphArtworkRenderer.renderAnimatedFrame(cardInput, frame++)`; check `isActive`; post to `mainHandler` checking `animationJob?.isActive == true`, build `frameMeta` with updated `jpegBytes`, call `onMetadataUpdated(frameMeta)`, call `forwardingPlayerProvider()?.notifyMetadataOnlyChanged(frameMeta)` (never `onTimelineChanged` or `exoPlayer.seekTo`), rebuild notification with `hideOverlayTitles = true` and `coverBitmap = rendered.bitmap`, assign `lastBuiltNotification`, and call `safeNotify(manager, frameNotification)` if `isForegroundServiceStarted`.
   - Add `fun refreshAnimationTheme()` (runs on `mainHandler`): reads updated `mediaCardAnimationTheme` from `AudioPlaybackCoordinator.settingsRepository`, cancels `animationJob`, updates `lastAnimationInput?.copy(animationTheme = newTheme)`, renders fresh static card immediately, and restarts animation if `lastAnimationIsPlaying && newTheme != MediaCardAnimationTheme.NONE`.
   - Call `stopAnimation()` inside `release()` and `stopServicePlayback()`.
10. In `NovelAudioPlaybackService.kt`: add `fun refreshMediaCardAnimation() = stateCoordinator.refreshAnimationTheme()`.
11. Edge case: rapid paragraph switches cancel `animationJob` and bump `artworkGeneration`, preventing stale frames from overwriting newer paragraph text.
12. Tests in `AutoParagraphArtworkRendererTest.kt`:
    - `renderAnimatedFrame_allThemesProduceValid512JpegsAndDistinctFromStatic`: iterates all `MediaCardAnimationTheme.entries`, asserts 512×512 bitmap, valid JPEG header `0xFF 0xD8`, and for non-`NONE` themes asserts thunder/active frame JPEG bytes differ from static `render(input)`.
    - `rainThunder_isThunderFrameFollowsPeriodicWindow`: asserts `isThunderFrame(14)` and `isThunderFrame(15)` are `true` and `isThunderFrame(0)` is `false`.
    - `invisibleMediaTitle_isNonBlankZeroWidthSpace`: asserts `ServicePlaybackStateCoordinator.INVISIBLE_MEDIA_TITLE.isNotEmpty()` and equals `"\u200B"`.

**Do not touch**

- `android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderContentView.kt` — user explicitly asked for animation on the media card only.
- `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaLibraryProvider.kt` — browse tree stays unchanged.

**Verification**

```bash
JAVA_HOME=/home/faycal/Android/jdk ANDROID_HOME=/home/faycal/Android/Sdk bash -c 'cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.playback.AutoParagraphArtworkRendererTest" --tests "com.novelarrow.reader.playback.AutoParagraphTimelineIntegrationTest"'
```

Pass when: exit code 0 and all tests in both classes pass (`BUILD SUCCESSFUL`).

**Line cap and boundaries**

- `Models.kt`: ~365 lines (cap 500). No split needed.
- `SettingsRepository.kt`: ~412 lines (cap 500). No split needed.
- `ReaderSettingsDelegate.kt`: ~360 lines (cap 500). No split needed.
- `ReaderViewModel.kt`: ~473 lines (cap 500). No split needed.
- `MediaCardAnimationPickerCard.kt`: ~115 lines (cap 500). No split needed.
- `GlobalSettingsScreen.kt`: ~445 lines (cap 500). No split needed.
- `AppNavHost.kt`: ~352 lines (cap 500). No split needed.
- `AutoParagraphAnimationOverlay.kt`: ~265 lines (cap 500). No split needed.
- `AutoParagraphArtworkRenderer.kt`: ~275 lines (cap 500). No split needed.
- `PlaybackNotificationBuilder.kt`: ~212 lines (cap 500). No split needed.
- `ServicePlaybackStateCoordinator.kt`: ~430 lines (cap 500). No split needed.
- `NovelAudioPlaybackService.kt`: ~460 lines (cap 500). No split needed.
- `AutoParagraphArtworkRendererTest.kt`: ~170 lines (cap 500). No split needed.
- Layer: `data.model` imports nothing outward; `ui.settings` may import `data.model` and Compose only; `playback` must not import `ui.*`.

**Context Sync and rollback**

- Sync: none in this slice (batched into Slice 5).
- Rollback: `rm -f android-app/app/src/main/java/com/novelarrow/reader/ui/settings/MediaCardAnimationPickerCard.kt android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphAnimationOverlay.kt && git checkout -- android-app/app/src/main/java/com/novelarrow/reader/data/model/Models.kt android-app/app/src/main/java/com/novelarrow/reader/data/repository/SettingsRepository.kt android-app/app/src/main/java/com/novelarrow/reader/ui/reader/delegate/ReaderSettingsDelegate.kt android-app/app/src/main/java/com/novelarrow/reader/ui/reader/ReaderViewModel.kt android-app/app/src/main/java/com/novelarrow/reader/ui/settings/GlobalSettingsScreen.kt android-app/app/src/main/java/com/novelarrow/reader/AppNavHost.kt android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphArtworkRenderer.kt android-app/app/src/main/java/com/novelarrow/reader/playback/PlaybackNotificationBuilder.kt android-app/app/src/main/java/com/novelarrow/reader/playback/ServicePlaybackStateCoordinator.kt android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt android-app/app/src/test/java/com/novelarrow/reader/playback/AutoParagraphArtworkRendererTest.kt`.

## Slice 4 — Add 48-hour persistent error and crash logs

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/java/com/novelarrow/reader/util/PersistentErrorLogStore.kt` | create | `PersistedErrorEntry`, `PersistentErrorLogStore` |
| `android-app/app/src/main/java/com/novelarrow/reader/util/AppLogger.kt` | edit | `ERROR_RETENTION_WINDOW_MS`, `timeFormat`, `initialize`, `record`, `recordFatalCrashSync`, `clear`, `formatForExport`, `purgeAndCap` |
| `android-app/app/src/main/java/com/novelarrow/reader/ReaderApplication.kt` | edit | `onCreate`, `setupCrashHandler` |
| `android-app/app/src/main/java/com/novelarrow/reader/ui/about/DevLogsScreen.kt` | edit | subtitle and empty-state copy |
| `android-app/app/src/test/java/com/novelarrow/reader/util/PersistentErrorLogStoreTest.kt` | create | `PersistentErrorLogStoreTest` |

**Edit instructions**

1. Create `PersistentErrorLogStore.kt`:
   - `@Serializable internal data class PersistedErrorEntry(val timestampMillis: Long, val tag: String, val message: String, val stackTrace: String? = null, val isCrash: Boolean = false)`.
   - `internal object PersistentErrorLogStore`:
     - `const val RETENTION_48H_MS = 48L * 60L * 60L * 1000L`
     - `const val MAX_PERSISTED_ERRORS = 500`
     - `private const val FILE_NAME = "error_crash_logs_48h.jsonl"`
     - `private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }`
     - `private val lock = Any()`
     - `@Volatile private var logFile: File? = null`
     - `fun init(filesDir: File)` sets `logFile = File(filesDir, FILE_NAME)`.
     - `fun loadAndPrune(nowMillis: Long = System.currentTimeMillis()): List<PersistedErrorEntry>`: synchronized on `lock`; reads non-blank lines, decodes each via `json.decodeFromString<PersistedErrorEntry>` skipping malformed lines cleanly, filters `timestampMillis >= nowMillis - RETENTION_48H_MS`, sorts descending by `timestampMillis`, takes `MAX_PERSISTED_ERRORS`, rewrites the file atomically (write temp file then rename, or direct write fallback) if any lines were pruned or malformed, returns the pruned list.
     - `fun appendSync(entry: PersistedErrorEntry)`: synchronized on `lock`; ensures parent dir exists, appends `json.encodeToString(entry) + "\n"` using `FileOutputStream(file, true)` with `flush()` and `fd.sync()` inside `try/catch` (logging failures only via `android.util.Log.e` to avoid recursion into `AppLogger`).
     - `fun clear()`: synchronized on `lock`; deletes `logFile` if it exists.
2. In `AppLogger.kt`:
   - Keep `RETENTION_WINDOW_MS = 60 * 60 * 1000L` for `DEBUG`/`INFO`/`WARN`; add `const val ERROR_RETENTION_WINDOW_MS = PersistentErrorLogStore.RETENTION_48H_MS` and `private const val MAX_PERSISTED_ERRORS = PersistentErrorLogStore.MAX_PERSISTED_ERRORS`.
   - Replace shared `SimpleDateFormat` field with `private fun formatTime(timestampMillis: Long): String = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date(timestampMillis))` (thread-safe and shows date + time).
   - Add `private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())` and `@Volatile private var initialized = false`.
   - Add `fun initialize(context: Context)`: calls `PersistentErrorLogStore.init(context.filesDir)`. If `!initialized`, sets `initialized = true` and launches on `ioScope` to run `val persisted = PersistentErrorLogStore.loadAndPrune()`, maps each entry to `LogItem(id = idCounter.incrementAndGet(), timestampMillis = e.timestampMillis, timeFormatted = formatTime(e.timestampMillis), level = LogLevel.ERROR, tag = e.tag, message = e.message, stackTrace = e.stackTrace)`, and merges into `_logsState` sorted newest-first without duplicating `(timestampMillis, tag, message)`.
   - Add helper `internal fun purgeAndCap(items: List<LogItem>, nowMillis: Long): List<LogItem>`: retains `LogLevel.ERROR` entries with `timestampMillis >= nowMillis - ERROR_RETENTION_WINDOW_MS` (up to `MAX_PERSISTED_ERRORS`) and non-error entries with `timestampMillis >= nowMillis - RETENTION_WINDOW_MS` (total capped at `MAX_LOGS` while prioritizing kept errors).
   - In `record(...)`: use `purgeAndCap(listOf(item) + current, now)`. If `level == LogLevel.ERROR`, persist asynchronously via `ioScope.launch { PersistentErrorLogStore.appendSync(PersistedErrorEntry(now, tag, message, stackStr, isCrash = false)) }`.
   - Add `fun recordFatalCrashSync(tag: String, message: String, throwable: Throwable)`: builds `LogItem` with `LogLevel.ERROR`, calls `PersistentErrorLogStore.appendSync(PersistedErrorEntry(now, tag, message, stackStr, isCrash = true))` synchronously on the calling thread, and updates `_logsState` via `purgeAndCap`.
   - In `clear()`: clear `_logsState.value = emptyList()` and launch `ioScope.launch { PersistentErrorLogStore.clear() }`.
   - In `formatForExport(appVersion: String)`: add line `"Retention: 60m live logs | 48h persisted errors & crashes"` right after `"Total Entries: ..."`.
3. In `ReaderApplication.kt`:
   - In `onCreate()`, call `AppLogger.initialize(applicationContext)` immediately after `instance = this` and before `AppLogger.i(...)`.
   - In `setupCrashHandler()`, call `AppLogger.recordFatalCrashSync("CrashHandler", "Fatal crash on thread ${thread.name}: ${throwable.message}", throwable)` synchronously before writing `latest_crash.txt` (do NOT call `AppLogger.e` right before it, to avoid duplicate entries). Keep `latest_crash.txt` for the one-time startup crash dialog.
4. In `DevLogsScreen.kt`:
   - Replace `"Last 60m • ${filteredLogs.size}/${allLogs.size} entries"` with `"60m logs • 48h errors/crashes • ${filteredLogs.size}/${allLogs.size}"`.
   - Replace `"No logs captured in the last 60 minutes"` with `"No logs captured (60m live / 48h errors & crashes)"`.
   - Replace `"Logs are retained for 1 hour. Tap the Refresh icon above to dump system logcat."` with `"Live logs kept 1h; errors & crashes persisted 48h. Tap Refresh to dump logcat."`.
5. Edge case: malformed JSON lines in `error_crash_logs_48h.jsonl` are skipped silently and cleaned on the next rewrite without crashing startup.
6. Create `PersistentErrorLogStoreTest.kt`:
   - `loadAndPrune_retains47hEntryAndDrops49hEntry`: appends entries at `now - 49h`, `now - 47h`, and `now - 10s`; asserts `loadAndPrune(now)` returns exactly the 2 newer entries sorted newest-first.
   - `loadAndPrune_skipsMalformedJsonLinesSafely`: writes valid line + corrupt text + valid line; asserts both valid entries load without throwing.
   - `appLoggerPurgeAndCap_retainsOldErrorsWhileDroppingOldDebug`: passes 3h-old `ERROR` and 3h-old `DEBUG` items into `AppLogger.purgeAndCap`; asserts the `ERROR` is kept and the `DEBUG` is dropped.
   - `clear_removesPersistedFileEntries`: appends an entry, calls `PersistentErrorLogStore.clear()`, asserts `loadAndPrune()` returns empty list.

**Do not touch**

- `android-app/app/src/main/java/com/novelarrow/reader/util/AppErrorBus.kt` — already logs through `AppLogger.e`.

**Verification**

```bash
JAVA_HOME=/home/faycal/Android/jdk ANDROID_HOME=/home/faycal/Android/Sdk bash -c 'cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.util.PersistentErrorLogStoreTest"'
```

Pass when: exit code 0 and all 4 tests pass (`BUILD SUCCESSFUL`).

**Line cap and boundaries**

- `PersistentErrorLogStore.kt`: ~115 lines (cap 500). No split needed.
- `AppLogger.kt`: ~235 lines (cap 500). No split needed.
- `ReaderApplication.kt`: ~70 lines (cap 500). No split needed.
- `DevLogsScreen.kt`: ~452 lines (cap 500). No split needed.
- `PersistentErrorLogStoreTest.kt`: ~125 lines (cap 500). No split needed.
- Layer: `util` may import `android.*`, `kotlinx.*`, `java.*`; must not import `data.*`, `playback`, or `ui.*`.

**Context Sync and rollback**

- Sync: none in this slice (batched into Slice 5).
- Rollback: `rm -f android-app/app/src/main/java/com/novelarrow/reader/util/PersistentErrorLogStore.kt android-app/app/src/test/java/com/novelarrow/reader/util/PersistentErrorLogStoreTest.kt && git checkout -- android-app/app/src/main/java/com/novelarrow/reader/util/AppLogger.kt android-app/app/src/main/java/com/novelarrow/reader/ReaderApplication.kt android-app/app/src/main/java/com/novelarrow/reader/ui/about/DevLogsScreen.kt`.

## Slice 5 — Version bump 4.9.0, Context Sync, and checks

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/build.gradle.kts` | edit | fallback `appVersionName`, `versionCode` |
| `.github/workflows/release.yml` | edit | `DATE_TAG`, `APP_VERSION_NAME`, `-PappVersionName`, release `name` & `body` |
| `android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt` | edit | `getInstalledVersionName()` fallbacks |
| `android-app/CONTEXT.md` | edit | `## Public interfaces`, `## Data and state`, `## Invariants and gotchas` |
| `icm/_rules/11-stack-adapters.md` | edit | `## Delivery` version sources row |
| `icm/docs/history.md` | edit | prepend `2026-12-22` v4.9.0 row |

**Edit instructions**

1. In `android-app/app/build.gradle.kts`: change `.getOrElse("4.8.0")` to `.getOrElse("4.9.0")` and `versionCode = 61` to `versionCode = 62`.
2. In `.github/workflows/release.yml`: update `DATE_TAG="v4.9.0"`, `APP_VERSION_NAME: "4.9.0"`, `-PappVersionName=4.9.0`, `name: BookReader v4.9.0 (Stable)`, and prepend a concise `### BookReader v4.9.0` section covering the Media3 crash fix, delta-scan/toolbar/TTS fixes, clean mobile & Android Auto cards with 5 selectable animation themes, and 48h persistent error/crash logs. Trim the oldest legacy release-notes bullets at the bottom only as needed to keep `.github/workflows/release.yml` at or under 495 lines.
3. In `android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt`: change both `"4.8.0"` fallbacks in `getInstalledVersionName()` to `"4.9.0"`.
4. In `android-app/CONTEXT.md`: note `AutoForwardingListener`, `AutoParagraphAnimationOverlay` (5 selectable `MediaCardAnimationTheme` themes + `NONE`), `FileIdentityDeduplicator`, and 48h `PersistentErrorLogStore` in `AppLogger`. Keep file under 80 lines.
5. In `icm/_rules/11-stack-adapters.md`: update the Delivery version-sources row from `versionCode = 61`, `"4.8.0"` to `versionCode = 62`, `"4.9.0"`.
6. In `icm/docs/history.md`: prepend a `2026-12-22` row summarizing shipped `v4.9.0` (`versionCode = 62`).

**Do not touch**

- `android-app/app/keystore/release.keystore` — permanent release keystore must never be modified.
- Pre-existing legacy files listed by `check_caps.py` (16 files) — do not refactor unrelated files.

**Verification**

```bash
JAVA_HOME=/home/faycal/Android/jdk ANDROID_HOME=/home/faycal/Android/Sdk bash -c 'cd android-app && ./gradlew testDebugUnitTest && ./gradlew assembleDebug assembleRelease' && python3 -I icm/_tools/links.py && python3 -I icm/_tools/check_caps.py --skip assets --skip source && python3 -I icm/_tools/check_icm.py
```

Pass when: all commands exit 0; `check_caps.py` reports zero new violations beyond the 16 pre-existing legacy files; `links.py` and `check_icm.py` pass with 0 errors.

**Line cap and boundaries**

- `android-app/app/build.gradle.kts`: ~150 lines (cap 500).
- `.github/workflows/release.yml`: <= 495 lines (cap 500).
- `AppUpdateManager.kt`: ~497 lines (cap 500).
- `android-app/CONTEXT.md`: < 80 lines.
- `icm/_rules/11-stack-adapters.md`: < 200 lines.
- Layer: config/docs/versioning only.

**Context Sync and rollback**

- Sync: `android-app/CONTEXT.md`, `icm/_rules/11-stack-adapters.md`, `icm/docs/history.md`.
- Archive (at `04-verify`): move the run to `icm/_archive/runs/2026-12-22-media3-crash-scan-fixes-animated-card-48h-logs/`.
- Rollback: `git checkout -- android-app/app/build.gradle.kts .github/workflows/release.yml android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt android-app/CONTEXT.md icm/_rules/11-stack-adapters.md icm/docs/history.md`.

## Final gated step (irreversible — fresh explicit approval required)

- [ ] Stage verified files (including archived run), commit with conventional message referencing spec, run `git pull --rebase origin main`, and push to `origin/main` (triggers `.github/workflows/release.yml` to publish GitHub Release `v4.9.0`).

## Risks

- **SystemUI media title fallback:** Using `"\u200B"` (zero-width space) prevents SystemUI `MediaDataManager` from treating `title` as blank and falling back to the app name, though specific OEM skins (One UI on Android 17 / SM-F946B) may render subtle vertical spacing; verify visually on device.
- **Battery / IPC overhead of 2 FPS artwork updates:** JPEG quality 80 and a cached transparent text layer keep CPU low, and metadata-only listener notifications avoid `ExoPlayer` timeline churn, but watch `MediaSession` Binder frequency on older devices during long sessions.
- **Android FUSE vs JVM unit tests:** `Os.stat` deduplicates case-insensitive aliases on Android devices; Linux unit tests exercise symlink and `/storage/` lowercase fallback paths.
- **Release workflow trigger:** Pushing to `origin/main` immediately triggers GitHub Actions to publish `v4.9.0`.
