# Phonon Voices — context

One job: an Android text-to-speech engine app (`com.novelarrow.phonon`) that speaks with Phonon models on the phone.

## Public interfaces

- `service/PhononService` — `TextToSpeechService` (`android.intent.action.TTS_SERVICE`), used by any app.
- `service/TtsDataActivity` — answers `CHECK_TTS_DATA` and `GET_SAMPLE_TEXT`.
- `MainActivity` — Voices, Studio, Languages and About tabs, and the BookReader button.
- `tools/prepare.sh` — builds `prebuilt/` (model, voices, licences, native libraries).
- `tools/release_plan.py` — release decision: build or copy the last published APK.

## Data and state

- `noBackupFilesDir/models/<model id>/` — the built-in model copied from the APK.
- `noBackupFilesDir/packs/<code>-<hash>/` — downloaded language packs.
- `SharedPreferences` `phonon` — `defaultVoice`, `guideDismissed`, interface language, Studio voice, speed and format.
- `src/main/assets/voices.json` — the built-in voices.

## Invariants and gotchas

- Package name and voice names are stored by BookReader; never rename them.
- The native library takes one call at a time; `PhononEngine` holds a lock. Stopping speech must not take it.
- JNA reaches code by name: keep the rules in `proguard-rules.pro`, and check the release build.
- Models are CC BY-NC 4.0: non-commercial use only.
- `prebuilt/` is not in git. Asset merging fails until `prepare.sh` has run.
- Raise `versionCode` with every change of the module.
- This module shares no code with `:app`.
- Every new text goes to `values/` and `values-ar/`; `StringsTest` checks it.

## Applies

- [`icm/_rules/06-observability-and-errors.md`](../../icm/_rules/06-observability-and-errors.md) — log every failure (`Log.w` here)
- [`icm/_rules/07-file-size-and-boundaries.md`](../../icm/_rules/07-file-size-and-boundaries.md) — 500-line cap
- [`icm/_rules/11-stack-adapters.md`](../../icm/_rules/11-stack-adapters.md) — versions, commands, signing

## Deep docs

- [`icm/docs/features/phonon-voices.md`](../../icm/docs/features/phonon-voices.md) — engine, packs, install and release
