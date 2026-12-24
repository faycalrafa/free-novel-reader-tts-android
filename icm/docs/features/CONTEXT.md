# Features

One job: one page per app feature, describing what the code does now. Read the page before you change the feature, and update it in the same change.

## Path rules

Source paths in these pages are relative to `android-app/app/src/main/java/com/novelarrow/reader/`.
Test paths are relative to `android-app/app/src/test/java/com/novelarrow/reader/`. Paths that start
with `res/` are under `android-app/app/src/main/`. Every page has the same seven sections.

## Reading and listening

| Page | Covers |
|---|---|
| [`library-and-progress.md`](library-and-progress.md) | Folder import, scans, Room storage, reading progress, archive |
| [`chapter-parsing-and-filters.md`](chapter-parsing-and-filters.md) | File to paragraphs, selectors, skips, pronunciation |
| [`book-import.md`](book-import.md) | PDF, EPUB and other books as novels |
| [`reader-view.md`](reader-view.md) | Reader screen, dock, how it follows the player |
| [`playback-engine.md`](playback-engine.md) | Coordinator, sessions, speech queue, interruptions |
| [`gapless-chapters.md`](gapless-chapters.md) | Preloading and queueing the next chapter, chapter changes |
| [`voices-and-speech-engines.md`](voices-and-speech-engines.md) | Engine choice, voices per language, speed and pitch |
| [`phonon-voices.md`](phonon-voices.md) | Companion speech engine app: voices, packs, install, guarded release |
| [`sleep-timer-and-sound-cues.md`](sleep-timer-and-sound-cues.md) | Countdown and the three short sounds |

## Controls outside the app

| Page | Covers |
|---|---|
| [`media-card-and-notification.md`](media-card-and-notification.md) | Media session, playback notification, drawn card |
| [`android-auto.md`](android-auto.md) | Browse tree, search, car player behaviour |
| [`car-reader-and-browser.md`](car-reader-and-browser.md) | Reader, library and browser tabs on the AutoDroid screen |
| [`quick-toolbar-tile-and-hardware-buttons.md`](quick-toolbar-tile-and-hardware-buttons.md) | Second notification, Quick Settings tile, volume keys |

## Browser

| Page | Covers |
|---|---|
| [`browser-and-reader-mode.md`](browser-and-reader-mode.md) | WebView, tabs, live reading, reading mode, next page |
| [`userscripts.md`](userscripts.md) | Script storage, injection, page API |
| [`web-novel-downloads.md`](web-novel-downloads.md) | Chapter downloads, batch loop, other files |

## Tools and app-wide

| Page | Covers |
|---|---|
| [`ambient-animations.md`](ambient-animations.md) | Scenes shared by the media card, reader and picker |
| [`code-editor.md`](code-editor.md) | Native editor for chapters, page source and scripts |
| [`audio-studio-export.md`](audio-studio-export.md) | Text to MP3 or WAV, fusion, zip, audio library |
| [`settings-and-themes.md`](settings-and-themes.md) | Settings files, shared speech settings, Dark and Light |
| [`arabic-and-languages.md`](arabic-and-languages.md) | Interface language, Arabic layout, font and reading |
| [`backup-and-restore.md`](backup-and-restore.md) | Hidden backup files and restore after reinstall |
| [`app-updates.md`](app-updates.md) | GitHub release check, version order, installer |
| [`logging-and-diagnostics.md`](logging-and-diagnostics.md) | Logs, crash capture, reading a shrunk stack trace |
| [`onboarding-and-sharing.md`](onboarding-and-sharing.md) | First start, permissions, share in and out |

## Applies

- [`icm/_rules/03-docs-and-context-sync.md`](../../_rules/03-docs-and-context-sync.md)
- [`icm/docs/architecture/android-guidelines.md`](../architecture/android-guidelines.md) — contracts that hold for every feature
