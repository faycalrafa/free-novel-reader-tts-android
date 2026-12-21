# Master plan — Android Auto 3-Paragraph View, Visible Speed Toggle & Crash Fix

- Run slug: `android-auto-paragraph-view-and-crash-fix` (the archive folder becomes `icm/_archive/runs/2026-12-21-android-auto-paragraph-view-and-crash-fix/`)
- Spec: `icm/specs/01-spec/output/spec.md`
- Status: auto-approved 2026-12-21 (auto-proceed)

## Goal

Upgrade BookReader's Android Auto Now Playing experience so active TTS reading displays the previous (top), current (center, highlighted), and next (bottom) paragraphs via both a dynamically rendered dark reading card artwork bitmap and a Media3 `AutoParagraphWindowTimeline` queue (plus `MediaMetadata.description`); keep Play/Pause, Next Chapter, and a live-updating Speed badge (`1.0x`–`2.0x`) directly visible on the player bar with `-1 ¶` / `+1 ¶` in overflow and native `setPlaybackSpeed` support; and eliminate the main-thread `NullPointerException`, notification ID `1001` channel race, and blocking/unhandled actions on official and open-source Android Auto clients.

## Inputs read

- `android-app/CONTEXT.md`
- `icm/_rules/02-auto-plan.md`
- `icm/_rules/07-file-size-and-boundaries.md`
- `icm/_rules/08-git-and-release.md`
- `icm/_rules/11-stack-adapters.md`
- `android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaLibraryCallback.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaLibraryProvider.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/playback/MediaSessionPlayerDelegate.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/playback/ServicePlaybackStateCoordinator.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/playback/AudioPlaybackCoordinator.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorPlaybackNavigator.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorSessionRestorer.kt`
- `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorVoiceEngine.kt`
- `android-app/app/build.gradle.kts`
- `.github/workflows/release.yml`
- `android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt`

## Slice checklist

Executed top to bottom, one fresh subagent or session per slice (`icm/_rules/01-change-pipeline.md` §4). The executor ticks a box only after that slice's verification passes.

- [x] Slice 1 — Crash-safe `AutoForwardingPlayer`, speed icons, and callbacks
- [x] Slice 2 — Three-paragraph card renderer and window state
- [x] Slice 3 — Wire live artwork, timeline, speed, and notification fix
- [x] Slice 4 — Version bump 4.8.0, Context Sync, and checks

## Slice 1 — Crash-safe `AutoForwardingPlayer`, speed icons, and callbacks

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/res/drawable/ic_auto_speed_1x.xml` | create | 24dp vector icon showing `1x` badge (`#FFFFFF`) |
| `android-app/app/src/main/res/drawable/ic_auto_speed_125x.xml` | create | 24dp vector icon showing `1.25` badge (`#FFFFFF`) |
| `android-app/app/src/main/res/drawable/ic_auto_speed_15x.xml` | create | 24dp vector icon showing `1.5x` badge (`#FFFFFF`) |
| `android-app/app/src/main/res/drawable/ic_auto_speed_175x.xml` | create | 24dp vector icon showing `1.75` badge (`#FFFFFF`) |
| `android-app/app/src/main/res/drawable/ic_auto_speed_2x.xml` | create | 24dp vector icon showing `2x` badge (`#FFFFFF`) |
| `android-app/app/src/main/res/drawable/ic_auto_speed.xml` | create | 24dp vector speedometer/gauge fallback icon (`#FFFFFF`) |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphWindowTimeline.kt` | create | `ParagraphQueueEntry`, `AutoParagraphWindowTimeline`, `build(...)`, `paragraphIndexForWindow(...)`, `formatSpeedLabel(...)` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoForwardingPlayer.kt` | create | `AutoForwardingPlayer` (`ForwardingPlayer` subclass) |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/MediaSessionPlayerDelegate.kt` | edit | `createForwardingPlayer(...)`, `buildAutoCustomLayout(speechRate)`, `resolveSpeedIconRes(rate)`, `buildSessionExtras()` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaLibraryCallback.kt` | edit | `customLayoutProvider`, `onConnect`, `onGetLibraryRoot`, `onSetMediaItems`, `onAddMediaItems`, `onCustomCommand`, `onMediaButtonEvent` |
| `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoMediaLibraryCallbackTest.kt` | edit | `customCommands_includeParagraphStepAndSpeedCycle`, new tests for URI-less safety, `searchQuery` dispatch, `AutoParagraphWindowTimeline`, `AutoForwardingPlayer` |

**Edit instructions**

1. Create the 6 monochrome white (`#FFFFFF`) 24×24dp vector drawables in `android-app/app/src/main/res/drawable/` (`ic_auto_speed_1x.xml`, `ic_auto_speed_125x.xml`, `ic_auto_speed_15x.xml`, `ic_auto_speed_175x.xml`, `ic_auto_speed_2x.xml`, `ic_auto_speed.xml`) with clean SVG `<path>` geometry representing `1x`, `1.25`, `1.5x`, `1.75`, `2x`, and a gauge fallback.
2. Create `AutoParagraphWindowTimeline.kt` in `com.novelarrow.reader.playback` (`@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)`):
   - `internal data class ParagraphQueueEntry(val paragraphIndex: Int, val mediaId: String, val mediaItem: MediaItem)`.
   - `internal class AutoParagraphWindowTimeline(val entries: List<ParagraphQueueEntry>, val activeWindowIndex: Int, private val durationMs: Long) : Timeline()`.
   - Override `getWindowCount() = entries.size`, `getPeriodCount() = entries.size`, `getWindow(windowIndex, window, defaultPositionProjectionUs)` (setting `uid = entry.mediaId`, `mediaItem = entry.mediaItem`, `isSeekable = true`, `isDynamic = false`, `durationUs = if (durationMs > 0L) durationMs * 1000L else C.TIME_UNSET`, `firstPeriodIndex = windowIndex`, `lastPeriodIndex = windowIndex`), `getPeriod(periodIndex, period, setIds)` (setting `id = entry.mediaId`, `uid = entry.mediaId`, `windowIndex = periodIndex`, `durationUs`), `getIndexOfPeriod(uid)`, and `getUidOfPeriod(periodIndex)`.
   - Method `fun paragraphIndexForWindow(windowIndex: Int): Int? = entries.getOrNull(windowIndex)?.paragraphIndex`.
   - Companion `fun build(chapterTitle: String, novelTitle: String, currentParagraphIndex: Int, totalParagraphs: Int, previousText: String, currentText: String, nextText: String, speechRate: Float, currentMediaMetadata: MediaMetadata, durationMs: Long): AutoParagraphWindowTimeline?`:
     - If `totalParagraphs <= 0 || currentText.isBlank()` return `null`.
     - If `currentParagraphIndex > 0 && previousText.isNotBlank()`, add entry for `currentParagraphIndex - 1` with `mediaId = "para_${currentParagraphIndex - 1}"`, title `"↑ ${truncate(previousText, 90)}"`, subtitle `"Previous • ¶ $currentParagraphIndex/$totalParagraphs"`, albumTitle `novelTitle`, `mediaType = MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER`.
     - Record `activeIdx = entries.size`; add entry for `currentParagraphIndex` with `mediaId = "para_$currentParagraphIndex"` and `mediaMetadata = currentMediaMetadata`.
     - If `currentParagraphIndex + 1 < totalParagraphs && nextText.isNotBlank()`, add entry for `currentParagraphIndex + 1` with `mediaId = "para_${currentParagraphIndex + 1}"`, title `"↓ ${truncate(nextText, 90)}"`, subtitle `"Up Next • ¶ ${currentParagraphIndex + 2}/$totalParagraphs"`, albumTitle `novelTitle`, `mediaType = MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER`.
   - Companion `fun formatSpeedLabel(rate: Float): String`: format `rate` with `Locale.US` (e.g. `1.0f -> "1.0x"`, `1.25f -> "1.25x"`, `1.5f -> "1.5x"`, `1.75f -> "1.75x"`, `2.0f -> "2.0x"`, trimming trailing zeros while keeping at least one decimal for whole numbers like `"1.0x"`).
   - Private `truncate(text: String, maxLen: Int): String`: collapse whitespace, trim, append `"…"` if exceeding `maxLen`.
3. Create `AutoForwardingPlayer.kt` in `com.novelarrow.reader.playback` (`@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)`):
   - Constructor takes `context: Context`, `basePlayer: Player`, `currentMetadataProvider: () -> MediaMetadata`, `virtualDurationMsProvider: () -> Long`, `virtualPositionMsProvider: () -> Long`, `onSeekToVirtual: (Long) -> Unit`, `dispatchPlay: () -> Unit`, `dispatchPause: () -> Unit`, `dispatchStop: () -> Unit`, `dispatchNextChap: () -> Unit`, `dispatchPrevChap: () -> Unit`, `isCarOrExternalController: () -> Boolean = { true }`, `dispatchSeekToPara: (Int) -> Unit = { AudioPlaybackCoordinator.seekToParagraph(it) }`, `dispatchSetSpeed: (Float) -> Unit = { AudioPlaybackCoordinator.updateSpeechRate(it) }`, `speechRateProvider: () -> Float = { AudioPlaybackCoordinator.currentSpeechRate }`, `dispatchPrepareRestore: () -> Unit = { AudioPlaybackCoordinator.restoreLastHearingSession(autoPlay = false) }`, `sourceProvider: () -> PlaybackSource = { AudioPlaybackCoordinator.playbackProgressState.value.source }`, `isPlayingProvider: () -> Boolean = { AudioPlaybackCoordinator.isPlayingState.value }`.
   - Track `private val sessionListeners = CopyOnWriteArraySet<Player.Listener>()`; override `addListener(listener)` and `removeListener(listener)` to add/remove in `sessionListeners` and delegate to `super`.
   - Hold `@Volatile private var paragraphTimeline: AutoParagraphWindowTimeline? = null`.
   - Provide `fun updateParagraphTimeline(timeline: AutoParagraphWindowTimeline?)` and `fun notifyPlaybackStateChanged(metadata: MediaMetadata, timeline: AutoParagraphWindowTimeline?, isPlaying: Boolean, speechRate: Float)`: set `paragraphTimeline = timeline`, then iterate `sessionListeners` inside `try/catch` (logging `AppLogger.w` on error) calling `onTimelineChanged(currentTimeline, Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED)`, `onMediaItemTransition(currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)`, `onMediaMetadataChanged(metadata)`, `onPlaylistMetadataChanged(metadata)`, `onIsPlayingChanged(isPlaying)`, and `onPlaybackParametersChanged(PlaybackParameters(speechRate.coerceIn(0.5f, 3.0f)))`.
   - Override ALL playlist mutation methods to prevent URI-less TTS items from reaching `ExoPlayer`/`DefaultMediaSourceFactory`: `setMediaItem(MediaItem)`, `setMediaItem(MediaItem, Long)`, `setMediaItem(MediaItem, Boolean)`, `setMediaItems(List<MediaItem>)`, `setMediaItems(List<MediaItem>, Boolean)`, `setMediaItems(List<MediaItem>, Int, Long)`, `addMediaItem(MediaItem)`, `addMediaItem(Int, MediaItem)`, `addMediaItems(List<MediaItem>)`, `addMediaItems(Int, List<MediaItem>)`, `replaceMediaItem(Int, MediaItem)`, `replaceMediaItems(Int, Int, List<MediaItem>)`, `removeMediaItem(Int)`, `removeMediaItems(Int, Int)`, `clearMediaItems()`, `moveMediaItem(Int, Int)`, `moveMediaItems(Int, Int, Int)`. Each logs `AppLogger.d(TAG, ...)` and returns without calling `super`.
   - When `sourceProvider() != PlaybackSource.AUDIO_FILE` and `paragraphTimeline != null`, override `getCurrentTimeline()`, `getCurrentMediaItemIndex()`, `getCurrentWindowIndex()`, `getCurrentPeriodIndex()`, `getMediaItemCount()`, `getMediaItemAt(index)`, `getCurrentMediaItem()`, `getNextMediaItemIndex()`, `getPreviousMediaItemIndex()` to read safely from `paragraphTimeline` (checking indices against `entries.indices`, returning `C.INDEX_UNSET` if no next/prev window).
   - In `seekTo(mediaItemIndex: Int, positionMs: Long)`: in `AUDIO_FILE` mode delegate to `super.seekTo(mediaItemIndex, positionMs)` inside `try/catch`; in TTS mode check `val tl = paragraphTimeline`: if `tl != null && mediaItemIndex != tl.activeWindowIndex`, look up `tl.paragraphIndexForWindow(mediaItemIndex)` and call `dispatchSeekToPara(targetPara)`; else call `onSeekToVirtual(positionMs)`.
   - Speed overrides: `getPlaybackParameters()` returns `PlaybackParameters(speechRateProvider().coerceIn(0.5f, 3.0f))` in TTS mode; `setPlaybackSpeed(speed: Float)` and `setPlaybackParameters(playbackParameters: PlaybackParameters)` call `dispatchSetSpeed(rate.coerceIn(0.5f, 3.0f))` in TTS mode (and also forward to `super.setPlaybackParameters(...)` in `AUDIO_FILE` mode).
   - Guard `prepare()`, `play()`, `pause()`, `stop()`, `seekTo(positionMs)` in `try/catch` with `AppLogger.w`. In `prepare()`, if `sourceProvider() == PlaybackSource.NONE`, invoke `dispatchPrepareRestore()` non-blockingly.
   - Keep `seekToNext()` / `seekToNextMediaItem()` / `seekForward()` -> `dispatchNextChap()`; `seekToPrevious()` / `seekToPreviousMediaItem()` / `seekBack()` -> `dispatchPrevChap()`.
   - Keep `getDeviceInfo()` returning `super.getDeviceInfo()` when `isCarOrExternalController()` is true; `getAvailableCommands()` and `isCommandAvailable(command)` include `COMMAND_PLAY_PAUSE`, `COMMAND_SEEK_TO_NEXT`, `COMMAND_SEEK_TO_PREVIOUS`, `COMMAND_SEEK_TO_NEXT_MEDIA_ITEM`, `COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM`, `COMMAND_SEEK_FORWARD`, `COMMAND_SEEK_BACK`, `COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM`, `COMMAND_SEEK_TO_DEFAULT_POSITION`, `COMMAND_SEEK_TO_MEDIA_ITEM`, `COMMAND_SET_SPEED_AND_PITCH`, `COMMAND_GET_TIMELINE`, `COMMAND_GET_CURRENT_MEDIA_ITEM`, `COMMAND_GET_METADATA`, `COMMAND_ADJUST_DEVICE_VOLUME`, `COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS`, `COMMAND_SET_DEVICE_VOLUME`, `COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS`, `COMMAND_STOP`.
   - Note: `getCurrentMediaItem()` when `paragraphTimeline == null` returns `MediaItem.Builder().setMediaId("novel_tts_item").setMediaMetadata(currentMetadataProvider()).build()`; `isPlaying()`, `getPlayWhenReady()`, `getPlaybackState()`, `getDuration()`, `getCurrentPosition()`, `isCurrentMediaItemSeekable()`, `isCurrentMediaItemDynamic()`, `getMediaMetadata()`, `getPlaylistMetadata()`, `hasNextMediaItem()`, `hasPreviousMediaItem()`, `increaseDeviceVolume*()`, `decreaseDeviceVolume*()` preserve existing `MediaSessionPlayerDelegate` behavior.
4. Edit `MediaSessionPlayerDelegate.kt`:
   - Replace the anonymous `ForwardingPlayer` body in `createForwardingPlayer(...)` with returning `AutoForwardingPlayer(...)`, adding optional default parameters `dispatchSeekToPara`, `dispatchSetSpeed`, `speechRateProvider`, `dispatchPrepareRestore` so `NovelAudioPlaybackService.kt` still compiles unmodified during Slice 1.
   - Add `fun resolveSpeedIconRes(rate: Float): Int` mapping `abs(rate - 1.0f) < 0.05f -> R.drawable.ic_auto_speed_1x`, `1.25f -> ic_auto_speed_125x`, `1.5f -> ic_auto_speed_15x`, `1.75f -> ic_auto_speed_175x`, `2.0f -> ic_auto_speed_2x`, else `R.drawable.ic_auto_speed`.
   - Update `buildAutoCustomLayout(speechRate: Float = 1.0f): List<CommandButton>`:
     - `[0]` Speed button: `displayName = AutoParagraphWindowTimeline.formatSpeedLabel(speechRate)`, `iconResId = resolveSpeedIconRes(speechRate)`, `sessionCommand = SessionCommand(ACTION_CYCLE_SPEED, Bundle.EMPTY)`, `setSlots(CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_BACK_SECONDARY, CommandButton.SLOT_OVERFLOW)`.
     - `[1]` `-1 ¶`: `iconResId = android.R.drawable.ic_media_rew`, `sessionCommand = SessionCommand(NovelAudioPlaybackService.ACTION_PREV_PARA, Bundle.EMPTY)`, `setSlots(CommandButton.SLOT_OVERFLOW)`.
     - `[2]` `+1 ¶`: `iconResId = android.R.drawable.ic_media_ff`, `sessionCommand = SessionCommand(NovelAudioPlaybackService.ACTION_NEXT_PARA, Bundle.EMPTY)`, `setSlots(CommandButton.SLOT_OVERFLOW)`.
   - Add `fun buildSessionExtras(): Bundle` setting `MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM`, `MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM`, `MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_NEXT = true`, `MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_PREV = true`.
5. Edit `AutoMediaLibraryCallback.kt`:
   - Add constructor param `private val customLayoutProvider: () -> List<CommandButton> = { customLayout }` (keeping `customLayout` for backward compatibility).
   - Wrap `onConnect`, `onGetLibraryRoot`, `onCustomCommand`, and `onMediaButtonEvent` bodies in `try/catch (e: Exception)` logging with `AppLogger.e`. In `onConnect`, resolve `val layout = customLayoutProvider().ifEmpty { customLayout }`, accept all controllers permissively with `buildAvailableSessionCommands(includeLibraryCommands = true)` and `MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS`, and return a valid fallback `AcceptedResultBuilder(session).build()` if an exception occurs.
   - In `onSetMediaItems` and `onAddMediaItems`: after `resolved.firstOrNull { dispatchMediaItemId(it.mediaId) }`, if nothing dispatched: check `val query = mediaItems.firstNotNullOfOrNull { it.requestMetadata.searchQuery?.trim()?.takeIf(String::isNotEmpty) }`. If `query != null`, search `provider.search(query, 0, 1).firstOrNull()` and dispatch its `mediaId` (logging result); else if `mediaItems.any { it.mediaId.isBlank() }`, call `restoreLastSession()` non-blockingly. Return `resolved` safely.
   - Ensure `params` being `null` never causes an NPE in `onGetLibraryRoot`, `onGetChildren`, `onSearch`, or `onGetSearchResult`.
6. Update `AutoMediaLibraryCallbackTest.kt`:
   - Update `customCommands_includeParagraphStepAndSpeedCycle` to assert `layout[0]` is `ACTION_CYCLE_SPEED` with label `"1.0x"` and `CommandButton.SLOT_FORWARD_SECONDARY`, `layout[1]` is `ACTION_PREV_PARA` with `SLOT_OVERFLOW`, `layout[2]` is `ACTION_NEXT_PARA` with `SLOT_OVERFLOW`.
   - Add tests verifying `onSetMediaItems` / `onAddMediaItems` with URI-less and blank `mediaItems` (calling `restoreLastSession`), `searchQuery` resolution in `onSetMediaItems`, `AutoParagraphWindowTimeline.build` bounds (start/middle/end/single), and `AutoForwardingPlayer` intercepting `setMediaItems`/`addMediaItems`/`clearMediaItems` without calling the underlying player plus `setPlaybackSpeed` dispatch.

**Do not touch**

- `NovelAudioPlaybackService.kt`, `ServicePlaybackStateCoordinator.kt`, `AudioPlaybackCoordinator.kt`, `CoordinatorPlaybackNavigator.kt`, `CoordinatorSessionRestorer.kt`, `CoordinatorVoiceEngine.kt`, `ui/`, `data/`.

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.playback.AutoMediaLibraryCallbackTest" --tests "com.novelarrow.reader.playback.AutoMediaLibraryProviderTest"
```

Pass when: exit 0, `BUILD SUCCESSFUL`, 0 failures, 0 errors.

**Line cap and boundaries**

- `AutoParagraphWindowTimeline.kt`: ~140 lines (cap 500).
- `AutoForwardingPlayer.kt`: ~240 lines (cap 500).
- `MediaSessionPlayerDelegate.kt`: ~230 lines (cap 500).
- `AutoMediaLibraryCallback.kt`: ~330 lines (cap 500).
- Layer: `playback` may import `data.model`, `data.export`, `data.repository`, `util`; must not import `ui.*`.

**Context Sync and rollback**

- Sync: none in this slice (batched in Slice 4).
- Rollback: `git checkout -- android-app/app/src/main/java/com/novelarrow/reader/playback/MediaSessionPlayerDelegate.kt android-app/app/src/main/java/com/novelarrow/reader/playback/AutoMediaLibraryCallback.kt android-app/app/src/test/java/com/novelarrow/reader/playback/AutoMediaLibraryCallbackTest.kt && rm -f android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphWindowTimeline.kt android-app/app/src/main/java/com/novelarrow/reader/playback/AutoForwardingPlayer.kt android-app/app/src/main/res/drawable/ic_auto_speed*.xml`

---

## Slice 2 — Three-paragraph card renderer and window state

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphArtworkRenderer.kt` | create | `AutoParagraphCardInput`, `RenderedArtwork`, `AutoParagraphArtworkRenderer.render(...)` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt` | edit | `PlaybackProgress` data class only (add `previousParagraphText`, `nextParagraphText`) |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorPlaybackNavigator.kt` | edit | `neighborText(...)`, populate `previousParagraphText` and `nextParagraphText` in all `playbackProgressFlow.update` calls |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorSessionRestorer.kt` | edit | populate `previousParagraphText` and `nextParagraphText` in all 3 `playbackProgressFlow.update` calls |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorVoiceEngine.kt` | edit | `onSpeechRateChanged: (Float) -> Unit = {}` constructor param and invocations |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/AudioPlaybackCoordinator.kt` | edit | pass `onSpeechRateChanged = { updateServiceState() }` to `CoordinatorVoiceEngine` |
| `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoParagraphArtworkRendererTest.kt` | create | unit tests for 512×512 card render, memoization, cache invalidation, empty boundaries, long text, RTL/Arabic |

**Edit instructions**

1. Create `AutoParagraphArtworkRenderer.kt` in `com.novelarrow.reader.playback`:
   - `internal data class AutoParagraphCardInput(val novelTitle: String, val chapterTitle: String, val previousParagraph: String, val currentParagraph: String, val nextParagraph: String, val progressFooter: String, val speedLabel: String)`.
   - `internal data class RenderedArtwork(val bitmap: Bitmap, val jpegBytes: ByteArray)`.
   - `internal object AutoParagraphArtworkRenderer` with `@Volatile private var lastKey: AutoParagraphCardInput? = null`, `@Volatile private var lastArtwork: RenderedArtwork? = null`, and `const val SIZE_PX = 512`.
   - `fun getCached(input: AutoParagraphCardInput): RenderedArtwork? = if (lastKey == input) lastArtwork else null`.
   - `fun render(input: AutoParagraphCardInput): RenderedArtwork`: return `lastArtwork` if `lastKey == input && lastArtwork != null`. Otherwise draw a 512×512 `ARGB_8888` bitmap on `Canvas`:
     - Dark background `#0F172A` with subtle divider lines.
     - Top header (`y = 14..46`): single-line ellipsized `chapterTitle.ifBlank { novelTitle }` in `#94A3B8` (16px).
     - Top muted zone (`y = 54..158`): `previousParagraph.ifBlank { "Start of chapter" }`, `StaticLayout.Builder` max 4 lines, `TextUtils.TruncateAt.END`, `#7C8CA3`, 17px, `Layout.Alignment.ALIGN_CENTER`.
     - Center highlighted card (`RectF(16f, 168f, 496f, 354f)`, radius `18f`, fill `#1E293B`, stroke `#38BDF8` width `3f`): `currentParagraph`, `StaticLayout.Builder` max 6 lines, `TextUtils.TruncateAt.END`, `#F8FAFC` bold/medium, 21px, vertically centered inside the card.
     - Bottom muted zone (`y = 364..464`): `nextParagraph.ifBlank { "End of chapter" }`, `StaticLayout.Builder` max 4 lines, `TextUtils.TruncateAt.END`, `#7C8CA3`, 17px, `Layout.Alignment.ALIGN_CENTER`.
     - Footer (`y = 472..502`): `progressFooter` left-aligned `#94A3B8` (16px), `speedLabel` right-aligned `#38BDF8` bold (17px).
     - Compress to JPEG quality 88 into `ByteArrayOutputStream`. Wrap rendering in `try/catch (e: Exception)` logging `AppLogger.w` and returning a solid dark `#0F172A` 512×512 fallback bitmap + JPEG bytes on failure. Store in `lastKey`/`lastArtwork` and return.
   - Add `internal fun clearCacheForTesting()` resetting `lastKey = null; lastArtwork = null`.
2. In `NovelAudioPlaybackService.kt`, edit ONLY the `PlaybackProgress` data class to add:
   - `val previousParagraphText: String = "",`
   - `val nextParagraphText: String = "",`
   Do not modify any other line in `NovelAudioPlaybackService.kt` in this slice.
3. In `CoordinatorPlaybackNavigator.kt` (currently 495 lines — MUST stay `<= 500` lines!):
   - Add 2-line helper: `private fun neighborText(paras: List<Paragraph>, idx: Int): Pair<String, String> = (paras.getOrNull(idx - 1)?.spokenText ?: "") to (paras.getOrNull(idx + 1)?.spokenText ?: "")`.
   - In `playReaderChapter`, `playBrowserParagraphs`, `updateActiveParagraphs`, `nextParagraph`, `previousParagraph`, `seekToParagraph`, and `onParagraphChanged`: populate `previousParagraphText` and `nextParagraphText` from `currentParagraphs` (or `effectiveParas` / `effective`) using `neighborText(...)`. Condense multi-line `playbackProgressFlow.update { it.copy(...) }` formatting cleanly so the final file length is strictly `<= 498` lines!
4. In `CoordinatorSessionRestorer.kt`: in all 3 `playbackProgressFlow.update` blocks (`restoreLastHearingSession` browser branch, `restoreLastHearingSession` reader branch, `playNovelChapterById` else branch), populate `previousParagraphText = list.getOrNull(idx - 1)?.spokenText ?: ""` and `nextParagraphText = list.getOrNull(idx + 1)?.spokenText ?: ""`.
5. In `CoordinatorVoiceEngine.kt`: add constructor param `private val onSpeechRateChanged: (Float) -> Unit = {}`. Invoke `onSpeechRateChanged(rate)` in `updateSpeechRate`, `updateTtsSettings`, and in `initSettings` only when `rate != currentSpeechRate`.
6. In `AudioPlaybackCoordinator.kt`: pass `onSpeechRateChanged = { updateServiceState() }` to `CoordinatorVoiceEngine(...)`. Keep total lines `<= 495`.
7. Create `AutoParagraphArtworkRendererTest.kt` (`@RunWith(RobolectricTestRunner::class)`, `@Config(sdk = [33])`) asserting:
   - 512×512 bitmap and non-empty JPEG byte array returned for valid 3-paragraph input.
   - Identical consecutive input returns the exact cached `RenderedArtwork` instance (`assertSame`).
   - Changing `currentParagraph` or `speedLabel` invalidates cache (`assertNotSame`).
   - Blank `previousParagraph` / `nextParagraph`, very long 1,500-char paragraphs, and Arabic/RTL text render without throwing.

**Do not touch**

- `AutoForwardingPlayer.kt`, `AutoMediaLibraryCallback.kt`, `ServicePlaybackStateCoordinator.kt`, `ui/`, `data/`.

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest --tests "com.novelarrow.reader.playback.AutoParagraphArtworkRendererTest" --tests "com.novelarrow.reader.playback.ReaderPlaybackAndTtsToggleTest" --tests "com.novelarrow.reader.playback.HeadlessPlaybackByIdTest"
```

Pass when: exit 0, `BUILD SUCCESSFUL`, 0 failures, 0 errors; `CoordinatorPlaybackNavigator.kt` and `AudioPlaybackCoordinator.kt` each `<= 500` lines.

**Line cap and boundaries**

- `AutoParagraphArtworkRenderer.kt`: ~195 lines (cap 500).
- `CoordinatorPlaybackNavigator.kt`: <= 498 lines (cap 500).
- `CoordinatorSessionRestorer.kt`: ~325 lines (cap 500).
- `CoordinatorVoiceEngine.kt`: ~182 lines (cap 500).
- `AudioPlaybackCoordinator.kt`: <= 492 lines (cap 500).
- `NovelAudioPlaybackService.kt`: ~473 lines (cap 500).
- Layer: `playback` only; must not import `ui.*`.

**Context Sync and rollback**

- Sync: none in this slice (batched in Slice 4).
- Rollback: `git checkout -- android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorPlaybackNavigator.kt android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorSessionRestorer.kt android-app/app/src/main/java/com/novelarrow/reader/playback/CoordinatorVoiceEngine.kt android-app/app/src/main/java/com/novelarrow/reader/playback/AudioPlaybackCoordinator.kt && rm -f android-app/app/src/main/java/com/novelarrow/reader/playback/AutoParagraphArtworkRenderer.kt android-app/app/src/test/java/com/novelarrow/reader/playback/AutoParagraphArtworkRendererTest.kt`

---

## Slice 3 — Wire live artwork, timeline, speed, and notification fix

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/src/main/java/com/novelarrow/reader/playback/ServicePlaybackStateCoordinator.kt` | edit | `forwardingPlayerProvider`, `artworkScope`, `artworkGeneration`, `lastAppliedSpeedLabel`, `lastBuiltNotification`, `updatePlaybackState(...)`, `refreshNotificationIfActive(...)`, `release()` |
| `android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt` | edit | `forwardingPlayer`, `onCreate()`, `onUpdateNotification(...)`, `onBind(...)`, `onStartCommand(...)`, `onDestroy()` |
| `android-app/app/src/test/java/com/novelarrow/reader/playback/AutoParagraphTimelineIntegrationTest.kt` | create | integration tests for `AutoForwardingPlayer` URI-less safety, `AutoParagraphWindowTimeline`, queue `seekTo`, live speed layout, `buildSessionExtras` |

**Edit instructions**

1. Edit `ServicePlaybackStateCoordinator.kt`:
   - Add constructor parameter `private val forwardingPlayerProvider: () -> AutoForwardingPlayer? = { null }`.
   - Add `private val mainHandler = Handler(Looper.getMainLooper())`, `private val artworkScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)`, `@Volatile private var artworkGeneration = 0L`, `private var lastAppliedSpeedLabel: String? = null`, `private var lastBuiltNotification: Notification? = null`.
   - In `updatePlaybackState(...)` (on Main thread):
     - Read `val progress = AudioPlaybackCoordinator.playbackProgressState.value` and `val speechRate = AudioPlaybackCoordinator.currentSpeechRate`.
     - Format `val speedLabel = AutoParagraphWindowTimeline.formatSpeedLabel(speechRate)`.
     - If `speedLabel != lastAppliedSpeedLabel`: update `lastAppliedSpeedLabel = speedLabel`, build `val layout = MediaSessionPlayerDelegate.buildAutoCustomLayout(speechRate)`, and call `mediaSessionProvider()?.let { s -> try { s.setCustomLayout(layout); s.setMediaButtonPreferences(layout) } catch (e: Exception) { AppLogger.w(TAG, "Failed updating Auto speed layout: ${e.message}", e) } }`.
     - Determine if in TTS reading mode: `val isTtsReading = progress.source != PlaybackSource.AUDIO_FILE && progress.currentParagraphText.isNotBlank()`.
     - Build `val (coverBitmap, coverArtworkBytes) = PlaybackNotificationBuilder.getBookCoverArtwork(service)`.
     - If `isTtsReading`, construct `val cardInput = AutoParagraphCardInput(novelTitle = novelTitle, chapterTitle = chapterTitle, previousParagraph = progress.previousParagraphText, currentParagraph = progress.currentParagraphText, nextParagraph = progress.nextParagraphText, progressFooter = if (totalParagraphs > 0) "¶ ${currentParagraph + 1}/$totalParagraphs" else paragraphProgress, speedLabel = speedLabel)` and `val cached = AutoParagraphArtworkRenderer.getCached(cardInput)`.
     - Build formatted 3-paragraph description string for `MediaMetadata.setDescription(...)`: when `isTtsReading`, join non-blank previous text, `"▶ ${progress.currentParagraphText}"`, and non-blank next text with `"\n\n"`; otherwise `null`.
     - Helper `buildMetadata(artworkBytes, description)`: populates `title`, `artist`, `albumTitle`, `displayTitle`, `subtitle`, `description`, `artworkData`.
     - Immediately apply metadata using `cached?.jpegBytes ?: coverArtworkBytes`, build `timeline = if (isTtsReading) AutoParagraphWindowTimeline.build(...) else null`, call `onMetadataUpdated(initialMetadata)`, `exoPlayer?.setPlaylistMetadata(initialMetadata)` (in `try/catch`), and `forwardingPlayerProvider()?.notifyPlaybackStateChanged(initialMetadata, timeline, isPlaying, speechRate)`.
     - Build and store `lastBuiltNotification = PlaybackNotificationBuilder.buildForegroundNotification(...)` (using `cached?.bitmap ?: coverBitmap`). Post/start foreground with `try/catch` + `AppLogger.w` on Android 14–17 FGS exceptions.
     - If `isTtsReading && cached == null`: increment `val gen = ++artworkGeneration`, launch on `artworkScope` to render `AutoParagraphArtworkRenderer.render(cardInput)`, then if `gen == artworkGeneration`, post to `mainHandler`: rebuild `richMetadata` with `rendered.jpegBytes`, update `onMetadataUpdated(richMetadata)`, `exoPlayer?.setPlaylistMetadata(richMetadata)`, rebuild `richTimeline` with `richMetadata`, call `forwardingPlayerProvider()?.notifyPlaybackStateChanged(richMetadata, richTimeline, isPlaying, speechRate)`, rebuild and store `lastBuiltNotification` with `rendered.bitmap`, and call `manager.notify(NOTIFICATION_ID, richNotification)` inside `try/catch` if `isForegroundServiceStarted`.
   - Add `fun refreshNotificationIfActive(startInForegroundRequired: Boolean)`: safely promotes/updates `lastBuiltNotification` (falling back to building a fresh notification with static cover) on `NovelAudioPlaybackService.CHANNEL_ID` / `NOTIFICATION_ID = 1001`, guarding `startForeground` and `manager.notify` with `try/catch` + `AppLogger.w`.
   - Add `fun release()`: `artworkGeneration++` and `artworkScope.cancel()`.
2. Edit `NovelAudioPlaybackService.kt` (must stay `<= 498` lines):
   - Add field `private var forwardingPlayer: AutoForwardingPlayer? = null`.
   - Pass `forwardingPlayerProvider = { forwardingPlayer }` to `ServicePlaybackStateCoordinator(...)`.
   - Store the returned `AutoForwardingPlayer` from `MediaSessionPlayerDelegate.createForwardingPlayer(...)` in `forwardingPlayer`, passing `dispatchSeekToPara = { dispatchSeekToPara(it) }`, `dispatchSetSpeed = { AudioPlaybackCoordinator.updateSpeechRate(it) }`, `speechRateProvider = { AudioPlaybackCoordinator.currentSpeechRate }`, `dispatchPrepareRestore = { AudioPlaybackCoordinator.restoreLastHearingSession(autoPlay = false) }`.
   - Build initial layout with `MediaSessionPlayerDelegate.buildAutoCustomLayout(AudioPlaybackCoordinator.currentSpeechRate)`.
   - Pass `customLayoutProvider = { MediaSessionPlayerDelegate.buildAutoCustomLayout(AudioPlaybackCoordinator.currentSpeechRate) }` to `AutoMediaLibraryCallback(...)`.
   - Call `.setSessionExtras(MediaSessionPlayerDelegate.buildSessionExtras())` on `MediaLibrarySession.Builder`.
   - Override `override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean)` delegating to `stateCoordinator.refreshNotificationIfActive(startInForegroundRequired)` (do NOT call `super.onUpdateNotification`, preventing `DefaultMediaNotificationProvider` from posting `1001:default_channel_id`!).
   - Wrap `onStartCommand(...)` body and `onBind(...)` call in `try/catch (e: Exception)` logging with `AppLogger.e` (returning `super.onStartCommand(intent, flags, startId)` fallback or `START_STICKY` / `null` as appropriate).
   - Call `stateCoordinator.release()` and clear `forwardingPlayer = null` in `onDestroy()`.
   - Note: `NovelAudioPlaybackService.kt` is 471 lines currently; keep edits compact (removing verbose blank lines or condensing repeated helper forwarding lines if needed) so final length is strictly `<= 496` lines.
3. Create `AutoParagraphTimelineIntegrationTest.kt` (`@RunWith(RobolectricTestRunner::class)`, `@Config(sdk = [33])`) asserting:
   - URI-less chapter `MediaItem` passed to `AutoForwardingPlayer.setMediaItems` / `addMediaItems` / `clearMediaItems` does not throw and does not forward to the underlying player.
   - `AutoParagraphWindowTimeline.build` yields `[prev, current, next]` (`activeWindowIndex == 1`) in middle, `[current, next]` (`activeWindowIndex == 0`) at start, and `[prev, current]` (`activeWindowIndex == 1`) at end.
   - `seekTo(0, 0L)` dispatches `currentIdx - 1`, `seekTo(2, 0L)` dispatches `currentIdx + 1`, and `seekTo(1, 5000L)` dispatches virtual seek `5000L`.
   - `setPlaybackSpeed(1.75f)` dispatches `1.75f` and `buildAutoCustomLayout(1.75f)[0]` has display name `"1.75x"`, icon `R.drawable.ic_auto_speed_175x`, and `CommandButton.SLOT_FORWARD_SECONDARY` in `slots`.
   - `buildSessionExtras()` sets list content styles and reserves seek-to-next and seek-to-previous slots.

**Do not touch**

- `AutoMediaLibraryProvider.kt`, `ui/`, `data/`.

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest
```

Pass when: exit 0, `BUILD SUCCESSFUL`, 0 failures, 0 errors across the full unit test suite; `NovelAudioPlaybackService.kt` `<= 500` lines.

**Line cap and boundaries**

- `ServicePlaybackStateCoordinator.kt`: ~310 lines (cap 500).
- `NovelAudioPlaybackService.kt`: <= 496 lines (cap 500).
- `AutoParagraphTimelineIntegrationTest.kt`: ~170 lines (cap 500).
- Layer: `playback` only; must not import `ui.*`.

**Context Sync and rollback**

- Sync: none in this slice (batched in Slice 4).
- Rollback: `git checkout -- android-app/app/src/main/java/com/novelarrow/reader/playback/ServicePlaybackStateCoordinator.kt android-app/app/src/main/java/com/novelarrow/reader/playback/NovelAudioPlaybackService.kt && rm -f android-app/app/src/test/java/com/novelarrow/reader/playback/AutoParagraphTimelineIntegrationTest.kt`

---

## Slice 4 — Version bump 4.8.0, Context Sync, and checks

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `android-app/app/build.gradle.kts` | edit | `appVersionName` fallback `"4.8.0"`, `versionCode = 61` |
| `.github/workflows/release.yml` | edit | `DATE_TAG="v4.8.0"`, `APP_VERSION_NAME: "4.8.0"`, `-PappVersionName=4.8.0`, `name: BookReader v4.8.0 (Stable)`, prepend v4.8.0 notes, trim oldest M3/M4/M5 notes at bottom to stay `<= 500` lines |
| `android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt` | edit | `getInstalledVersionName()` fallbacks `"4.8.0"` (lines 377 & 380) |
| `android-app/CONTEXT.md` | edit | `NovelAudioPlaybackService` public interface line |
| `icm/_rules/11-stack-adapters.md` | edit | Delivery version sources table (`4.8.0`, `versionCode = 61`) |
| `icm/docs/history.md` | edit | prepend `2026-12-21` shipped row for `v4.8.0` |

**Edit instructions**

1. Update `android-app/app/build.gradle.kts`: change `.getOrElse("4.7.0")` to `.getOrElse("4.8.0")` and `versionCode = 60` to `versionCode = 61`.
2. Update `.github/workflows/release.yml`:
   - Set `DATE_TAG="v4.8.0"`, `APP_VERSION_NAME: "4.8.0"`, `-PappVersionName=4.8.0`, and `name: BookReader v4.8.0 (Stable)`.
   - Prepend concise v4.8.0 release notes above `### BookReader v4.7.0`: 3-paragraph Android Auto Now Playing card + queue timeline, visible Play/Pause + Next Chapter + live Speed toggle (`1.0x`–`2.0x`) with `-1 ¶`/`+1 ¶` in overflow, open-source AA crash fix (`AutoForwardingPlayer` URI-less guard + search query + permissive `onConnect`), and `onUpdateNotification` channel race fix.
   - Remove lines 463–491 (the oldest v3.2.0 M1–M5 section before `**Download and install...**`) so `.github/workflows/release.yml` stays strictly `<= 495` lines (cap 500).
3. Update `android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt`: change both `"4.7.0"` fallbacks in `getInstalledVersionName()` to `"4.8.0"` (0 net lines added; stays 497 lines).
4. Update `android-app/CONTEXT.md`: update `NovelAudioPlaybackService` bullet to document `AutoParagraphArtworkRenderer` (live 3-paragraph reading card), `AutoParagraphWindowTimeline` (queue window), `AutoForwardingPlayer` (crash-safe URI-less guard & speed control), visible live Speed toggle, and `onUpdateNotification` channel ownership.
5. Update `icm/_rules/11-stack-adapters.md`: update Delivery version sources row from `4.7.0` / `versionCode = 60` to `4.8.0` / `versionCode = 61`.
6. Update `icm/docs/history.md`: prepend a `2026-12-21` row summarizing `v4.8.0` (`versionCode = 61`).

**Do not touch**

- Any `.kt` file in `playback/`, `data/` (other than `AppUpdateManager.kt`), or `ui/`.

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest && ./gradlew assembleRelease -PappVersionName=4.8.0 && cd .. && python3 -I icm/_tools/links.py && python3 -I icm/_tools/check_caps.py --skip assets --skip source; python3 -I icm/_tools/check_icm.py
```

Pass when: unit tests exit 0 with 0 failures; release APK builds cleanly; `links.py` exits 0; `check_caps.py` reports 0 new/modified violations (only the 16 pre-existing untouched legacy `.kt` files); `check_icm.py` exits 0.

**Line cap and boundaries**

- `android-app/app/build.gradle.kts`: 150 lines (cap 500).
- `.github/workflows/release.yml`: <= 495 lines (cap 500).
- `AppUpdateManager.kt`: 497 lines (cap 500).
- Layer: version config, updater fallback, and docs only.

**Context Sync and rollback**

- Sync: `android-app/CONTEXT.md`, `icm/_rules/11-stack-adapters.md`, `icm/docs/history.md`.
- Archive (at `04-verify`): move the run to `icm/_archive/runs/2026-12-21-android-auto-paragraph-view-and-crash-fix/`; `04-verify` re-runs `links.py`, `check_caps.py`, and `check_icm.py --require-clean-specs`.
- Rollback: `git checkout -- android-app/app/build.gradle.kts .github/workflows/release.yml android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt android-app/CONTEXT.md icm/_rules/11-stack-adapters.md icm/docs/history.md`

## Final gated step (irreversible — fresh explicit approval required)

- [x] Version bump `4.7.0` → `4.8.0` (`versionCode` `60` → `61`), commit verified changes + archived run, and push to `origin main` (covered by user's explicit `auto-proceed` instruction once all checks pass).

## Risks

- **Open-source Android Auto client variance**: Because the user's screenshot truncated the stack trace at `NullPointerException: Attempt to invoke virtual method`, we harden all known Media3 legacy/AA virtual-method NPE vectors (URI-less `setMediaItems`/`addMediaItems`, `onPlayFromSearch`, null `LibraryParams`, notification ID `1001` race, unguarded `onConnect`/`onCustomCommand`/`onMediaButtonEvent`, and `prepare()` on `NONE`).
- **Bitmap artwork size / binder transaction limits**: Using 512×512 JPEG quality 88 keeps artwork payloads small (~25–60 KB) and memoized/offloaded to `Dispatchers.Default`, avoiding Binder `TransactionTooLargeException` and main-thread jank.
- **Line-cap tightness**: `CoordinatorPlaybackNavigator.kt` (495 lines), `NovelAudioPlaybackService.kt` (471 lines), `AudioPlaybackCoordinator.kt` (487 lines), `AppUpdateManager.kt` (497 lines), and `.github/workflows/release.yml` (497 lines) are close to the 500-line cap; slices include explicit instructions to stay strictly under 500 lines.
- **Network reachability**: Initial `git pull origin main --rebase` failed with temporary DNS resolution error for `github.com` (local repo was already clean at `origin/main` commit `121feaf`). Remote push will be attempted in Step 5 after verification; if DNS remains unreachable, stop and report the local commit hash.
