# Testing and verification

Canonical source for automated coverage, verification commands, the no-browser default, and what
counts as evidence.

## 1. No browser automation by default

Never use a browser automation tool or browser-inspection agent to test pages unless the user
explicitly asks for it. Verify with unit and integration tests, type checks, builds, boundary
scripts, and HTTP/TCP checks (`curl`, health endpoints).

## 2. Every feature has automated tests

For every new or changed public behavior, cover:

1. **Registration and access:** route/handler/command exists, method, auth level, scope field.
2. **Happy path:** response shape and the contract the caller depends on.
3. **Error and edge paths:** missing/invalid input, unauthorized or out-of-scope access,
   empty results, duplicates, timeouts; no panics or unhandled 500s.
4. **Manifest:** the feature is listed in the project's coverage manifest, if one exists.

The riskiest paths (auth, scoping, money, data integrity) need assertion-level tests, not
mount-only smoke tests. Prefer deterministic tests; no sleeps for synchronization. Tests live
beside the code or in the project's test root, named by the convention in
`icm/_rules/11-stack-adapters.md`.

## 3. Commands

The exact test, lint, type-check, boundary, and build commands are defined once in
`icm/_rules/11-stack-adapters.md`. Run them from the repository root or the documented directory.
A command in a plan is the step; do not substitute a weaker check.

Three stack-agnostic workspace checks always run, from the repository root:

```bash
python3 -I icm/_tools/links.py
python3 -I icm/_tools/check_caps.py
python3 -I icm/_tools/check_icm.py --require-clean-specs
```

`check_caps.py` enforces the size caps in `icm/_rules/07-file-size-and-boundaries.md` §1;
`check_icm.py` enforces the `icm/` layout, root pointers, and run archive contract. Both exit `1`
on any violation.

## 4. Live verification

When a route, port, or startup path changes, confirm the live process: health endpoint, changed
route, and expected status/payload. Never mark a feature done if a suite, coverage gate, or live
check fails.

## 5. Zero hand-waving

These are defects, not style preferences:

- Claiming a task is done without running the named check and showing its evidence.
- Placeholder implementations, empty catch blocks, `TODO`/`FIXME` without an owner and a next
  action, or functions that only pretend to work.
- Silent fallbacks that turn a failure into a fake success.
- Editing files outside the approved plan, or broadening scope without re-planning.
- Guessing a credential, path, or API shape instead of asking (`icm/_rules/01` §5).

## 6. Completion gate

- Tests, linters, type checks, boundary checks, and build pass.
- `python3 -I icm/_tools/links.py`, `python3 -I icm/_tools/check_caps.py`, and
  `python3 -I icm/_tools/check_icm.py --require-clean-specs` exit `0`.
- Context Sync and the run archive are complete (`icm/_rules/03-docs-and-context-sync.md` §3).
- `icm/specs/04-verify/output/verify.md` and `check.md` were written; `check.md` starts with `pass`.
