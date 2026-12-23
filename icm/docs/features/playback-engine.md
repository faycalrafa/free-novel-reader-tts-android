# Playback engine

## What it does

Speaks library chapters and web pages with Android's text-to-speech, and plays exported audio files.
All three share one set of controls. Playback goes on with the screen off.

## How it works

`AudioPlaybackCoordinator` is an object and the only owner of playback. Screens, notification, tile,
car and volume keys call it, and read `playbackProgressState`. It is made of delegates:

| Delegate | Owns |
|---|---|
| `CoordinatorPlaybackNavigator` | The session: source, novel, chapter, paragraphs, index |
| `CoordinatorSpeechQueue` | What is in the speech engine's queue, and its callbacks |
| `CoordinatorVoiceEngine` | Speed, pitch, voice, engine |
| `ChapterTransitionController` | Changing chapter, loading the following one |
| `CoordinatorSessionRestorer` | Loading a session from storage or by id |
| `CoordinatorSleepTimer`, `CoordinatorAudioFileDelegate` | Timer; audio files and playlists |

- **Sessions.** Everything that replaces the session calls `beginSession()` and gets a ticket. A slow load
  whose ticket is old is dropped. `takeAutoPlay` makes sure a pause during loading wins.
- **Speech queue.** The spoken paragraph and one more are in the engine. Each filling has an *epoch*, part
  of the utterance id (`para_<index>_<epoch>`). After a seek the epoch is new, so late callbacks of the
  old queue are ignored. Callbacks are moved to the main thread in order.
- **Watchdog.** It looks every 3 seconds and speaks the paragraph again after 4.5 seconds without a sign of
  life (6 seconds during a chapter change).
- **Errors.** A failed paragraph is skipped. Three in a row pause with a message.
- **Service.** `NovelAudioPlaybackService` holds the media session. For speech its `ExoPlayer` plays
  silence, which gives the system a real player; for audio files it plays the file.
- **Interruptions.** `TelephonyAudioInterruptionCoordinator` pauses for calls and short focus loss and
  resumes 600 ms after. A pause by the user cancels that resume. Unplugged headphones pause at once.

## Key files

| File | Job |
|---|---|
| `playback/AudioPlaybackCoordinator.kt` | Entry point and wiring |
| `playback/CoordinatorPlaybackNavigator.kt` | Session and paragraph or chapter moves |
| `playback/CoordinatorSpeechQueue.kt` | Queue, epochs, watchdog, errors |
| `playback/TtsManager.kt` | Wrapper around `TextToSpeech`, splits long text |
| `playback/CoordinatorSessionRestorer.kt` | Restore, play by novel and chapter id |
| `playback/NovelAudioPlaybackService.kt` | Foreground service, media session, wake lock |
| `playback/ExoAudioFileDelegate.kt`, `playback/CoordinatorAudioFileDelegate.kt` | Audio files |
| `playback/TelephonyAudioInterruptionCoordinator.kt` | Audio focus and calls |

## Settings and stored data

Reading position goes to the library; the last web page goes to `BrowserPlaybackSessionManager`. On play
with an empty player, `restoreLastHearingSession` uses the last active novel, or the last web page if
that was read since the process started. `autoNextChapter` and `autoNextOnFinishedPage` decide what
happens at the end.

## Invariants

- Never create `TtsManager` outside the coordinator. The audio export has its own `TextToSpeech` instance.
- Start a new epoch *before* stopping the engine.
- `TtsManager.speak` asks the engine for as little as possible: each engine call delays the speech.
- `ExoPlayer` is built with `handleAudioFocus = false`; focus belongs to the interruption coordinator.
- A session with nothing to read must end paused, never "playing" in silence.

## Tests

`playback/PlaybackPositionTest.kt`, `playback/ChapterPreloadAndQueueTest.kt`,
`playback/HeadlessPlaybackByIdTest.kt`, `playback/TelephonyAudioInterruptionCoordinatorTest.kt`,
`playback/AudioFilePlaybackCoordinatorTest.kt`, `playback/Milestone3Challenger2Test.kt`.

## How to extend

- **New control:** add the function to the navigator, expose it on the coordinator, then call it from the UI.
  Do not add state to the UI.
- **New source of text:** add a `PlaybackSource`, a `play…` function that calls `beginSession()`, and a case
  in `advance()` of the speech queue and in `nextChapter()` of the navigator.
- **New speech setting:** put it in `CoordinatorVoiceEngine` and re-speak the current paragraph, because the
  queued one has the old value.
