# Workspace invariants

Canonical source for how this workspace is shaped. These are defaults, not suggestions. Break
one deliberately and write why in the nearest `CONTEXT.md` or `AGENTS.md`.

Precedence: explicit human instruction → `icm/_rules/11-stack-adapters.md` project facts → the other
`icm/_rules/` files → stage `CONTEXT.md`. When two conflict, stop and surface the conflict; do not
silently pick one.

## The ten

1. **One folder, one job.** Each folder performs one step or holds one kind of thing, and states
   its purpose in a `CONTEXT.md` inside itself. The structure is the documentation.
2. **A small, stable entry file.** `AGENTS.md` answers "where am I, where does everything live,
   where do I go for task X" and nothing else. Keep it under 60 lines. `CLAUDE.md` and `GEMINI.md`
   are regular one-line pointer files containing `@AGENTS.md` (never symlinks or copies).
3. **Numbering encodes order.** `01-`, `02-`, ... wherever sequence matters.
4. **Every working folder has a contract.** A `CONTEXT.md` names its inputs, process, outputs, and
   the single check that proves the output is usable.
5. **Factory vs product.** Stable reference material (rules, schemas, templates, voice) lives apart
   from run-specific artifacts (drafts, outputs, generated reports).
6. **Every step ends at a check.** The check is one concrete act by a person, a script, or a small
   model. A non-person check writes `check.md` beside the output; its first line is `pass` or
   `fail: <why>`. A fail stops the run there.
7. **Load only what the step needs.** A stage reads its contract, its named references, and its
   inputs. Keep one stage under about 8,000 tokens. Prevent loading; do not compress later.
8. **Plain text, linkable, queryable.** Markdown with YAML frontmatter where labels help. One home
   per fact; a link beats a copy. Relative links must resolve.
9. **Status lives on disk.** What exists, or one status line in the file it describes. Generated
   indexes are rebuilt by script, never hand-edited.
10. **Instantiate by copying.** New work starts from a template in `icm/_templates/`, not a blank
    page. Scripts live in `icm/_tools/`.

## In this workspace

- **Central ICM home:** all ICM folders (`_rules/`, `_templates/`, `_tools/`, `specs/`, `docs/`,
  `setup/`, `tools/`, `_archive/`) live under `icm/`. Only thin entry pointers sit at repo root.
- The pipeline is `icm/specs/`; its contracts are the four stage `CONTEXT.md` files.
- Factory: `icm/_rules/`, `icm/_templates/`, `icm/_tools/`, `icm/tools/`, `icm/setup/`, source-root
  `CONTEXT.md` files.
- Product: the **single active run** in `icm/specs/*/output/` (plus `icm/specs/01-spec/input/`)
  and the source changes it produces. Finished runs move to `icm/_archive/runs/` (`icm/_rules/03`
  §3) and are tracked in git.
- Structural checks: `python3 -I icm/_tools/links.py`, `python3 -I icm/_tools/check_caps.py`, and
  `python3 -I icm/_tools/check_icm.py`. Rules run `00`–`11`, one concern per file.

## Archive access

`icm/_archive/` is excluded by default: no stage loads it, and no active file depends on it.
One exception — **bug-fix or regression triage**. When the request is a bug or a regression, the
agent may:

1. Read `icm/_archive/runs/INDEX.md` to find the past run that touched the affected module or files.
2. Read only that run's `03-implement/changes.md` and `04-verify/verify.md`.

Nothing else in `icm/_archive/` is read, and nothing read there is copied back as current truth;
confirm it against the live source first.

## Breaking an invariant

A deliberate exception is allowed when it serves the work. Record the reason where the exception
lives, and do not let it spread silently to a second folder.
