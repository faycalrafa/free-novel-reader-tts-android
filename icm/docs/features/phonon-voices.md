# Phonon Voices

## What it does

A companion app, installed beside BookReader, that gives Android natural voices which run on the phone, also
offline. It is a normal speech engine, so BookReader and other apps can use it.

- 107 built-in voices in English (US and British), French, German, Spanish (Spain and Mexico) and Portuguese
  (Brazil), 12 of them character voices.
- Language packs as downloads of about 105 MB: Arabic, Dutch, Finnish, Hindi, Italian, Japanese, Korean,
  Norwegian, Polish and Swedish.
- The app plays samples, sets the voice used when an app names none, and adds or removes packs.
- The Studio tab turns typed or pasted text into speech: listen, or make a WAV or MP3 file to share or save.
- A button in the top bar opens BookReader, or downloads and installs it.
- The app is in English and Arabic, see [`arabic-and-languages.md`](arabic-and-languages.md).

## How it works

**Engine.** `PhononService` is a `TextToSpeechService`. `PhononEngine` calls the native `xn-ptts` library through
JNA, one call at a time, and streams 24 kHz mono audio. A stop is noticed between pieces of audio. On arm64 phones
without the faster processor instructions `CpuSupport` loads a second, plainer library. `VoiceCatalog.forText`
swaps the voice when the text is mostly in a script it cannot read (Arabic text, English voice): such a pair
gives long nonsense.

**Model copy.** The runtime reads files, so `ModelFiles` copies the built-in model out of the APK on first use,
into a folder named after the model id, and removes older ones.

**Packs.** `PackInstaller` downloads a ZIP, checks its size and SHA-256, writes only the expected file names and
renames the finished folder into place. `PackDownloads` keeps running when the screen is closed.

**Speed and pitch.** `SpeedAndPitch` applies Android's rate (0.5 to 3) and pitch (0.5 to 2) with Media3's Sonic
processor.

**Studio.** `StudioExport` cuts the text into pieces, speaks them into a WAV or MP3 file, and keeps running when
the screen is left; the screen stays on while it works. Speed is 0.5 to 3. Arabic text without the Arabic voice
leads to the Languages tab. Saved files go to `Download/Phonon Voices`.

**BookReader button.** `BookReaderInstaller` downloads `app-release.apk` of the latest
release, refuses a damaged file or one not signed with this app's certificate, and opens Android's installer.

**Install from BookReader.** `PhononEngineManager` reads `phonon-engine.json` from the latest release, downloads
`phonon-engine.apk`, checks its SHA-256 and opens Android's installer. The card in Voice Engine & Voices offers
get, update, use and manage. It looks for a new version at most once an hour, and asks again before every download.

**Guarded release.** The `phonon` job of `.github/workflows/release.yml` runs after BookReader's release.
`release_plan.py` hashes the committed files of the module, without Markdown, tests and itself. Same hash as the
last published engine: that APK is copied to the new release. Different hash: it is built, and `versionCode` must
be higher than the published one, else the job fails.

## Key files

Paths on this page under `android-app/phonon/` are written from that folder.

| File | Job |
|---|---|
| `src/main/java/com/novelarrow/phonon/service/PhononService.kt` | Android engine interface |
| `src/main/java/com/novelarrow/phonon/engine/PhononEngine.kt`, `engine/PhononTTS.kt` | Models and native calls |
| `engine/VoiceCatalog.kt`, `src/main/assets/voices.json` | Voices |
| `engine/LanguagePacks.kt`, `engine/PackInstaller.kt`, `engine/PackDownloads.kt` | Packs |
| `ui/PhononScreen.kt` and its tabs | Screens |
| `ui/StudioTab.kt`, `ui/StudioControls.kt`, `studio/` | Studio: screen, pieces, WAV, MP3, saving and sharing |
| `ui/BookReaderButton.kt`, `engine/BookReaderInstaller.kt` | Open or install BookReader |
| `tools/prepare.sh`, `tools/release_plan.py` | Build inputs and release decision |
| `data/updater/PhononEngineManager.kt`, `ui/settings/PhononEngineCard.kt` (BookReader) | Install and use |

## Settings and stored data

The engine app keeps the model and packs in its no-backup files, and the default voice and a dismissed hint in
`SharedPreferences`, as well as the interface language and the Studio voice, speed and format. BookReader keeps the downloaded APK in its update cache. Speech is made on the phone; no text
or audio leaves it.

## Invariants

- BookReader stores the engine's package name and the voice names. Do not rename them.
- `phonon-engine.apk` is uploaded last, to BookReader's release: versions up to 5.1.0 take the first APK of the
  newest release.
- The APK is signed with the same permanent key as BookReader.
- The models are licensed CC BY-NC 4.0: non-commercial use only. Keep the licence files in the APK.
- `prebuilt/` is built by `prepare.sh` and never committed.

## Tests

In `android-app/phonon/src/test/`: `CpuSupportTest`, `PackInstallerTest`, `SpeedAndPitchTest`, `VoiceCatalogTest`,
`VoiceFilterTest`,
`StringsTest`, `AppLanguageTest`, `BookReaderInstallerTest` and `studio/`. `src/androidTest/` holds `EngineSpeaksTest`, which needs a device or emulator. In BookReader:
`data/updater/PhononEngineManagerTest.kt`. `release_plan.py --self-test` checks the release decision.

## How to extend

- **New language pack:** an entry in `LanguagePacks.ALL` with size, SHA-256 and voice names, and a sample sentence
  in `SampleTexts`.
- **New runtime or model version:** change the pinned commit or APK in `tools/prepare.sh`, run it, update
  [`icm/_rules/11-stack-adapters.md`](../../_rules/11-stack-adapters.md), and try the release build on a device.
- **Every change of the module:** raise `versionCode` in its `build.gradle.kts`.
