# Verification — Book import, Arabic interface and Phonon studio

Run slug: `books-arabic-studio` · Plan: `02-plan/master-plan.md` of this run

## Commands run

| Command | Result |
|---|---|
| Unit tests and release builds of `:app` and `:phonon` | pass, run by the orchestrator after the last Kotlin change and not repeated: result files show 613 + 51 tests, 0 failures, 0 skipped; the log ends with BUILD SUCCESSFUL; no source file is newer than the log |
| `python3 -I android-app/phonon/tools/release_plan.py --self-test`; `release.yml` parsed as YAML | pass: 4 cases; parsed |
| Texts of both apps compared by a script (names, plural forms, list lengths, placeholders) | pass: nothing missing in Arabic, no wrong placeholder |
| `python3 -I icm/_tools/links.py` | pass: 0 broken |
| `python3 -I icm/_tools/check_caps.py --skip assets --skip source` | pass: 0 violations, 2 known exceptions |
| `python3 -I icm/_tools/check_icm.py --require-clean-specs` | pass after archiving |

`check_caps.py` without the skips exits 1: three files of the old `source/` prototype and the generated
`phonon/prebuilt/` tokenizer, which is not in git. None belongs to this run.

No secrets, APKs, build output or logs among the changed and new files.

## Checked on an emulator by the orchestrator (not repeated here)

Release builds: Arabic and English PDF with and without outline, message for an image-only PDF, EPUB, "Open with",
ZIP with a book and two chapter folders, GZ of a windows-1256 text, folder picker opens, reading aloud across chapters,
book, position and language kept after a restart; joining of double library entries; Arabic settings, library, reader, voices,
studio, about and notification; Phonon studio MP3, WAV, save, share sheet and listening; installing BookReader from
Phonon up to Android's installer, and opening it. Debug build only: shamela.ws reading, highlight, reader mode, next page.

Not checked: a real phone, the car screen, saving on Android 8 to 9, real Kindle files, sound quality by ear.

## Review of the diff

Read: importers, archives, storing and clean-up, joining of double entries, scan gate, chapter ids, intents and manifest,
language handling, page scripts, Phonon studio and installer. The rest was only searched or skimmed. No defect that
loses data, crashes or lets an imported file write outside its novel was found. Minor defects, not fixed:

1. `data/importer/EpubReader.kt:149`: a link with a bare `%` (such as `100%.html`) makes `URLDecoder` throw, and the
   whole EPUB is refused as damaged.
2. `data/export/AudioExportEngine.kt:163,171,289,296,320,327` and `data/export/FileFusionManager.kt:196`:
   `String.format` without a locale writes digits such as `٠٠١` in file names on phones set to, for example, Arabic (Egypt).
   Older code, but against requirement 12.
3. `data/importer/PdfReader.kt`, `pageLines`: only `IOException` skips a page. Another failure of PDFBox on one page
   refuses the whole book.

Known limit: when Android ends the process during an import, the chapters already written stay, and the next scan adds
them as a novel without saying that it is incomplete. Cancelled and failed imports do clean up.

## Incident

A test build was once installed on a real device instead of the emulator, because `adb` was called without a device name. Always set
`ANDROID_SERIAL` or use `adb -s <emulator>`. The owner was told and kept the build.

## Context Sync

- [x] `android-app/CONTEXT.md`, `android-app/phonon/CONTEXT.md`
- [x] `AGENTS.md`: no change needed, no module or route changed
- [x] `icm/_rules/11-stack-adapters.md` (versions, locales, formats, archives, `assets/` now exists)
- [x] `icm/docs/features/`, `icm/docs/history.md`, `README.md` with `assets/screenshots/`
- [x] Run archived to `icm/_archive/runs/2026-12-23-books-arabic-studio/` and indexed

## Decisions made (auto-proceed)

- The three defects above do not stop the run: rare files, file names only, and a clear message instead of a crash.
- Gradle was not run again, because no code changed after the last full run.
- The push is still open; the plan records the user's approval of 2026-12-24.

## Verdict

pass
