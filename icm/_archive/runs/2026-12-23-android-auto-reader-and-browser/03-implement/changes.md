# Changes

## Slice 1 — Prove car screen and WebView

- Files changed: `android-app/gradle/libs.versions.toml`, `android-app/app/build.gradle.kts`, `android-app/app/src/main/AndroidManifest.xml`.
- Files created (`P/car/`): `BookReaderCarAppService.kt`, `CarSession.kt`, `CarSurfaceScreen.kt` (template and prototype pages), `CarDisplay.kt`, `CarInput.kt` (input and frame rate meter).
- Tests added: `T/car/CarInputTest.kt` (8 tests: scroll, fling direction and decay, fling at the page end, drag stops fling, click down and up, input without a page, two for the meter).
- Deviations (additions inside the listed files):
  - The prototype has an "Auto scroll" button, because nobody can drag while the phone screen is off.
  - `CarDisplay` logs a line every 5 seconds with the frames drawn and both display states.
  - The prototype pads its pages with the stable area, so they do not jump when panning hides the host's buttons. Both areas are passed to the content.
- Device check: not done yet; the orchestrator records it here.

## Slices 2 to 7 — built together by the orchestrator

- Why: subagents were stopped by a weekly usage limit until 2026-12-26, and the user, who had opened the slice 1 prototype, asked for the real reader at once.
- Slice 1 on the Pixel 5: AutoDroid draws the Compose pages and the web page; taps and drags arrive; 34 to 45 frames per second while scrolling. Not known: drawing with the phone screen off, because the preview itself stops with the screen.
- Found: AutoDroid shows an app once, so the car screen hides the media entry. Spec requirements 2 and 3 were corrected.
- Built: still card in the car (`CarConnectionMonitor`), car shell, player bar, reader, library, chapter jumps, Audio Studio (`car/`, `car/ui/`), one browser shared by phone and car (`BrowserSession`, `BrowserPageReader`), browser tabs and web page.
- Tests: `CarLogicTest`, `CarPagesTest` (also writes pictures to `build/car-preview/`), `CarStillCardTest`. Suite: 457 tests, 0 failures. APK 4.6 MB.
- Not checked yet: the shared browser on the phone (tabs, downloads, userscripts, rotation), the car web page, lifecycle on a real host. No unit test covers `BrowserSession` or `BrowserPageReader`.

Checked on the Pixel 5 in AutoDroid's preview, 2026-12-23: opens on the current novel; player bar, library, chapter list and text size work; the three open tabs are listed and one opened at its saved paragraph, read aloud with highlight; going back to the novel kept chapter 468, paragraph 6; phone and car show the same place. No crash in the log. Still open: browser on the phone after the car used it, web next chapter, Audio Studio, voice search, a real car, screen off.

## Small addition — read with the system's default voice (asked for in chat, 2026-12-23)

- `followSystemVoice` setting, `SystemVoice.kt`, `SystemVoiceCard.kt`, changes in `TtsManager`, `CoordinatorVoiceEngine`, `AudioPlaybackCoordinator`, `SettingsRepository`, `VoiceEngineScreen`. `SpeechTextChunker` moved out of `TtsManager` for the line cap; two unused methods removed.
- Tests: `SystemVoiceTest` (4). Audio export does not use this option; it already ignores the chosen voice.
- Found by the user: speech engines other than Google's were never visible to the app, because the manifest had no `<queries>` for them. Fixed, with a test on the manifest. The player also started the engine twice at launch.

## Fix — highlight one paragraph behind the voice (reported by the user, 2026-12-23)

- Cause: the progress of a finished paragraph is stored after the voice has started the next one, and `ReaderViewModel` then took the stored paragraph as the current one. Also in the published 5.0.0.
- Fix: `ReaderContentLoader.onProgressStored` ignores the stored place of the novel being played and only ticks finished chapters. Test `lateProgressSaveDoesNotMoveTheHighlightBack` fails without it.

## Slice 8 — Harden, document, set version

- Review before release found: the web page was thrown away when the car showed another app, so reading stopped at the end of the page; and closed screens were kept in memory. Both fixed in `BrowserSession`, with `BrowserSessionTest` (4 tests).
- Version 5.1.0 (66). Release notes moved to `ui/about/ReleaseHistory.kt` for the line cap. New page `icm/docs/features/car-reader-and-browser.md`.
