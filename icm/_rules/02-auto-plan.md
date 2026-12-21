# Auto-plan threshold and slice standard

Canonical source for when a request must be planned before any source edit, and for what a
master plan and each of its slices must contain.

## 1. Trigger

Trigger auto-planning when **any** of these is true:

- The request touches more than one module, service, package, or repository.
- It contains **3+ distinct tasks**.
- It changes a schema, API contract, wire protocol, auth model, route contract, or public type.
- It includes a release or deployment step: version bump, publish, push, destructive migration,
  or deploy command.
- It is expected to touch more than about five files or span more than one execution session.

If triggered: **do not edit source code.** Write the master plan and stop for approval.

## 2. Required action

1. Read `AGENTS.md` and only the relevant source-root `CONTEXT.md` files. Do not scan the whole
   tree or load unrelated rules.
2. Write `icm/specs/02-plan/output/master-plan.md` from `icm/_templates/plan.md`, meeting §3 for
   every slice, plus a **final gated step** for irreversible actions (version bump, publish, push,
   destructive migration, deploy) that always requires fresh explicit confirmation.
3. Stop and present the slice checklist for approval. Do not offer to "run all slices" in one
   session; execution follows `icm/_rules/01-change-pipeline.md` §4.
4. At the final gated step, ask again before any irreversible action.

## 3. Slice standard — executable by a smaller model

The planner does the thinking; the executor only types. A slice is ready when a smaller, less
capable model can execute it without guessing and without opening any file the slice does not
list. Every slice MUST state:

1. **Exact files and symbols.** Every file to create, edit, or delete by repository-relative path,
   and the exact functions, types, constants, routes, CSS selectors, or Markdown sections touched.
2. **Explicit edit instructions.** Numbered steps with the concrete logic, data shapes (field names
   and types), edge cases, and error handling, including the exact error value or message where
   one is returned. New public names are spelled out.
3. **Out of scope / do not touch.** The neighbouring files, symbols, and behaviours this slice must
   not modify, so the executor knows where to stop.
4. **Verification command and pass condition.** Copy-pasteable commands run from the repository
   root, and the exact expected result (exit code, test count, output line, or file content).
5. **Line cap and boundaries.** For each touched source file: expected size after the change, any
   split needed to stay at or under 500 lines (with the new file names), and the layer boundaries
   that apply (what the file may and may not import).
6. **Context Sync targets and rollback.** The `CONTEXT.md`/docs files this slice changes, and how
   to undo it.

Forbidden in a slice — each is a plan defect that fails the plan gate:

- Vague verbs without a concrete target: "handle errors appropriately", "wire it up", "update
  accordingly", "clean up", "refactor as needed", "make it work", "etc.", "and so on".
- Pointers instead of content: "similar to X", "follow the existing pattern", "see the spec".
- Unbounded scope: "and any related files", "where needed", "if necessary" without the condition.
- `TBD`, `TODO`, or an open question. Resolve it in planning or ask through `icm/_rules/01` §5.

Size: one slice is one coherent change that one fresh context can finish and verify, in one
repository. **Group related work, but do not make a slice massive.**

- One slice covers the same change on several screens or themes, and a change together with its
  callers, tests, and locale strings.
- The version bump and docs join the last slice of their repository. A one-line edit never gets a
  slice of its own. The last slice always includes `python3 -I icm/_tools/links.py`,
  `python3 -I icm/_tools/check_caps.py`, and `python3 -I icm/_tools/check_icm.py` in its
  verification, run from the repository root.
- Keep a slice to about 10 files (a set of locale files counts as one) and about 6 numbered
  instructions. Split it when it would be larger, or would mix backend and frontend work.

Order slices so each one leaves the tree passing.

## 4. Cross-repository requests

If the request touches more than one repository, write a master plan in each affected repository
(or one primary plan with explicit per-repository slices). Every slice names its repository and
verification command. Both must pass before the gated push or deploy. Never push or deploy one
repository as an implicit side effect of finishing the other.

## 5. Small fixes and other exceptions

A **small fix** corrects existing behaviour, stays in one module, edits at most 3 source files
(tests, locale strings, docs, and the version bump not counted), and changes no schema, API or
route contract, auth, payment, or security behaviour. Anything else follows §1.

A small fix takes **no spec, master plan, slices, subagents, or run archive**, even where §1 would
otherwise trigger. The main session edits it directly, adds or updates a test, runs the checks for
each side it touched (`icm/_rules/11-stack-adapters.md`), and updates any doc the change makes wrong.

A small fix for a failed slice or `04-verify` check works the same way once the user agrees to it:
the main session fixes it, reruns the failed check and the full suite, and records it in the run's
`changes.md`, `verify.md`, and `check.md`. No new slice, and requirements that already passed are
not reviewed again. The run is then archived as usual.

Planning is also skipped for a typo, copy change, or read-only audit, and when the request says
"skip plan" or "execute directly". Plan and archive gates elsewhere in `icm/_rules/` apply to planned
runs only. Commit, push, and deploy keep their usual approval, and every change still ends at a
check.

`auto-proceed` (or "proceed without my approval") is **not** a "skip plan" exception: apart from
small fixes, it still runs the full `01-spec` → `02-plan` (`master-plan.md`) → `03-implement` (fresh subagent per slice) →
`04-verify` → commit/push pipeline without routine approval pauses (`icm/_rules/01-change-pipeline.md`
§6). A tool's built-in plan/execute mode (`exit_plan_mode`) never replaces `master-plan.md` or
`icm/_rules/01-change-pipeline.md` §4.

## Applies to

Every module. Routed from `AGENTS.md` and referenced by `icm/specs/02-plan/CONTEXT.md`.
