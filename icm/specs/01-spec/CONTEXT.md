# 01-spec — define the change

One job: turn the request into testable requirements and edge cases.

## Inputs

- Working (this run): `input/request.md` (the user request or pasted brief)
- Reference (every run): `../../../AGENTS.md`
- Reference (every run): the relevant source-root `CONTEXT.md` from the router
- Reference (every run): only the `icm/_rules/` files that context names
- Bug-fix or regression only: `../../_archive/runs/INDEX.md`, then that one past run's
  `icm/_archive/runs/{run}/03-implement/changes.md` and
  `icm/_archive/runs/{run}/04-verify/verify.md` (`icm/_rules/00-invariants.md`, Archive access)

Do NOT load: later stages, the rest of `icm/_archive/`, unrelated modules, or every rule file.

## Process

1. If any `icm/specs/*/output/` already holds another run's artifacts, stop: that run must finish
   and be archived first (`icm/_rules/01-change-pipeline.md` §3).
2. If `input/request.md` is missing or empty, write the request there verbatim; if there is no
   request, stop and say so.
3. State the goal, observable requirements, and explicit non-goals.
4. List edge cases: empty/offline/timeout/duplicate/permission/scope/migration/backward compatibility.
5. Identify affected layers: data/schema, backend/service, frontend/client, docs, deployment.
6. Name the acceptance check (test command or manual step) that proves done.
7. If a requirement conflicts with a rule, stop and surface the conflict.

## Outputs

- `output/spec.md` — use `../../_templates/spec.md`

## Check

The user reads `spec.md` and approves scope, edge cases, and acceptance. Record the approval as
the spec's status line. Under `auto-proceed` (`icm/_rules/01-change-pipeline.md` §6), record
`Status: auto-approved YYYY-MM-DD (auto-proceed)` and advance to `02-plan` unless a meaningful
ambiguity or rule conflict requires user input. No code or plan is produced in this stage.
