# Specification — Android Auto 3-Paragraph View, Visible Speed Toggle & Crash Fix

Status: auto-approved 2026-12-21 (auto-proceed)

## Goal

Upgrade BookReader's Android Auto Now Playing experience so active TTS reading displays the previous, current (centered and highlighted), and next paragraph; expose Play/Pause, Next Chapter, and a live-updating Speed toggle directly on the Android Auto player bar; and eliminate crashes and blocking or incompatibility bugs on official and open-source Android Auto clients.

## Requirements

1. **Open-source Android Auto crash elimination and non-blocking actions**
   - Intercept `setMediaItem*`, `addMediaItem*`, `replaceMediaItem*`, `removeMediaItem*`, `moveMediaItem*`, and `clearMediaItems` in a dedicated `AutoForwardingPlayer` so URI-less TTS `MediaItem`s or empty lists are never forwarded to `ExoPlayer` / `DefaultMediaSourceFactory` (preventing main-thread `NullPointerException` and preserving `SilenceMediaSource`).
   - Handle `onPlayFromSearch` (`requestMetadata.searchQuery`) non-blockingly in `AutoMediaLibraryCallback` (resolving the top search match or restoring the last session when blank).
   - Wrap all `MediaLibrarySession.Callback` entrypoints (`onConnect`, `onGetLibraryRoot`, `onCustomCommand`, `onMediaButtonEvent`) and `AutoForwardingPlayer` control calls (`prepare`, `play`, `pause`, `stop`, `seekTo`) in defensive `try/catch` blocks with `AppLogger` near-logging so malformed external or open-source Android Auto requests never crash the main thread.
   - Accept all connecting controllers permissively in `onConnect` with full session, library, and player commands (including `COMMAND_SET_SPEED_AND_PITCH`), plus `sessionExtras` (`EXTRAS_KEY_CONTENT_STYLE_BROWSABLE = LIST`, `EXTRAS_KEY_CONTENT_STYLE_PLAYABLE = LIST`, `EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_NEXT = true`, `EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_PREV = true`).
   - Override `MediaSessionService.onUpdateNotification(session, startInForegroundRequired)` in `NovelAudioPlaybackService` to delegate cleanly to `ServicePlaybackStateCoordinator`, eliminating the Media3 `DefaultMediaNotificationProvider` (`1001:default_channel_id`) vs `novel_tts_channel` notification ID `1001` race.

2. **Three-paragraph Android Auto reading view (previous / current center / next)**
   - Track `previousParagraphText` and `nextParagraphText` alongside `currentParagraphText` in `PlaybackProgress` and update them on every chapter load, session restore, and paragraph transition.
   - Render a 512×512 high-contrast dark-mode Canvas artwork card (`AutoParagraphArtworkRenderer`) asynchronously on `Dispatchers.Default` (with equality memoization) showing: chapter header, muted previous paragraph on top, bold highlighted current paragraph in the center, muted next paragraph on the bottom, and `¶ A/B • 1.5x` footer. Fall back to the static book cover artwork when idle (`NONE`) or playing `AUDIO_FILE`.
   - Expose the `[previous, current, next]` paragraph window as a safe 1:1 window/period Media3 `Timeline` (`AutoParagraphWindowTimeline`) via `AutoForwardingPlayer`, firing `Player.Listener` callbacks (`onTimelineChanged`, `onMediaMetadataChanged`, `onPlaylistMetadataChanged`, `onMediaItemTransition`, `onIsPlayingChanged`, `onPlaybackParametersChanged`) so both official and open-source Android Auto clients refresh artwork, queue, and speed live. Tapping a previous or next paragraph in the queue jumps directly to that paragraph (`seekTo(mediaItemIndex, pos)`).
   - Populate `MediaMetadata.description` with the formatted 3-paragraph text (`prev`, `▶ current`, `next`) for open-source Android Auto clients that render metadata description fields directly.

3. **Direct player-bar controls (Play/Pause, Next Chapter, live Speed visible)**
   - Standard transport controls: Play/Pause (`COMMAND_PLAY_PAUSE`), Next Chapter (`COMMAND_SEEK_TO_NEXT` / `COMMAND_SEEK_TO_NEXT_MEDIA_ITEM` + slot reservation), Prev Chapter (`COMMAND_SEEK_TO_PREVIOUS` / `COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM` + slot reservation).
   - Custom layout (`buildAutoCustomLayout(speechRate)`): index 0 = live Speed toggle (`ACTION_CYCLE_SPEED`) with dynamic label (`"1.0x"`, `"1.25x"`, `"1.5x"`, `"1.75x"`, `"2.0x"`, or formatted custom rate) and dedicated vector icon (`ic_auto_speed_1x.xml`..`ic_auto_speed_2x.xml`, fallback `ic_auto_speed.xml`) pinned to `CommandButton.SLOT_FORWARD_SECONDARY` / `SLOT_BACK_SECONDARY`; indices 1–2 = `-1 ¶` (`ACTION_PREV_PARA`) and `+1 ¶` (`ACTION_NEXT_PARA`) placed in `CommandButton.SLOT_OVERFLOW`.
   - Wire `Player.COMMAND_SET_SPEED_AND_PITCH` (`getPlaybackParameters`, `setPlaybackSpeed`, `setPlaybackParameters`) in `AutoForwardingPlayer` to `AudioPlaybackCoordinator.updateSpeechRate(...)`.
   - Refresh `mediaSession.setCustomLayout(...)` and `mediaSession.setMediaButtonPreferences(...)` whenever speech rate changes (from Android Auto, phone UI, hardware buttons, or quick toolbar), whether playing or paused.

## Edge cases

- **First paragraph**: no previous paragraph → display subtle `"Start of chapter"` label and emit 2-item queue `[current, next]`.
- **Last paragraph**: no next paragraph → display subtle `"End of chapter"` label and emit 2-item queue `[prev, current]`.
- **Single-paragraph chapter**: display both boundary labels and emit 1-item queue `[current]`.
- **Very long paragraphs**: ellipsize cleanly inside bounded `StaticLayout` regions without clipping or overlap.
- **RTL / Arabic / CJK text**: render safely without throwing or corrupting line breaks.
- **`AUDIO_FILE` or `NONE` playback source**: use static cover artwork and delegate timeline/speed to `ExoPlayer`.
- **Cold-start playback**: `NovelAudioPlaybackService` started before `MainActivity` initializes coordinator cleanly and handles `prepare()` when source is `NONE`.
- **URI-less `MediaItem` or empty list**: `onSetMediaItems` / `onAddMediaItems` and `AutoForwardingPlayer` handle safely without forwarding invalid items to `DefaultMediaSourceFactory`.
- **Null `LibraryParams`**: tolerated across library callbacks without throwing.
- **Service destroyed during async render**: `artworkScope` cancelled and generation counter drops stale artwork results cleanly.
- **Android 14–17 foreground service restrictions**: `startForeground` guarded with `try/catch` and `AppLogger.w`.

## Out of scope

- Car App Library (`androidx.car.app` template screens).
- Changes to phone Reader UI / Compose screens.
- Room database schema changes.
- TTS synthesis engine changes.

## Acceptance

- `cd android-app && ./gradlew testDebugUnitTest` passes (all existing and new unit tests, 0 failures).
- `cd android-app && ./gradlew assembleRelease -PappVersionName=4.8.0` succeeds and APK signature matches permanent `release.keystore`.
- `python3 -I icm/_tools/links.py`, `python3 -I icm/_tools/check_caps.py --skip assets --skip source` (0 new/modified violations), and `python3 -I icm/_tools/check_icm.py --require-clean-specs` (post-archive) all exit 0.
