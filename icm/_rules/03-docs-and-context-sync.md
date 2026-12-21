# Documentation, Context Sync, and run archive

Canonical source for documentation ownership, module contexts, archiving finished runs, and
keeping models and docs aligned.

## 1. One canonical home

- `AGENTS.md` routes; it holds no rule content.
- `icm/_rules/` holds invariants, one file per concern. Never copy rule text into a module context.
- `icm/specs/CONTEXT.md` maps the pipeline; each `icm/specs/NN-*/CONTEXT.md` owns that stage's
  inputs, process, outputs, and check. Root `CONTEXT.md` links to `icm/specs/CONTEXT.md`.
- `icm/docs/` holds the detailed shelf. Start at `icm/docs/CONTEXT.md`; each pack has one
  `CONTEXT.md`.
- A source-root `CONTEXT.md` summarizes purpose, interfaces, data, invariants, applicable rules,
  and links to deep docs. Inventories and long tables belong in `icm/docs/<pack>/`.
- Superseded material moves to `icm/_archive/`; never leave a stale active copy.

## 2. Immediate update requirement

When a feature, API, schema, page, component, invariant, or route is added, changed, or removed:

- Update the affected `icm/docs/` pack and the owning source-root `CONTEXT.md` in the same change.
- Update `AGENTS.md` only if the module or route map changes; keep it under 60 lines.
- Update the single canonical `icm/_rules/` file if an invariant changes.
- Add one line to `icm/docs/history.md`.
- Do not mix unrelated areas in one doc change.

## 3. Context Sync gate and run archive

`icm/specs/04-verify/CONTEXT.md` must not report done until all of these hold:

1. Affected `CONTEXT.md` files, `AGENTS.md`, `icm/_rules/`, `icm/docs/`, and `icm/docs/history.md`
   are current.
2. `icm/specs/04-verify/output/check.md` starts with `pass` and all plan slice boxes are `[x]`.
3. **The finished run is archived** (mandatory once that check passes; **tracked and committed,
   never git-ignored**):
   - Move artifacts to `icm/_archive/runs/YYYY-MM-DD-<slug>/` using this exact flat layout (no
     nested `input/` folder, no custom `<slug>-` filename prefixes):
     - `01-spec/request.md`, `01-spec/spec.md`
     - `02-plan/master-plan.md`
     - `03-implement/changes.md`, `03-implement/check.md`
     - `04-verify/verify.md`, `04-verify/check.md`
   - Append one row to `icm/_archive/runs/INDEX.md`:
     `| YYYY-MM-DD | <slug> | <one-line summary> | <modules / key files> | \`icm/_archive/runs/YYYY-MM-DD-<slug>/\` |`.
   - Leave `.gitkeep` in every emptied `icm/specs/` folder (`input/` and `output/`).
   - Re-point any active link to a moved artifact at its archive path, marked historical.
4. `python3 -I icm/_tools/links.py`, `python3 -I icm/_tools/check_caps.py`, and
   `python3 -I icm/_tools/check_icm.py --require-clean-specs` all exit `0`.

## 4. Schema and type parity

- Model types, documented schema, and wire contracts use the same field names and casing.
- Every new or changed collection, table, event, or API is added to the owning docs pack and the
  module context in the same change.
- Cross-cutting schemas live in `icm/docs/shared/`; owning-area schemas live in their pack.

## 5. Verification and the walk test

- Run `links.py`, `check_caps.py`, and `check_icm.py --require-clean-specs`; all must exit `0`.
- Walk the workspace cold: from `AGENTS.md`, reach any task's contract in at most two more reads.
- No active file may reference an archived path without saying it is historical.
