# ICM — context layer

One job: hold the stable factory and run context for agents. Root [`AGENTS.md`](../AGENTS.md) routes
here; source-root contracts stay beside their code.

## Contents

| Path | Job |
|---|---|
| [`_rules/`](./_rules/00-invariants.md) | Canonical invariants, one concern per file; start at `icm/_rules/00-invariants.md` |
| [`_templates/`](./_templates/README.md) | Blank per-artifact starters copied for new work |
| [`_tools/`](./_tools/README.md) | `links.py`, `check_caps.py`, and `check_icm.py` |
| [`specs/`](./specs/CONTEXT.md) | The single active run pipeline: 01-spec → 02-plan → 03-implement → 04-verify |
| [`docs/`](./docs/CONTEXT.md) | Documentation shelf and `history.md` change ledger |
| [`setup/`](./setup/questionnaire.md) | One-time questionnaire; answers fill `icm/_rules/11-stack-adapters.md` |
| [`tools/`](./tools/TELEGRAM_TOOL.md) | `tg_notify.py`, the Telegram human-in-the-loop channel |
| [`_archive/`](./_archive/README.md) | Finished runs (`runs/INDEX.md`, tracked in git) and superseded material |

## Checks

```bash
python3 -I icm/_tools/links.py
python3 -I icm/_tools/check_caps.py
python3 -I icm/_tools/check_icm.py --require-clean-specs
```

## Applies

- [`icm/_rules/00-invariants.md`](./_rules/00-invariants.md)
- [`icm/_rules/01-change-pipeline.md`](./_rules/01-change-pipeline.md)
