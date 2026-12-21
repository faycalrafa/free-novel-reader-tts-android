# Workspace tools

Deterministic, standard-library-only scripts in `icm/_tools/`. Run them from the repository
root (each also works from anywhere: the root defaults to the repository root above
`icm/_tools/`). All three are stack-agnostic and run in every project, at the end of every
plan and in `icm/specs/04-verify`. Exit `0` means pass, `1` means violations, `2` means bad
usage.

## `links.py`

Lists every relative markdown link and every `Inputs` path that does not resolve.

```bash
python3 -I icm/_tools/links.py
python3 -I icm/_tools/links.py [ROOT] [--skip FOLDER ...] [--graph FILE]
```

It skips dot-folders, `node_modules/`, any archive or templates folder (by folder name), `raw/`,
and any folder named with `--skip`. A reference input (a line containing "Reference") must exist;
a working input passes if its folder exists. Fenced code blocks are skipped. Exit `1` means a
broken link or input.

## `check_caps.py`

Enforces the line caps in `icm/_rules/07-file-size-and-boundaries.md` §1: `AGENTS.md` < 60,
every `CONTEXT.md` < 80, `icm/_rules/*.md` < 200, source files <= 500.

```bash
python3 -I icm/_tools/check_caps.py
python3 -I icm/_tools/check_caps.py [ROOT] [--skip FOLDER ...] [--ext .EXT ...]
python3 -I icm/_tools/check_caps.py --skip generated --ext .proto
```

It skips dot-folders, `node_modules/`, `dist/`, `build/`, `coverage/`, `vendor/`, any archive or
templates folder (by folder name), and lockfiles. A file may opt out with
`cap-exception: <reason>` in a comment in its first 10 lines. Exit `1` lists each violating
path with its line count; exit `2` is bad usage.

## `check_icm.py`

Enforces ICM structural integrity: required `icm/` layout, plain `@AGENTS.md` root pointers, no
stray root ICM folders or stale unprefixed references, `icm/_archive/runs/` never git-ignored and
tracked in git, consistent `icm/specs/` pipeline state, and 1:1 parity and completeness across
`icm/_archive/runs/` and `icm/_archive/runs/INDEX.md`.

```bash
python3 -I icm/_tools/check_icm.py
python3 -I icm/_tools/check_icm.py [ROOT] [--require-clean-specs] [--check-tracked] [--no-git]
```

## Adding a script

Name it by what it does, keep it standard-library only where possible, and record its command
in `icm/_rules/11-stack-adapters.md` when it is project-specific.
