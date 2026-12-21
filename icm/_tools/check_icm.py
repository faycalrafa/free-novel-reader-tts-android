#!/usr/bin/env python3
"""Check ICM layout, root pointers, stale paths, git hygiene, specs/, and _archive/runs/.

Run from anywhere:
    python3 -I icm/_tools/check_icm.py [ROOT] [--require-clean-specs] [--check-tracked] [--no-git]
ROOT defaults to the repository root above icm/_tools/. Standard library only. Exit 1 on violation.
"""
import re
import subprocess
import sys
from pathlib import Path

try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

SKIP_DIRS = {"node_modules", "dist", "build", ".next", "coverage", "vendor", "__pycache__"}
STALE_PATTERNS = [
    ("unprefixed _tools command", re.compile(r"python3?\s+-I\s+_tools/")),
    ("unprefixed specs stage path", re.compile(r"(?<![A-Za-z0-9_./-])specs/0[1-4]-(?:spec|plan|implement|verify)/")),
    ("unprefixed _rules file path", re.compile(r"(?<![A-Za-z0-9_./-])_rules/\d\d-[a-z0-9-]+")),
    ("unprefixed _templates file path", re.compile(r"(?<![A-Za-z0-9_./-])_templates/[a-zA-Z0-9_-]+\.md")),
    ("unprefixed _archive/runs path", re.compile(r"(?<![A-Za-z0-9_./-])_archive/runs/")),
    ("unprefixed _tools script path", re.compile(r"(?<![A-Za-z0-9_./-])_tools/(?:links|check_caps|check_icm)\.py")),
]
RUN_DIR_RE = re.compile(r"^\d{4}-\d{2}-\d{2}-[a-z0-9-]+$")
UNCHECKED_SLICE_RE = re.compile(r"^\s*-\s*\[ \]\s+Slice\b", re.I | re.M)
ANY_CHECKED_SLICE_RE = re.compile(r"^\s*-\s*\[[xX]\]\s+Slice\b", re.I | re.M)


def first_non_empty_line(path):
    for line in path.read_text(encoding="utf-8-sig", errors="replace").splitlines():
        s = line.strip()
        if s:
            return s
    return ""


def check_structure_and_root(root, v):
    req_files = [
        "AGENTS.md", "CLAUDE.md", "GEMINI.md", "CONTEXT.md", "icm/CONTEXT.md",
        "icm/_rules/00-invariants.md", "icm/_rules/01-change-pipeline.md",
        "icm/_rules/02-auto-plan.md", "icm/_rules/03-docs-and-context-sync.md",
        "icm/_rules/04-testing-and-verification.md", "icm/_rules/08-git-and-release.md",
        "icm/_rules/11-stack-adapters.md",
        "icm/_tools/links.py", "icm/_tools/check_caps.py",
        "icm/_tools/check_icm.py", "icm/_tools/README.md",
        "icm/specs/CONTEXT.md",
        "icm/specs/01-spec/CONTEXT.md", "icm/specs/01-spec/input/.gitkeep",
        "icm/specs/01-spec/output/.gitkeep",
        "icm/specs/02-plan/CONTEXT.md", "icm/specs/02-plan/output/.gitkeep",
        "icm/specs/03-implement/CONTEXT.md", "icm/specs/03-implement/output/.gitkeep",
        "icm/specs/04-verify/CONTEXT.md", "icm/specs/04-verify/output/.gitkeep",
        "icm/docs/CONTEXT.md", "icm/docs/history.md",
        "icm/_archive/README.md", "icm/_archive/runs/INDEX.md",
    ]
    for rel in req_files:
        if not (root / rel).is_file():
            v.append(f"missing required file: {rel}")
    if not (root / "icm/_templates").is_dir():
        v.append("missing required directory: icm/_templates")

    for name in ("CLAUDE.md", "GEMINI.md"):
        p = root / name
        if p.is_symlink():
            v.append(f"{name} must be a regular file, not a symlink")
        elif p.is_file():
            lines = [ln.strip() for ln in p.read_text(encoding="utf-8-sig", errors="replace").splitlines()]
            if "@./AGENTS.md" in lines:
                v.append(f"{name} uses '@./AGENTS.md' instead of '@AGENTS.md'")
            elif "@AGENTS.md" not in lines:
                v.append(f"{name} does not contain '@AGENTS.md'")

    for stray in ("_rules", "_templates", "_tools", "_archive", "specs", "docs"):
        if (root / stray).exists():
            v.append(f"stray root directory outside icm/: {stray}/")


def check_stale_paths(root, v):
    for p in sorted(root.rglob("*.md")):
        rel = p.relative_to(root).as_posix()
        parts = p.relative_to(root).parts
        if any(part.startswith(".") or part in SKIP_DIRS for part in parts[:-1]):
            continue
        if rel.startswith("icm/_archive/"):
            continue
        text = p.read_text(encoding="utf-8-sig", errors="replace")
        for lineno, line in enumerate(text.splitlines(), 1):
            for label, pat in STALE_PATTERNS:
                if pat.search(line):
                    v.append(f"{rel}:{lineno}: {label}: {line.strip()}")
                    break


def check_git_hygiene(root, run_dirs, check_tracked, v):
    if not (root / ".git").exists():
        return
    probe = [
        "icm/_archive/runs/INDEX.md",
        "icm/_archive/runs/2099-01-01-probe/01-spec/spec.md",
        *[f"icm/_archive/runs/{d.name}" for d in run_dirs],
    ]
    res = subprocess.run(
        ["git", "-C", str(root), "check-ignore", "--no-index", *probe],
        capture_output=True, text=True,
    )
    if res.returncode == 0:
        for line in res.stdout.strip().splitlines():
            v.append(f"gitignored archived path (must be tracked): {line}")
    elif res.returncode not in (1,):
        v.append(f"git check-ignore failed (exit {res.returncode}): {res.stderr.strip()}")

    if check_tracked:
        for d in run_dirs:
            rel = f"icm/_archive/runs/{d.name}"
            ls = subprocess.run(["git", "-C", str(root), "ls-files", rel], capture_output=True, text=True)
            if ls.returncode != 0 or not ls.stdout.strip():
                v.append(f"archived run is not tracked in git: {rel}/")


def check_active_specs(root, require_clean, v):
    specs = root / "icm/specs"
    if not specs.is_dir():
        return
    folders = [
        specs / "01-spec/input", specs / "01-spec/output",
        specs / "02-plan/output", specs / "03-implement/output", specs / "04-verify/output",
    ]
    active = []
    for folder in folders:
        if folder.is_dir():
            for f in sorted(folder.rglob("*")):
                if f.is_file() and f.name != ".gitkeep":
                    active.append(f.relative_to(root).as_posix())
    if not active:
        return
    if require_clean:
        v.append("unarchived active run artifacts in icm/specs/: " + ", ".join(active))
        return

    has_spec = (specs / "01-spec/output/spec.md").is_file()
    plan_file = specs / "02-plan/output/master-plan.md"
    has_plan = plan_file.is_file()
    impl_files = [p for p in (specs / "03-implement/output").glob("*") if p.is_file() and p.name != ".gitkeep"]
    ver_files = [p for p in (specs / "04-verify/output").glob("*") if p.is_file() and p.name != ".gitkeep"]
    if has_plan and not has_spec:
        v.append("icm/specs/02-plan/output/master-plan.md exists without 01-spec/output/spec.md")
    if impl_files and not has_plan:
        v.append("icm/specs/03-implement/output/ has files without 02-plan/output/master-plan.md")
    if ver_files and not ((specs / "03-implement/output/changes.md").is_file()
                          and (specs / "03-implement/output/check.md").is_file()):
        v.append("icm/specs/04-verify/output/ has files without 03-implement/output/{changes.md,check.md}")
    ver_check = specs / "04-verify/output/check.md"
    if ver_check.is_file() and first_non_empty_line(ver_check).startswith("pass"):
        v.append("icm/specs/04-verify/output/check.md passed but run was not archived to icm/_archive/runs/")
    if has_plan:
        plan_text = plan_file.read_text(encoding="utf-8-sig", errors="replace")
        if ANY_CHECKED_SLICE_RE.search(plan_text) and not UNCHECKED_SLICE_RE.search(plan_text):
            if not impl_files or not ver_files:
                v.append("all slices ticked in master-plan.md but 03-implement/04-verify output incomplete")


def parse_index_paths(index_path):
    rows = []
    if not index_path.is_file():
        return rows
    for line in index_path.read_text(encoding="utf-8-sig", errors="replace").splitlines():
        s = line.strip()
        if not s.startswith("|"):
            continue
        cells = [c.strip() for c in s.strip("|").split("|")]
        if len(cells) < 5 or cells[0].lower() == "date" or set(cells[0]) <= {"-", ":"}:
            continue
        path_cell = cells[4].strip().strip("`").strip()
        rows.append(path_cell)
    return rows


def check_archived_runs(root, v):
    runs_dir = root / "icm/_archive/runs"
    if not runs_dir.is_dir():
        return []

    run_dirs = sorted(d for d in runs_dir.iterdir() if d.is_dir())
    if (runs_dir / "LEGACY_RUNS.md").exists():
        v.append("unexpected legacy allowlist file: icm/_archive/runs/LEGACY_RUNS.md")

    index_paths = parse_index_paths(runs_dir / "INDEX.md")
    indexed_dirs = set()
    for p in index_paths:
        expected_prefix = "icm/_archive/runs/"
        if not p.startswith(expected_prefix):
            v.append(f"INDEX.md row path must start with {expected_prefix!r}: {p}")
            continue
        slug = p[len(expected_prefix):].rstrip("/")
        if not slug or "/" in slug or not (runs_dir / slug).is_dir():
            v.append(f"INDEX.md row points to missing directory: {p}")
            continue
        indexed_dirs.add(slug)

    for d in run_dirs:
        if not RUN_DIR_RE.match(d.name):
            v.append(f"invalid archived run directory name (expect YYYY-MM-DD-slug): icm/_archive/runs/{d.name}")
        if not any(f.is_file() for f in d.rglob("*")):
            v.append(f"empty archived run directory: icm/_archive/runs/{d.name}")
        if d.name not in indexed_dirs:
            v.append(f"archived run missing from icm/_archive/runs/INDEX.md: icm/_archive/runs/{d.name}/")

        for rel in ("01-spec/request.md", "01-spec/spec.md", "02-plan/master-plan.md",
                    "03-implement/changes.md", "03-implement/check.md",
                    "04-verify/verify.md", "04-verify/check.md"):
            if not (d / rel).is_file():
                v.append(f"archived run {d.name} missing required file: {rel}")
        if (d / "01-spec/input").exists():
            v.append(f"archived run {d.name} still has nested 01-spec/input/ (flatten to 01-spec/request.md)")

        plan = d / "02-plan/master-plan.md"
        if plan.is_file() and UNCHECKED_SLICE_RE.search(plan.read_text(encoding="utf-8-sig", errors="replace")):
            v.append(f"archived run {d.name} has unchecked Slice checkbox in 02-plan/master-plan.md")

        for st in ("03-implement", "04-verify"):
            chk = d / st / "check.md"
            if chk.is_file() and not first_non_empty_line(chk).startswith("pass"):
                v.append(f"archived run {d.name} {st}/check.md does not start with 'pass'")

    return run_dirs


def main():
    args = sys.argv[1:]
    require_clean = "--require-clean-specs" in args
    check_tracked = "--check-tracked" in args
    no_git = "--no-git" in args
    pos = [a for a in args if a not in ("--require-clean-specs", "--check-tracked", "--no-git")]
    if any(a.startswith("-") for a in pos) or len(pos) > 1:
        print("usage: check_icm.py [ROOT] [--require-clean-specs] [--check-tracked] [--no-git]", file=sys.stderr)
        sys.exit(2)

    if pos:
        root = Path(pos[0]).resolve()
    else:
        root = Path(__file__).resolve().parent.parent
        if root.name == "icm":
            root = root.parent
    if not root.is_dir():
        print(f"not a directory: {root}", file=sys.stderr)
        sys.exit(2)

    v = []
    check_structure_and_root(root, v)
    check_stale_paths(root, v)
    check_active_specs(root, require_clean, v)
    run_dirs = check_archived_runs(root, v)
    if not no_git:
        check_git_hygiene(root, run_dirs, check_tracked, v)

    for item in v:
        print(f"VIOLATION  {item}")
    print(f"{len(run_dirs)} archived runs, {len(v)} violations")
    sys.exit(1 if v else 0)


if __name__ == "__main__":
    main()
