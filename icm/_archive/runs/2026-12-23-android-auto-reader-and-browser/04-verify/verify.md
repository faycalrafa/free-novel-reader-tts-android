# Verification — car reader and browser for AutoDroid

Run slug: `android-auto-reader-and-browser` · Plan: `icm/specs/02-plan/output/master-plan.md`

## Commands run

| Command | Result |
|---|---|
| `cd android-app && ./gradlew testDebugUnitTest assembleRelease` | pass: exit 0, 469 tests, 0 failures; `app-release.apk` 4560938 bytes, 5.1.0 (66) |
| `python3 -I icm/_tools/links.py` | pass |
| `python3 -I icm/_tools/check_caps.py --skip assets --skip source` | pass, 0 violations, 2 declared exceptions |
| `python3 -I icm/_tools/check_icm.py --require-clean-specs` | pass after archiving |

## Checked on a Pixel 5 in AutoDroid's preview (BaiDroid Auto 4.5.2)

- Opens on the current novel; following, player bar, text size, library, chapter list.
- Three open tabs listed; one opened at its saved paragraph and was read aloud with highlight.
- Going back to the novel kept the place; phone and car show the same paragraph. No crash.
- Scrolling 34 to 45 frames per second (prototype).

## Not checked, released on the user's decision to test with beta testers

- A real car, and drawing with the phone screen off.
- Next chapter on a web page in the car, reading on while the map is shown, Audio Studio in the car, voice search.
- The phone's own browser after sharing it with the car: tabs, downloads, userscripts, rotation.
- Spec requirement 16 is only partly built: a page without text says so; offline, login and captcha pages have no text of their own, and the saved copy is not offered.
- Other builds of AutoDroid with another certificate are refused.

## Context Sync

- [x] `android-app/CONTEXT.md`, `icm/_rules/11-stack-adapters.md`, `icm/docs/features/`, `icm/docs/history.md`
- [x] Run archived to `icm/_archive/runs/2026-12-23-android-auto-reader-and-browser/` and indexed

## Decisions made

- The car screen replaces the media entry in AutoDroid, because AutoDroid lists an app once.
- The app opens on the reader, not on a home screen, after the user's feedback on the prototype.

## Verdict

pass — recorded in `check.md`.
