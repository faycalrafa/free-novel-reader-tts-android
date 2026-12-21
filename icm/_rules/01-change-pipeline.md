# Change pipeline, gates, and handoffs

Canonical source for how a change moves from request to done: the four gates, when to stop, and
how an approved master plan is executed. The stage map is [`icm/specs/CONTEXT.md`](../specs/CONTEXT.md);
each stage's exact inputs and steps are in its own `CONTEXT.md`.

## 1. The four gates

1. **Specification gate.** A person approves `icm/specs/01-spec/output/spec.md` (goal, observable
   requirements, edge cases, out-of-scope, acceptance). No plan or code before approval.
2. **Plan gate.** A person approves `icm/specs/02-plan/output/master-plan.md`, written to the slice
   standard in `icm/_rules/02-auto-plan.md`. No source edit before approval.
3. **Implementation gate.** Every slice is `[x]` in `master-plan.md`, its verification passed, and
   `icm/specs/03-implement/output/check.md` starts with `pass`. No unplanned file changed.
4. **Verification gate.** Every verification command in the plan passes, Context Sync is complete
   (including the run archive), and
   `icm/specs/04-verify/output/check.md` starts with `pass`.

## 2. Stop rules

- One stage, one job. Do not write the plan while writing the spec; do not implement while
  planning.
- Stop at the earliest wrong turn. A failed check returns to the stage that can fix it.
- A slice that needs a file, symbol, or change its plan does not name stops with
  `fail: deviation — <what>`; the executor never improvises. The fix is a re-plan, unless the
  user agrees to it as a small fix (`icm/_rules/02-auto-plan.md` §5).
- Deployment and other irreversible actions are a separate, explicitly approved step; never a
  side effect of implementation or verification.
- If a requirement conflicts with a rule, stop and surface the conflict in the spec.
- Status is on disk: an artifact in `output/` plus a `check.md` verdict. Conversation is not status.

## 3. One active run

`icm/specs/*/output/` holds exactly one run at a time. A new request starts only when every output
folder is empty (`.gitkeep` only) or the previous run has been archived by `04-verify` to
`icm/_archive/runs/` — tracked and committed, never git-ignored (`icm/_rules/03` §3).

## 4. Executing an approved master plan

Never execute several slices inside one continuous context. Use the first mode the tool supports:

### Mode 1 — isolated subagent per slice (default: Claude Code, Antigravity, OpenCode)

- The main session is a **thin orchestrator**. It reads only `master-plan.md`'s slice checklist
  and the verdicts subagents return. It never reads source files and never edits code, except for
  an agreed small fix (`icm/_rules/02-auto-plan.md` §5).
- For the first unchecked slice (`- [ ]`), spawn a **fresh, non-fork subagent**: clean context, no
  inherited chat history, the fastest/cheapest capable model available. One slice at a time,
  sequentially; never two slices in parallel.
- The subagent reads only `AGENTS.md`, `icm/specs/03-implement/CONTEXT.md`, its slice in
  `master-plan.md`, and the files that slice lists. It follows `icm/specs/03-implement/CONTEXT.md`
  and returns only the 3–5 line verdict defined there, then terminates.
- On `pass`, spawn a fresh subagent for the next unchecked slice. On `fail`, stop immediately and
  report the exact blocker to the human (§5). Never retry a failed slice with a new subagent
  unless the human says so.
- When every slice is `[x]`, run `04-verify` in one more fresh subagent, then report its verdict.

Subagent brief (copy verbatim, filling `N`):

```text
Execute Slice N of icm/specs/02-plan/output/master-plan.md. Read only AGENTS.md,
icm/specs/03-implement/CONTEXT.md, Slice N, and the files Slice N lists. Follow
icm/specs/03-implement/CONTEXT.md exactly. Reply with only the 3–5 line verdict it defines.
```

### Mode 2 — native session handoff

If the tool cannot spawn subagents but can hand off to a clean session: complete one slice, write
its state to `master-plan.md` and `icm/specs/03-implement/output/check.md`, then trigger the
handoff with the instruction `continue`.

### Mode 3 — manual `/clear` fallback

Only if the tool can neither spawn isolated subagents nor hand off: complete one slice, update
`master-plan.md` and `check.md`, stop, and tell the human exactly:

> Stage/Slice complete. Run `/clear` (or open a fresh session) and type `continue` to proceed.

## 5. Human checkpoints (Telegram)

`python3 icm/tools/tg_notify.py` is the required human-in-the-loop channel. Send it without being
asked; the orchestrator (never a slice subagent) sends it:

| Event | Mode | Content |
|---|---|---|
| Stage starts | `inform --status started` | project, stage, intent |
| Slice or stage passes | `inform --status completed` | artifact path, check verdict |
| Missing credential, ambiguous architecture | `ask` or `blocker` | what is needed, options |
| Failed check or blocking error | `blocker` | exact command, error excerpt, what was tried |
| Whole request done | `inform --status completed` | summary, evidence, archived run path |

`blocker` and `ask` print the human's answer to stdout; treat it as the decision. Exit `3` is a
timeout: report it and stop. Never advance a gate on an unanswered question or a failed check.
Never put a secret in a message. Flags and exit codes: [`icm/tools/TELEGRAM_TOOL.md`](../tools/TELEGRAM_TOOL.md).

## 6. Auto-proceed mode (`auto-proceed`)

Trigger when the user invokes `auto-proceed` or equivalent wording ("proceed without my
approval", "don't wait for approval", "run end to end without stopping").

- **Never skip the pipeline**, except for small fixes (`icm/_rules/02-auto-plan.md` §5).
  `auto-proceed` removes routine approval pauses — it does **not** skip `01-spec`, `02-plan`
  (`icm/specs/02-plan/output/master-plan.md`), `03-implement`, or `04-verify`, and it does **not**
  collapse slices into one context.
- **Never substitute built-in plan mode.** A tool's internal plan/execute handoff (such as
  `exit_plan_mode`) is not a replacement for `icm/specs/` artifacts or §4 isolated slice subagents.
- **Autonomous flow:**
  1. `01-spec`: write `icm/specs/01-spec/input/request.md` and `icm/specs/01-spec/output/spec.md`;
     record `Status: auto-approved YYYY-MM-DD (auto-proceed)` and advance to `02-plan`.
  2. `02-plan`: write `icm/specs/02-plan/output/master-plan.md` meeting
     `icm/_rules/02-auto-plan.md` §3; record `Status: auto-approved YYYY-MM-DD (auto-proceed)` and
     start §4 slice execution.
  3. `03-implement`: execute every slice sequentially via §4 (one fresh, non-fork subagent per
     slice), updating `master-plan.md`, `changes.md`, and `check.md` after each slice.
  4. `04-verify`: run in a fresh subagent — execute all verification commands (`icm/_rules/11`),
     `links.py`, `check_caps.py`, `check_icm.py --require-clean-specs`, Context Sync
     (`icm/_rules/03`), and archive the run.
  5. **Git finish per workdir:** for each affected repository whose verification passed, apply any
     required version bump (`icm/_rules/08`, `icm/_rules/09`), commit verified files (including
     the archived run) with a conventional message, and push to `origin/main` per
     `icm/_rules/08-git-and-release.md`. Never push a repository whose checks failed.
- **Mandatory stop conditions (even under `auto-proceed`):**
  - **Meaningful ambiguity:** any open question whose answer would materially change user-facing
    behaviour, architecture, schema/API contract, security/permissions, or scope. Ask the concrete
    question(s) with your recommended option and **stop for user input**.
  - **Hard blockers:** rule conflicts, failed verification checks, slice deviations
    (`fail: deviation`), or missing credentials/secrets (§2, §5).
  - **Unrequested irreversible external actions:** production deploy, destructive migration,
    force-push, or OTA/package publish remain gated (`icm/_rules/09`) unless explicitly requested in
    the prompt.
- **Clear requests & decision reporting:** when the request is clear and only routine choices
  remain, take the recommended route without stopping, record each decision in `verify.md`
  (`## Decisions made`), and report every decision made in the final response.

## Applies to

Every change. The auto-plan threshold and slice standard are in `icm/_rules/02-auto-plan.md`.
