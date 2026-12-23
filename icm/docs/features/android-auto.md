# Android Auto

## What it does

Makes the app a media app in the car: browse novels, chapters and exported audio, search by voice, continue
the last novel, and see the paragraph card as the cover. The user can change speed and paragraph there.

## How it works

`NovelAudioPlaybackService` is a Media3 `MediaLibraryService`. `res/xml/automotive_app_desc.xml` declares
the app as `media`: the car draws lists and player from the session. In AutoDroid the app has its own screen
instead, see [`car-reader-and-browser.md`](car-reader-and-browser.md).

**Browse tree** (`AutoMediaLibraryProvider`)

```text
root
  Continue       the last active novel
  Novels         every novel that is not archived
    novel        "Continue", then its chapters
                 above 100 chapters: folders of 100
  Audio Studio   folders and MP3 files in Downloads/BookReader
```

Ids are built and read by `AutoMediaIds`, for example `chapter:<novel>:<chapter>` with encoded parts.

**Playing.** `AutoMediaLibraryCallback` turns the chosen id into a coordinator call
(`playNovelChapterById`, `playAudioFile`). An item without id restores the last session. A voice search
plays the first match among novels, chapters and audio files.

**Player.** `AutoForwardingPlayer` stands between the session and `ExoPlayer`:

- It blocks every playlist change. The items have no address to play, so `ExoPlayer` would fail on them.
- It reports playing state, position and speed of the coordinator instead of the silent base player.
- "Next" and "previous" change the chapter.
- `AutoParagraphWindowTimeline` shows previous, current and next paragraph as the queue. Choosing one seeks.

`AutoForwardingListener` wraps listeners of the base player, so they only ever see that timeline. Mixed
timelines crashed Media3 with an `IllegalStateException`.

## Key files

| File | Job |
|---|---|
| `playback/AutoMediaLibraryProvider.kt` | Browse tree, search, resume item |
| `playback/AutoMediaLibraryCallback.kt` | Session callbacks, id to action |
| `playback/AutoMediaIds.kt` | Media ids |
| `playback/AutoForwardingPlayer.kt`, `playback/AutoForwardingListener.kt` | Player seen by the car |
| `playback/AutoParagraphWindowTimeline.kt` | Paragraph queue, speed label |
| `playback/MediaSessionPlayerDelegate.kt` | Speed and paragraph buttons |
| `playback/AutoParagraphArtworkRenderer.kt` | The cover |

## Settings and stored data

None of its own. It reads the library, the audio folder and the speech settings. Speed buttons step through
1.0, 1.25, 1.5, 1.75 and 2.0 and are stored like in the app.

## Invariants

- The service initializes the coordinator in `onCreate`: the car can start the app without any screen.
- `onConnect` accepts every controller, and no callback may throw. Errors are logged and a fallback is returned.
- Suspend work in callbacks goes through `futureFromSuspend`.
- Keep lists short: `CHAPTER_CHUNK_SIZE` is 100, and the provider respects page and page size.
- Clamp every index that goes to Media3 to the current timeline.
- When a car or another controller is connected, volume is not taken over by the hardware button feature.

## Tests

`playback/AutoMediaLibraryProviderTest.kt`, `playback/AutoMediaLibraryCallbackTest.kt`,
`playback/AutoParagraphTimelineIntegrationTest.kt`, `playback/HeadlessPlaybackByIdTest.kt`.

## How to extend

- **New folder in the tree:** a new id type in `AutoMediaIds` (build and parse), a branch in `getChildren` and
  `getItem`, and a test that opens it.
- **New playable item:** also handle its id in `dispatchMediaItemId`.
- **New button:** see [`media-card-and-notification.md`](media-card-and-notification.md).
