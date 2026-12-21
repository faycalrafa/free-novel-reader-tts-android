# 04-verify — prove it, sync context, archive the run

One job: run the real checks, leave docs and contexts in sync, and archive the finished run.

## Inputs

- Working (this run): `../02-plan/output/master-plan.md` (every slice `[x]`)
- Working (this run): `../03-implement/output/changes.md`
- Working (this run): `../03-implement/output/check.md` (starts with `pass`)
- Reference (every run): `../../../AGENTS.md`
- Reference (every run): `../../_rules/03-docs-and-context-sync.md`
- Reference (every run): `../../_rules/04-testing-and-verification.md`
- Reference (every run): `../../_rules/11-stack-adapters.md`
- Reference (every run): source-root `CONTEXT.md` files named in the plan
- Reference (deployment in scope only): `../../_rules/09-deployment.md`

Do NOT load: `icm/_archive/` (other than appending to `INDEX.md`), unrelated modules, or drafts.

## Process

1. If an input is missing, a slice is unchecked, or `03-implement/output/check.md` does not start
   with `pass`, stop and say which.
2. Run every verification command in the plan from `icm/_rules/11-stack-adapters.md`, then
   `python3 -I icm/_tools/links.py` and `python3 -I icm/_tools/check_caps.py`. Use live HTTP/TCP
   checks when routes or ports changed.
3. Confirm boundary checks pass and no secrets or build artifacts are tracked.
4. **Context Sync:** update affected source-root `CONTEXT.md` files, `AGENTS.md` (only if the
   module or route map changed), the one canonical `icm/_rules/` file (if an invariant changed),
   the affected `icm/docs/` pack, and one line in `icm/docs/history.md`.
5. Write `output/verify.md` (from `../../_templates/verify.md`) and `output/check.md`. On any
   failure write `fail: <reason>`, stop, and return to implement or plan.
6. **Archive the run** once `check.md` starts with `pass`: follow
   `icm/_rules/03-docs-and-context-sync.md` §3 — move the run to `icm/_archive/runs/YYYY-MM-DD-<slug>/`,
   append its row to `icm/_archive/runs/INDEX.md`, and leave `.gitkeep` in every emptied folder.
7. Re-run `python3 -I icm/_tools/links.py`, `python3 -I icm/_tools/check_caps.py`, and
   `python3 -I icm/_tools/check_icm.py --require-clean-specs`; all three must exit `0`.
8. Deployment is a separate approved step; do not deploy here unless asked. Under `auto-proceed`
   (`icm/_rules/01-change-pipeline.md` §6), once archived and checks exit `0`, commit and push each
   verified repository per `icm/_rules/08-git-and-release.md` and report every decision made.

## Outputs

- `output/verify.md` and `output/check.md` (then archived with the run)
- `icm/_archive/runs/YYYY-MM-DD-<slug>/` (tracked and committed, canonical layout per
  `icm/_rules/03-docs-and-context-sync.md` §3) and one new row in `icm/_archive/runs/INDEX.md`

## Check

`check.md` started with `pass`, the run is archived and indexed, `icm/specs/*/output/` holds only
`.gitkeep`, and all three workspace checks exit `0`. Only then is the task complete.
