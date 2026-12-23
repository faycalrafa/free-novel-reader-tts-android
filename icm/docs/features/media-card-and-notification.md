# Media card and notification

## What it does

Shows playback on the lock screen, in the notification shade and in the car. While text is read, the
cover is a drawn card with the previous, current and next paragraph, the position and the speed.

## How it works

1. The coordinator calls `NovelAudioPlaybackService.updatePlaybackState`, which goes to
   `ServicePlaybackStateCoordinator`.
2. That class builds `AutoParagraphCardInput` from the progress state. If a card for exactly this input
   exists it is used at once. If not, the old card stays until the new one is drawn on a background
   thread, so the cover never flashes.
3. `AutoParagraphArtworkRenderer` draws 512 x 512 pixels in three layers: scene background, text, scene
   foreground. The text layer is cached, so an animation frame only redraws the scene.
4. Metadata goes to `AutoForwardingPlayer`, and `PlaybackNotificationBuilder` makes the notification.
5. While playing, `CardAnimationController` produces a frame every 250 ms and `postCard` publishes it. Two
   bitmaps take turns, because the one in the notification must not be drawn on.

**Titles.** While text is read, title and artist are empty (a zero-width space), so the system does not
print them over the card. Audio files show normal titles and the book cover.

**Seek bar.** Speech has no length, so each paragraph counts as one second. `handleSeekTo` turns a position
back into a paragraph.

**Buttons.** Notification: previous chapter, play or pause, next paragraph, previous paragraph, next
chapter, CSS selector. Media session: speed, one paragraph back, one paragraph forward.

## Key files

| File | Job |
|---|---|
| `playback/NovelAudioPlaybackService.kt` | Service, session, intents, `PlaybackProgress` |
| `playback/ServicePlaybackStateCoordinator.kt` | Card, metadata, notification, foreground state |
| `playback/AutoParagraphArtworkRenderer.kt` | Draws the card |
| `playback/CardAnimationController.kt` | Frame loop and scene clock |
| `playback/MediaCardPalettes.kt` | Colours per theme |
| `playback/PlaybackNotificationBuilder.kt` | Channel, cover, notification actions |
| `playback/MediaSessionPlayerDelegate.kt` | Session buttons and custom commands |

## Settings and stored data

- `mediaCardAnimationTheme` picks the scene; a change redraws the card through `refreshMediaCardAnimation()`.
- Channel `novel_tts_channel`, notification id 1001. Nothing else is stored.

## Invariants

- `onUpdateNotification` is overridden without calling `super`. Otherwise Media3 posts its own notification
  with the same id on another channel.
- State changes run on the main thread; drawing never does. A drawn card is dropped when
  `artworkGeneration` moved on in the meantime.
- Never draw on the bitmap in `shownCard`.
- An animation frame updates metadata only (`notifyMetadataOnlyChanged`). Sending the timeline as well
  makes Android Auto reload its queue.
- The scene clock continues where it stopped. It must not restart per paragraph.

## Tests

`playback/AutoParagraphArtworkRendererTest.kt`, `playback/AutoParagraphTimelineIntegrationTest.kt`,
`ambient/AmbientSceneTest.kt` (contrast of the card text).

## How to extend

- **New text on the card:** add it to `AutoParagraphCardInput`, which is also the cache key, and draw it in
  `buildTextLayer`. Then look at the preview pictures.
- **New session button:** add an action constant, list it in `buildAvailableSessionCommands`, handle it in
  `handleCustomAction` and add a `CommandButton`.
- **New notification button:** a `PendingIntent` with its own request code and a case in `onStartCommand`.
