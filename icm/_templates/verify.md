# Verification — {task}

Run slug: `{slug}` · Plan: `icm/specs/02-plan/output/master-plan.md`

## Commands run

| Command | Result |
|---|---|
| `{command}` | {pass/fail + excerpt} |
| `python3 -I icm/_tools/links.py` | {pass/fail + summary line} |
| `python3 -I icm/_tools/check_caps.py` | {pass/fail + summary line} |
| `python3 -I icm/_tools/check_icm.py --require-clean-specs` | {pass/fail + summary line} |

## Context Sync

- [ ] `{module}/CONTEXT.md` updated
- [ ] `AGENTS.md` routing updated (if a module or route changed)
- [ ] `icm/_rules/` updated (if an invariant changed)
- [ ] `icm/docs/{pack}/` and `icm/docs/history.md` updated
- [ ] Run archived to `icm/_archive/runs/YYYY-MM-DD-{slug}/` and indexed in
  `icm/_archive/runs/INDEX.md`

## Decisions made (auto-proceed)

- {decision taken and rationale — or "none"}

## Verdict

{pass | fail: <reason>} — recorded in `check.md`, whose first line is exactly `pass` or
`fail: <reason>`.
