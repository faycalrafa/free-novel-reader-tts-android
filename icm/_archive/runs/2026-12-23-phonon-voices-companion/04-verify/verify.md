# Verification — Phonon voices companion app

Run slug: `phonon-voices-companion` · Plan: `icm/specs/02-plan/output/master-plan.md`

## Commands run

| Command | Result |
|---|---|
| `./gradlew :app:testDebugUnitTest :phonon:testDebugUnitTest :app:assembleRelease :phonon:assembleRelease` | pass: 473 + 26 tests, 0 failures; APKs 4.6 MB and 102 MB |
| `EngineSpeaksTest` on an Android 14 x86_64 emulator | pass: 3 of 3 (English, French, faster rate, voice list) |
| Release APKs of both apps on the emulator | pass: Arabic pack downloaded; engine selected in BookReader and kept after a restart; mixed English/Arabic chapter read to the end with Alfie and Bilal; MP3 export 20.2 s |
| `release_plan.py --self-test`, workflow parsed as YAML | pass |
| `python3 -I icm/_tools/links.py`, `check_caps.py`, `check_icm.py --require-clean-specs` | pass |

Not tested: a real phone (speed, ARM library, plain ARM library), download and install of the engine from inside
BookReader (needs the published release), listening by ear.

## Context Sync

- [x] `android-app/phonon/CONTEXT.md`, `android-app/CONTEXT.md`, `CONTEXT.md`, `AGENTS.md`
- [x] `icm/_rules/11-stack-adapters.md`
- [x] `icm/docs/features/` and `icm/docs/history.md`
- [x] Run archived and indexed

## Decisions made (auto-proceed)

- A standard Android speech engine instead of a private link: BookReader needs no special playback path.
- Official runtime 0.10.1 instead of the patched 0.7.0; the five-language model of phononAndroid 2.0.9, reduced to 8 bits.
- French, German, Spanish and Portuguese are built in too: they are in the same model as English.
- The engine APK is published on BookReader's release, uploaded last, because old versions take the first APK.
- Voices are chosen per language in exports as well.

## Verdict

pass
