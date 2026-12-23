# BookReader TTS (Android)

Offline-first Android novel reader with native Text-to-Speech, Room library persistence, userscript browser engine, and Media3 background audio — outputs signed release APKs.

## Start here

- **New request:** route by task below; a stage reads only its own `CONTEXT.md` and declared inputs.
- **`continue`:** find the active run in `icm/specs/` — the first stage whose output is missing, unapproved, or not `pass`, or the first `- [ ]` slice in `icm/specs/02-plan/output/master-plan.md` — then load ONLY that stage's `CONTEXT.md` and declared inputs, and execute it. No active run → say so and stop.
- **`auto-proceed`** (or *"proceed without my approval"*): run full `01-spec → 02-plan → 03-implement (fresh subagent/slice) → 04-verify → commit/push` without approval pauses; stop only for meaningful ambiguities, rule conflicts, or failures (`icm/_rules/01-change-pipeline.md` §6).

## Where things live

| Folder | Holds |
|---|---|
| `icm/` | Central ICM context layer (`icm/CONTEXT.md`) |
| `icm/specs/` | The single active run: 01-spec → 02-plan → 03-implement → 04-verify |
| `icm/_rules/` | Canonical invariants, one concern per file; stack facts only in `icm/_rules/11-stack-adapters.md` |
| `icm/_templates/` | Per-artifact starters: spec, plan, verify, check, rule, module/stage context |
| `icm/_tools/` | `links.py`, `check_caps.py`, and `check_icm.py` |
| `icm/tools/` | `tg_notify.py`, the Telegram human-in-the-loop channel |
| `.blocks/` | Reusable agent scripts (`caveman-blocks`); deliberate exception to `icm/_tools/` |
| `icm/docs/` | Detailed documentation shelf; start at `icm/docs/CONTEXT.md` |
| `icm/setup/` | One-time questionnaire; answers fill `icm/_rules/11-stack-adapters.md` |
| `icm/_archive/` | Finished runs (tracked and committed) and superseded material; never loaded by default |
| `android-app/` | Android Jetpack Compose + Media3 + Room application (`android-app/CONTEXT.md`) |
| `android-app/phonon/` | Phonon Voices speech engine app (`android-app/phonon/CONTEXT.md`) |

## Non-negotiables

- No source edit before an approved spec and master plan for multi-file, 3+ task, schema/API/route, or release work. Small fixes are exempt (`icm/_rules/02-auto-plan.md` §5).
- Execute a master plan one slice per fresh subagent or session, never all in one context (`icm/_rules/01-change-pipeline.md` §4).
- Audio SSOT via `AudioPlaybackCoordinator`; never instantiate `TtsManager` in ViewModels/UI (`icm/docs/architecture/android-guidelines.md`).
- Near logging via `AppLogger` with zero silent catches; 500-line cap on new/edited files; 3-file version bump + permanent `release.keystore` (`icm/_rules/11-stack-adapters.md`).
- Every change ends at passing checks and Context Sync; planned runs archive to `icm/_archive/runs/` (`icm/_rules/03-docs-and-context-sync.md`, `icm/_rules/04-testing-and-verification.md`).
- Telegram checkpoints at stage start, pass, blocker, and finish (`icm/_rules/01-change-pipeline.md` §5).
- No secrets, `.env`, `icm/tools/tg_config.json`, build output, or logs in git.

## Route by task

| If | Read first | Then |
|---|---|---|
| Small fix | `icm/_rules/02-auto-plan.md` §5 | edit directly, run checks |
| New feature or larger bugfix | `icm/specs/01-spec/CONTEXT.md` | follow 01 → 02 → 03 → 04 |
| Bug or regression triage | `icm/_rules/00-invariants.md` (Archive access) | `icm/_archive/runs/INDEX.md` |
| Design a change | `icm/specs/02-plan/CONTEXT.md` | master plan; stop for approval |
| Execute one slice | `icm/specs/03-implement/CONTEXT.md` | that slice's files only |
| Verify or finish | `icm/specs/04-verify/CONTEXT.md` | checks, Context Sync, archive |
| Commands, versions, signing | `icm/_rules/11-stack-adapters.md` | — |
| Add or change docs | `icm/docs/CONTEXT.md` | `icm/_rules/03-docs-and-context-sync.md` |
| Deploy / release | `icm/_rules/09-deployment.md` | separate approval |
| Any ambiguity | `icm/_rules/00-invariants.md` | then the owning `CONTEXT.md` |

Checks: `python3 -I icm/_tools/links.py`, `python3 -I icm/_tools/check_caps.py --skip assets --skip source`, `python3 -I icm/_tools/check_icm.py --require-clean-specs` (omit `--require-clean-specs` while a run is active).

<!-- caveman-blocks:start -->
Blocks: read .blocks/INDEX.md before writing a script.
<!-- caveman-blocks:end -->
