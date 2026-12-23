# Sleep timer and sound cues

## What it does

- **Sleep timer:** pauses playback after a chosen time. The remaining time is shown in the dock and the toolbar.
- **Sound cues:** three short sounds: new chapter, timer ended, and novel or audio folder finished.

## How it works

**Timer.** `CoordinatorSleepTimer` counts down once a second while something plays. A pause stops the
count and keeps the rest; play continues with it. `stop()` sets the remaining time to zero, so the next play
starts with the full time. At zero it plays the timer sound and calls `pause()`. The toolbar button steps
through off, 15, 30, 45 and 60 minutes; the dialogs also set other values. A new value starts at once.

The chosen minutes are stored, so the timer runs again on the next day until the user switches it off.

**Sounds.** `AudioCueManager` creates three small WAV files in code on first use, keeps them in the cache
folder and loads them into a `SoundPool`. If that fails it uses `ToneGenerator` beeps.

| Sound | Played by |
|---|---|
| Chapter | `ChapterTransitionController`, `CoordinatorSpeechQueue` (prepared chapter), browser next page |
| Timer | `CoordinatorSleepTimer` |
| Finished | `ChapterTransitionController` at the end of a novel, `CoordinatorAudioFileDelegate` at the end of a list |

## Key files

| File | Job |
|---|---|
| `playback/CoordinatorSleepTimer.kt` | Countdown and presets |
| `playback/AudioCueManager.kt` | Sound creation and playback |
| `playback/AudioPlaybackCoordinator.kt` | `setSleepTimer`, `cycleSleepTimer`, state flows |
| `playback/QuickToolbarForegroundService.kt` | `formatSleepTimer` |
| `ui/reader/components/ReaderDialogs.kt` | Timer dialog |

## Settings and stored data

- `sleepTimerMinutes` in `SharedTtsSettings`, the same for reader and browser. 0 means off.
- `soundCuesEnabled` in `ReaderSettings`, on by default. It covers all three sounds.
- WAV files in `cacheDir/sound_cues/`. They are made again when missing.

## Invariants

- The countdown runs in the coordinator, never in a screen, so it works with the screen off.
- A change in settings that comes back through the settings flow must not restart a timer with the same value;
  the coordinator compares before it calls `setSleepTimer`.
- Sounds use `USAGE_MEDIA`, so they follow the media volume.
- Creating the files happens on a background thread. A sound that is not ready yet falls back to a beep.
- The timer pauses, it does not stop: the session stays and play continues at the same paragraph.

## Tests

`playback/AudioCueManagerTest.kt`, `playback/QuickToolbarFormattingTest.kt`. There is no test of the countdown
itself yet.

## How to extend

- **New preset:** the list in `cycleSleepTimer`, and the buttons in the dialogs.
- **"Until the end of the chapter":** add a mode next to the minutes, and let the speech queue pause in
  `onDone` for the last paragraph instead of preparing the next chapter.
- **New sound:** a `generate…Pcm()` function with soft start and end, a file name, a sound id and a `play…()`
  function that checks `isSoundEnabled()`. Use a new file name when you change an existing sound, because the
  cached file is not rebuilt.
