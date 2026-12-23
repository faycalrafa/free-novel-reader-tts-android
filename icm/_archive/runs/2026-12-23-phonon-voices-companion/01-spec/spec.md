# Specification — Phonon voices companion app

Status: auto-approved 2026-12-23 (auto-proceed)

## Goal

A second Android app, "Phonon Voices", that runs Gradium's Phonon speech models as a standard Android speech
engine. BookReader offers it, installs it and uses it like any other engine. Its APK is published on the same
GitHub release as BookReader, and is rebuilt only when its own sources changed.

## Requirements

1. New Gradle module `android-app/phonon` (`com.novelarrow.phonon`) on the official runtime `gradium-ai/xn-ptts` v0.10.1.
2. The multilingual model with its 107 voices (English, French, German, Spanish, Portuguese) is inside the APK.
   Speech works offline right after installing.
3. Ten more languages, Arabic first, are optional downloads, checked by SHA-256, and can be removed.
4. Speaking rate (0.5 to 3) and pitch from Android are followed. Stop is immediate.
5. Same colours, shapes and type as BookReader, Dark and Light. Voice list with preview, languages, credits.
6. BookReader's Voice Engine page can download, install, update and select the engine.
7. BookReader's audio export uses the chosen engine instead of the phone's default one.
8. The "Use the phone's default voice" switch is gone (already done in the working tree).
9. CI publishes `phonon-engine.apk` and `phonon-engine.json` on BookReader's release. Unchanged sources: the
   previous APK is copied, nothing is built.
10. BookReader's updater, also in versions already installed, never offers the engine APK as a BookReader update.

## Edge cases

- Phone without the ARMv8.2 instructions: a slower library is loaded instead of crashing.
- First start: the model is copied from the APK; speech waits for it. Too little storage: a readable message.
- Interrupted or damaged download: nothing half-installed stays. Pack removed while its voice is chosen: a built-in
  voice of the engine speaks. Offline or no release yet: the card in BookReader says so and offers a retry.
- Engine sources changed without a higher `versionCode`: the engine job fails with a message; BookReader is still released.
- Engine uninstalled while selected: Android falls back to the default engine.

## Out of scope

- Importing custom voices, word highlighting, pause length, volume boost, direct boot, NPU.
- Changing BookReader's three voice languages (English, Arabic, French).

## Acceptance

- Unit tests of both modules pass; release builds of both pass.
- On an x86_64 emulator the installed release engine speaks English, French and Arabic through `TextToSpeech`,
  a higher rate gives shorter audio, and BookReader lists and uses it.
