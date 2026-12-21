# File size and layer boundaries

Canonical source for the size cap, one-job files, and dependency direction.

## 1. Size limits

| File | Cap |
|---|---|
| Source files (extensions listed in `icm/_rules/11-stack-adapters.md`) | at most **500** lines |
| `AGENTS.md` | under 60 lines |
| Every `CONTEXT.md` (root, source-root, stage, docs pack) | under 80 lines |
| `icm/_rules/*.md` | under 200 lines |

`python3 -I icm/_tools/check_caps.py` enforces this table. A violation is an architectural defect:
split by responsibility, or move inventories and long tables to `docs/`. Never compress code,
remove formatting, or hide logic to satisfy the cap.

A deliberate exception is declared in the file's first 10 lines with a reason, in the file's
comment syntax: `<!-- cap-exception: reason -->`, `// cap-exception: reason`, or
`# cap-exception: reason`. Formats without comments (JSON) cannot take one; split them instead.

## 2. One job per file and folder

- A file holds one responsibility; a folder holds one kind of thing or one step.
- Pages and route files are thin orchestrators. Business logic lives in the layer that owns it.
- A component that approaches ~250–300 lines is split into sub-components.
- A handler/command file holds one handler; shared helpers move to the owning layer.

## 3. Dependency direction

- Domain/core types depend on nothing outward.
- Application/business logic depends on domain/core and abstract ports, never on transport,
  database drivers, or a sibling service's package.
- Infrastructure implements ports; transport calls application logic.
- The frontend's pure core never imports API clients, state, components, or pages; API clients
  never import pages/components.
- Cross-service/shared code is promoted only when two or more consumers genuinely need it.

## 4. Generated and indexed files

Generated indexes, manifests, and lockfiles are rebuilt by script or tooling, never hand-edited.
If a manifest is part of the completion gate, the script that regenerates it is documented in
`icm/_rules/11-stack-adapters.md`.

## 5. Verification

Run `python3 -I icm/_tools/check_caps.py` plus the project's boundary command from
`icm/_rules/11-stack-adapters.md`. A boundary or size failure blocks completion.
