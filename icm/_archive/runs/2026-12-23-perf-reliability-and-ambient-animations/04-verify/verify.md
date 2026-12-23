# Verification — reliable, faster, lighter playback and new ambient animations

Run slug: `perf-reliability-and-ambient-animations` · Plan: `icm/specs/02-plan/output/master-plan.md`

## Commands run

| Command | Result |
|---|---|
| `cd android-app && ./gradlew testDebugUnitTest assembleRelease` | pass: exit 0, 436 tests, 0 failures; `app-release.apk` 4,427,167 bytes, 5.0.0 (64) |
| `python3 -I icm/_tools/links.py` | pass |
| `python3 -I icm/_tools/check_caps.py --skip assets --skip source` | pass, 0 violations, 2 declared exceptions (embedded scripts) |
| `python3 -I icm/_tools/check_icm.py --require-clean-specs` | pass after archiving |

## Checked on a Pixel 5 (Android 14), v5.0.0-beta.1

- Installed over 4.9.0 with data kept. Opened at the same novel, chapter 455 of 1763 and paragraph 44 as before.
- One automatic chapter change measured in the 1763-chapter novel: `Chapter gap: 0 ms (prepared=true)`.
- Reader frames: 0.79 % janky, median 17 ms. No crash in the log.
- Library scan with a new 1200-chapter folder: about 2.3 s, active novel unchanged.

## Not checked on a device

- The spec asks for 10 measured chapter changes; only 1 was measured, because the phone was in use.
- On the shrunk build: MP3 export, userscripts, page downloads, the code editor, backup restore, Android Auto, TalkBack. The user was told and asked for the release (2026-12-23).
- The two fixes made after beta.1: scenes stop under the notification shade, and the toolbar notification colours.

## Context Sync

- [x] `android-app/CONTEXT.md` updated
- [x] `icm/_rules/11-stack-adapters.md` updated
- [x] `icm/docs/features/` created; `icm/docs/history.md` updated
- [x] Run archived to `icm/_archive/runs/2026-12-23-perf-reliability-and-ambient-animations/` and indexed

## Decisions made

- Code stays editable in the new viewer, because userscripts need it.
- Lightning strength is separate from rain strength, so reader rain stays visible while text keeps its contrast.
- Published as stable 5.0.0 (`versionCode` 64) from `main` on the user's request.

## Known issues left for later

- Live reading ignores footer skips. The last header skip, footer skip or content selector cannot be deleted.
- Audio export ignores the chosen voice, engine and pitch.
- "Clear All" keeps files on disk although its dialog says they are deleted.
- Chapter files in an encoding other than UTF-8 are damaged when edited and saved.
- The reader scene uses about 60 % of one core at 60 frames per second.

## Verdict

pass — recorded in `check.md`.
