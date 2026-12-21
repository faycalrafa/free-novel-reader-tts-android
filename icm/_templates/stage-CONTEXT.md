# {NN}-{stage-name} — {the job in five words}

One job: {the single thing this stage does}.

## Inputs

- Working (this run): `../{prev-stage}/output/{file}` — {what it is}
- Reference (every run): `../../../AGENTS.md`
- Reference (every run): `{module}/CONTEXT.md`
- Reference (every run): `../../_rules/{rule}.md`

Do NOT load: other stages, earlier runs, the whole `icm/_rules/` folder, or `icm/_archive/`.

## Process

1. If an input is missing or empty, stop and say which.
2. {Transform, following the reference constraints.}
3. {Hard limits worth restating: length, count, format.}
4. If a step is code, name the exact command run from the workspace root.

## Outputs

- `{artifact}.md` -> `output/`

## Check

{Who or what checks, as one concrete act: a person reads it / a script confirms / a small model
answers one question. A non-person check writes `check.md` beside the output, first line exactly
`pass` or `fail: <reason>`. Workspace checks run from the repository root:
`python3 -I icm/_tools/links.py`, `python3 -I icm/_tools/check_caps.py`, and
`python3 -I icm/_tools/check_icm.py`. Edit the output in place; the next stage reads whatever is
here.}
