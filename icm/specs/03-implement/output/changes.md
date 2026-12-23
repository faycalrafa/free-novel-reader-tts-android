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
