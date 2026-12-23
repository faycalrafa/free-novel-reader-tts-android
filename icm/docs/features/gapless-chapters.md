# Gapless chapters

## What it does

Keeps the pause between two chapters as short as the speech engine allows. The next chapter is read
from disk and parsed early, and its first paragraph waits in the engine's queue behind the last one.
The same code makes manual chapter changes safe against quick taps and pauses.

## How it works

**Automatic change**

1. When a chapter starts to speak, `ChapterTransitionController.followingChapter()` begins to load the one
   after it through `ChapterPreloader`.
2. When the last readable paragraph starts, `CoordinatorSpeechQueue.prepareNextChapter()` adds the first
   readable paragraph of the next chapter to the engine with `QUEUE_ADD` and an epoch of its own.
   If the load finishes later than that, `onFollowingLoaded` calls it again.
3. When the last paragraph ends, the queue checks that the prepared chapter is still the right one, plays
   the chapter sound and waits.
4. The first callback with the new epoch commits the chapter: `onPreparedChapterStarted` moves the session.
   The engine never stopped.

**When the prepared chapter is not right any more** (chapters reordered, filters changed, file edited,
auto-next switched off) the engine queue is emptied and the normal change runs.

**Normal change.** `ChapterTransitionController.request(±1)` runs at most one change. A second tap replaces
the running load and counts from its target, so two quick taps move two chapters. A pause stops the load
but keeps the target, and play continues to it. The end of the novel plays the folder sound and pauses.

**Chapters without text** are skipped. The fifth in a row, or the first with auto-next off, pauses with a
message.

## Key files

| File | Job |
|---|---|
| `playback/ChapterPreloader.kt` | Loads and parses, keeps the last 3 chapters, joins running loads |
| `playback/ChapterTransitionController.kt` | Chapter requests, pending target, following chapter |
| `playback/CoordinatorSpeechQueue.kt` | Prepares, confirms and commits the next chapter |
| `playback/CoordinatorPlaybackNavigator.kt` | Moves the session |

## Settings and stored data

- `autoNextChapter` in `ReaderSettings` switches the automatic change.
- Nothing is stored. The cache key is the chapter id plus file address, size, date and `ParseKey`.
- The log line `Chapter gap: <ms> ms (prepared=<true|false>)` shows the real pause of each change.

## Invariants

- `confirm()` compares the paragraph list by identity (`===`). Keep giving out the cached list, not a copy.
- Only the cached chapter list may be read on the main thread, so an unknown list means "not loaded".
- Anything that changes a chapter file must call `ChapterPreloader.invalidate(chapterId)`.
- Loads run in the preloader's own scope. Cancelling a caller must not cancel a load others wait for.
- Finished progress is stored for the old chapter before the session moves.
- Web pages have no prepared chapter: the next page exists only after it has loaded.

## Tests

`playback/ChapterPreloadAndQueueTest.kt` covers preparation, stale callbacks, seeks, filter changes,
reordered chapters, empty chapters and the watchdog. `playback/PlaybackPositionTest.kt` covers manual
changes. The real gap can only be measured on a phone.

## How to extend

- **Prepare more than one paragraph ahead:** change `prepareNextChapter()` and what
  `commitPreparedChapter()` sets as the last queued index.
- **A new reason to reject a prepared chapter:** add it to `currentFollowing()` in the controller, so both
  the prepare and the confirm step see it.
- **A bigger cache:** `MAX_CHAPTERS` in the preloader. Long chapters cost memory.
