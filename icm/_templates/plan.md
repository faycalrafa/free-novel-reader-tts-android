# Master plan — {task}

- Run slug: `{kebab-case-slug}` (the archive folder becomes `icm/_archive/runs/YYYY-MM-DD-{slug}/`)
- Spec: `icm/specs/01-spec/output/spec.md`
- Status: draft | approved YYYY-MM-DD by {person}

## Goal

{One paragraph: what changes and why. No new requirements beyond the spec.}

## Inputs read

- `{module}/CONTEXT.md`
- `icm/_rules/{file}.md`
- `{source file read to name exact symbols}`

## Slice checklist

Executed top to bottom, one fresh subagent or session per slice (`icm/_rules/01-change-pipeline.md`
§4). The executor ticks a box only after that slice's verification passes.

- [ ] Slice 1 — {five-word job}
- [ ] Slice 2 — {five-word job}

## Slice 1 — {five-word job}

**Files and symbols**

| Path | Action | Symbols / sections touched |
|---|---|---|
| `{path/to/file.ext}` | create / edit / delete | `{FunctionName}`, `{TypeName}`, `## {Heading}` |

**Edit instructions**

1. In `{path}`, `{symbol}`: {exact logic — inputs, outputs, field names and types}.
2. Edge case: {condition} → {exact behaviour, exact error value or message}.
3. Test: in `{test path}`, add `{test name}` asserting {exact assertion}.

**Do not touch**

- `{path}` / `{symbol}` — {why it is out of scope for this slice}

**Verification**

```bash
{exact command, run from the repository root}
```

Pass when: {exit 0 | "N passed, 0 failed" | the exact output line or file content}.

**Line cap and boundaries**

- `{path}`: ~{N} lines after the change (cap 500). {No split needed | split `{x}` into `{y}`}.
- Layer: `{path}` may import `{allowed}`; must not import `{forbidden}`.

**Context Sync and rollback**

- Sync: `{module}/CONTEXT.md`, `icm/docs/{pack}/{file}.md` — or "none".
- Archive (at `04-verify`): move the run to `icm/_archive/runs/YYYY-MM-DD-{slug}/`; the last
  slice always includes `python3 -I icm/_tools/links.py`, `python3 -I icm/_tools/check_caps.py`,
  and `python3 -I icm/_tools/check_icm.py`.
- Rollback: `git checkout -- {paths}` | {data restore step}.

## Final gated step (irreversible — fresh explicit approval required)

- [ ] {version bump | push | publish | destructive migration | deploy} — or "none"

## Risks

- {compatibility, migration, security, rollback}
