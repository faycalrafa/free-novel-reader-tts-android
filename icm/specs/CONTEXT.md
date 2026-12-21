# Change pipeline — stage map

One job: map the four stages. Gates, stop rules, and slice execution live in
[`icm/_rules/01-change-pipeline.md`](../_rules/01-change-pipeline.md); each stage's exact inputs,
process, outputs, and check live in its own `CONTEXT.md`.

| Stage | Job | Contract |
|---|---|---|
| `01-spec` | Requirements, edge cases, acceptance | [`01-spec/CONTEXT.md`](01-spec/CONTEXT.md) |
| `02-plan` | Master plan of executable slices | [`02-plan/CONTEXT.md`](02-plan/CONTEXT.md) |
| `03-implement` | Execute one approved slice | [`03-implement/CONTEXT.md`](03-implement/CONTEXT.md) |
| `04-verify` | Real checks, Context Sync, run archive | [`04-verify/CONTEXT.md`](04-verify/CONTEXT.md) |

`output/` folders hold the **single active run** only. Finished runs live in
`icm/_archive/runs/` (tracked and committed) and are indexed in
`icm/_archive/runs/INDEX.md`.
