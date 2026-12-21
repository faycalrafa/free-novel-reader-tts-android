# Templates

Blank per-artifact starters. New work is a copy of one of these, not a blank page. The workspace
itself is the reusable template; there is no nested copy of it here.

| Path | Produces |
|---|---|
| `module-CONTEXT.md` | A source-root `CONTEXT.md` |
| `stage-CONTEXT.md` | A pipeline stage contract |
| `spec.md` | `icm/specs/01-spec/output/spec.md` |
| `plan.md` | `icm/specs/02-plan/output/master-plan.md` (slice standard: `icm/_rules/02-auto-plan.md` §3) |
| `verify.md` | `icm/specs/04-verify/output/verify.md` |
| `check.md` | A `check.md` verdict beside an output; first line exactly `pass` or `fail: <reason>` |
| `rule.md` | A canonical `icm/_rules/` file |
