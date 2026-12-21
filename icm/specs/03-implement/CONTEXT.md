# 03-implement — execute one slice

One job: apply exactly one approved slice, verify it, record it, and stop.

## Inputs

- Working (this run): `../02-plan/output/master-plan.md` — only the slice you were assigned, or
  the first unchecked (`- [ ]`) slice when resuming with `continue`
- Working (this run): the files that slice lists, and nothing else
- Reference (every run): `../../../AGENTS.md`

Do NOT load: other slices' files, `icm/_rules/`, other `CONTEXT.md` files, `icm/_archive/`, or
chat history. The slice already carries every rule it needs.

## Process

1. If `master-plan.md` is missing, not `approved`, or has no unchecked slice, stop and say which.
2. Apply the slice's edit instructions in order, touching only its listed files and symbols and
   nothing on its do-not-touch list. Create only listed files.
3. If the slice needs anything it does not name (another file, symbol, decision, or credential),
   stop: write `fail: deviation — <what>`; never improvise.
4. Run the slice's verification commands exactly as written, from the repository root.
5. On pass: tick the slice `- [x]` in `master-plan.md`. On fail: leave it `- [ ]`.
6. Append to `output/changes.md`: `## Slice N — <job>`, files changed, tests added, deviations.
7. Update `output/check.md`: first line `pass` if every slice run so far passed, otherwise
   `fail: slice N — <why>`; below it, one line per slice with its verdict and command result.
8. Return the verdict below and terminate. Do not start the next slice.

## Verdict (3–5 lines, nothing else)

```text
pass | fail: <reason>
slice: N — <job>
files: <paths changed>
verify: <command> → <result>
```

## Outputs

- Source changes listed in the slice
- `output/changes.md`, `output/check.md`, and the ticked box in `master-plan.md`

## Check

The slice's verification command passed and the diff touches only the slice's listed files. A
fail stops the run; the orchestrator reports it to the human.
