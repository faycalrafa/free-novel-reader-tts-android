## Slice 1 — Module, runtime and model preparation

- Files changed: `android-app/settings.gradle.kts`, `android-app/gradle/libs.versions.toml`, `android-app/phonon/` (new:
  `build.gradle.kts`, `proguard-rules.pro`, `.gitignore`, `tools/prepare.sh`, manifest, resources, `assets/voices.json`,
  `engine/PhononTTS.kt`, `engine/CpuSupport.kt`).
- Tests added: `engine/CpuSupportTest.kt` (4 cases).
- Deviations: none. `/tmp` was too small for the build, so the scratchpad `prepare` work folder is a symlink to
  `android-app/phonon/build/prepare`.

## Slice 2 — Speech engine and language packs

- Files changed: `android-app/phonon/src/main/java/com/novelarrow/phonon/` (new: `PhononApp.kt`, `engine/VoiceCatalog.kt`,
  `LanguagePacks.kt`, `PackInstaller.kt`, `PackDownloads.kt`, `ModelFiles.kt`, `PhononEngine.kt`, `SpeedAndPitch.kt`,
  `PhononSettings.kt`, `service/PhononService.kt`, `service/TtsDataActivity.kt`), manifest, `res/xml/tts_engine.xml`.
- Tests added: `VoiceCatalogTest`, `PackInstallerTest`, `SpeedAndPitchTest`, instrumented `EngineSpeaksTest` (built, not run).
- Deviations: none.

## Slice 3 — Companion app screens

- Files changed: `android-app/phonon/src/main/java/com/novelarrow/phonon/` (new: `MainActivity.kt`, `theme/Theme.kt`,
  `theme/Color.kt`, `ui/PhononScreen.kt`, `ui/VoicesTab.kt`, `ui/LanguagesTab.kt`, `ui/AboutTab.kt`, `ui/VoicePreview.kt`;
  edited: `engine/PhononSettings.kt`, `isGuideDismissed` only), manifest.
- Tests added: `ui/VoiceFilterTest.kt` (4 cases).
- Deviations: none. The screens were not run on a device.

## Slice 4 — BookReader installs and uses it

Files (paths under `android-app/app/src/`):
- `main/.../data/updater/PhononEngineManager.kt` (new)
- `main/.../ui/settings/PhononEngineCard.kt` (new)
- `main/.../ui/settings/VoiceSelectionContent.kt`
- `main/.../data/updater/AppUpdateManager.kt`
- `main/.../data/export/AudioExportEngine.kt`
- `main/.../playback/AudioExportJobs.kt`

Tests added: `PhononEngineManagerTest.kt` (parser, status), `AppUpdateManagerTest.engineApkIsNotTakenForTheAppUpdate`.

Deviations: none.
- Review fix (orchestrator): `PhononEngineManager` asks for the release description at every download, and an offline check is repeated on the next resume.

## Slice 5 — Guarded release, version and docs

Files: `android-app/phonon/tools/release_plan.py` (new), `.github/workflows/release.yml` (job `phonon`, v5.2.0),
`android-app/app/build.gradle.kts`, `AppUpdateManager.kt`, `ReleaseHistory.kt`, `AGENTS.md`, `CONTEXT.md`,
`android-app/CONTEXT.md`, `android-app/phonon/CONTEXT.md` (new), `icm/_rules/11-stack-adapters.md`,
`icm/docs/` (new `features/phonon-voices.md`; updated feature pages and `history.md`), `README.md`.

Tests added: `release_plan.py --self-test` (four cases).

Deviations: none.

Open risk: a push that republishes the same tag without a version bump re-uploads BookReader's APKs after the
engine APK already there; until the `phonon` job re-uploads it (or if that job fails), the engine APK may be the
first asset, which versions up to 5.1.0 would take as their update.

## After the slices — found on the emulator (orchestrator)

- A chapter export read Arabic with the English voice and gave 47 s of partly nonsense audio. New `playback/VoiceChoice.kt`
  (used by `CoordinatorSpeechQueue` and `AudioExportJobs`), `voiceNameFor` in `ExportRequest` and `SpeechFileSynthesizer`,
  and `VoiceCatalog.forText` in the engine. Tests: `VoiceChoiceTest`, one more in `VoiceCatalogTest`. The same export is now 20 s.
