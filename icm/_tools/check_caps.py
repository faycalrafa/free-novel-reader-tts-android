#!/usr/bin/env python3
"""Check the workspace line caps from icm/_rules/07-file-size-and-boundaries.md. Exit 1 on any violation.

Run from anywhere:
    python3 -I icm/_tools/check_caps.py [ROOT] [--skip FOLDER ...] [--ext .EXT ...]
ROOT defaults to the repository root that holds icm/_tools/ (or the folder that holds _tools/).
Standard library only.

Caps:
  AGENTS.md (at ROOT)            fewer than 60 lines
  every CONTEXT.md               fewer than 80 lines
  icm/_rules/*.md                fewer than 200 lines
  source files (SOURCE_EXTS)     at most 500 lines

Skipped everywhere: dot-folders, node_modules/, dist/, build/, coverage/, vendor/, __pycache__/,
any _archive/ or _templates/ folder, lockfiles, and any folder named with --skip.
--ext adds a source extension.

A file may opt out with a reason in its first 10 lines, in its own comment syntax:
    <!-- cap-exception: reason -->   // cap-exception: reason   # cap-exception: reason
An exception without a reason does not count. Exceptions are listed but never fail the run.
"""
import re
import sys
from pathlib import Path

try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

SKIP_DIRS = {"node_modules", "dist", "build", "coverage", "vendor", "__pycache__",
             "_archive", "_templates"}
LOCKFILES = {"package-lock.json", "npm-shrinkwrap.json", "yarn.lock", "pnpm-lock.yaml",
             "bun.lockb", "go.sum", "Cargo.lock", "poetry.lock", "Pipfile.lock",
             "composer.lock", "Gemfile.lock", "uv.lock"}
SOURCE_EXTS = {".go", ".ts", ".tsx", ".js", ".jsx", ".mjs", ".cjs", ".py", ".css", ".scss",
               ".sass", ".less", ".json", ".html", ".vue", ".svelte", ".rs", ".java", ".kt",
               ".swift", ".rb", ".php", ".cs", ".c", ".h", ".cpp", ".hpp", ".sh", ".sql",
               ".yaml", ".yml", ".toml"}
SOURCE_MAX = 500  # inclusive
EXCEPTION = re.compile(r"(?:<!--|//|#|/\*|--)\s*cap-exception:\s*\S")


def line_count(path):
    return len(path.read_text(encoding="utf-8-sig", errors="replace").splitlines())


def has_exception(path):
    try:
        with path.open(encoding="utf-8-sig", errors="replace") as fh:
            head = [next(fh, "") for _ in range(10)]
    except OSError:
        return False
    return any(EXCEPTION.search(line) for line in head)


def cap_for(rel, exts):
    """Return (limit, inclusive, label) for a path relative to ROOT, or None if uncapped."""
    parts = rel.parts
    if rel.as_posix() == "AGENTS.md":
        return 60, False, "AGENTS.md < 60"
    if rel.name == "CONTEXT.md":
        return 80, False, "CONTEXT.md < 80"
    if len(parts) >= 2 and parts[-2] == "_rules" and rel.suffix == ".md":
        return 200, False, "_rules/*.md < 200"
    if rel.suffix.lower() in exts and rel.name not in LOCKFILES:
        return SOURCE_MAX, True, f"source <= {SOURCE_MAX}"
    return None


def main():
    args, skip, exts = sys.argv[1:], set(SKIP_DIRS), set(SOURCE_EXTS)
    for flag, target in (("--skip", skip), ("--ext", exts)):
        while flag in args:
            i = args.index(flag)
            if i + 1 >= len(args):
                print(f"usage: {flag} needs a value", file=sys.stderr)
                sys.exit(2)
            value = args[i + 1]
            target.add(value if flag == "--skip" or value.startswith(".") else "." + value)
            del args[i:i + 2]
    if args:
        root = Path(args[0]).resolve()
    else:
        root = Path(__file__).resolve().parent.parent
        if root.name == "icm":
            root = root.parent
    if not root.is_dir():
        print(f"not a directory: {root}", file=sys.stderr)
        sys.exit(2)

    violations, exceptions, checked = [], [], 0
    for path in sorted(root.rglob("*")):
        if not path.is_file():
            continue
        rel = path.relative_to(root)
        if any(p.startswith(".") or p in skip for p in rel.parts[:-1]):
            continue
        cap = cap_for(rel, exts)
        if cap is None:
            continue
        limit, inclusive, label = cap
        checked += 1
        n = line_count(path)
        over = n > limit if inclusive else n >= limit
        if not over:
            continue
        entry = f"{rel.as_posix()}: {n} lines ({label})"
        (exceptions if has_exception(path) else violations).append(entry)

    for e in exceptions:
        print(f"exception  {e}")
    for v in violations:
        print(f"VIOLATION  {v}")
    print(f"{checked} files checked, {len(violations)} violations, {len(exceptions)} exceptions")
    sys.exit(1 if violations else 0)


if __name__ == "__main__":
    main()
