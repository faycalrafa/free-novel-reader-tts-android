# BookReader TTS — workspace map

One job: route the workspace. It stores no rule text and does not restate the pipeline.

## The pipeline

Stage map: [`icm/specs/CONTEXT.md`](icm/specs/CONTEXT.md). Gates, stop rules, slice execution, and
Telegram checkpoints: [`icm/_rules/01-change-pipeline.md`](icm/_rules/01-change-pipeline.md).

## Factory vs product

- Factory (stable): `icm/_rules/`, `icm/_templates/`, `icm/_tools/`, `icm/tools/`, `icm/setup/`,
  `icm/docs/`, and every source-root `CONTEXT.md`.
- Product (per run): the single active run in `icm/specs/*/output/`, the source changes it produces,
  and its line in `icm/docs/history.md`. Finished runs move to `icm/_archive/runs/`.

## Status on disk

A stage is complete when its `output/` holds its artifact and any `check.md` there has first
line exactly `pass`. A failed check starts with `fail: <reason>` and stops the run. A `.gitkeep` is not an
artifact. Empty `icm/specs/*/output/` folders mean there is no active run.

## Source modules

| Root | Contract | One job |
|---|---|---|
| `android-app/` | [`android-app/CONTEXT.md`](android-app/CONTEXT.md) | Android app (Compose UI, Room DB, Media3 TTS/audio playback, WebView userscript engine) |
| `android-app/phonon/` | [`android-app/phonon/CONTEXT.md`](android-app/phonon/CONTEXT.md) | Phonon Voices, an Android text-to-speech engine app with on-device voices |
| `source/` | *(legacy web prototype assets — read-only, skipped by `check_caps.py`)* | Historical web prototype files |

Add a `CONTEXT.md` to any new source root from `icm/_templates/module-CONTEXT.md`, and add one row
here and in `AGENTS.md`.

## Links

- Entry and routing: [`AGENTS.md`](AGENTS.md)
- ICM workspace: [`icm/CONTEXT.md`](icm/CONTEXT.md)
- Invariants: [`icm/_rules/00-invariants.md`](icm/_rules/00-invariants.md)
- Stack adapters: [`icm/_rules/11-stack-adapters.md`](icm/_rules/11-stack-adapters.md)
- Documentation shelf: [`icm/docs/CONTEXT.md`](icm/docs/CONTEXT.md)
- Change ledger: [`icm/docs/history.md`](icm/docs/history.md)
- Run archive: [`icm/_archive/runs/INDEX.md`](icm/_archive/runs/INDEX.md)
- Telegram tool: [`icm/tools/TELEGRAM_TOOL.md`](icm/tools/TELEGRAM_TOOL.md)
- Workspace tools: [`icm/_tools/README.md`](icm/_tools/README.md)
