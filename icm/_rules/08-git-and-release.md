# Git, versioning, and release

Canonical source for sync, version bumps, commits, pushes, and repository hygiene.

## 1. Start of work

```bash
git pull origin main --rebase
```

With local changes: `git stash --include-untracked` → pull/rebase → `git stash pop`. Never start
on a stale base.

## 2. Version bump

Whenever runtime code changes (source, build config, container, deployment config):

- Bump the project's canonical version source. If more than one file carries the version, bump
  all of them in the same commit and name the canonical one in `icm/_rules/11-stack-adapters.md`.
- Use SemVer over `origin/main`: PATCH for fixes, MINOR for features, MAJOR for breaking changes.
- Docs/rules-only changes are exempt unless requested.

## 3. Push rule

- Push only after the verification gate and Context Sync pass; never push a red tree.
- Stage intended paths only. Never stage `.env`, secrets, credentials, logs, dependencies, build
  output, coverage, or editor files.
- Commit with a conventional subject under ~72 characters and a body that names the area and why;
  reference the spec when one exists. End with the repository's required attribution line.
- Before pushing, run `git pull --rebase origin main` (or the project's default branch), resolve
  conflicts, and re-run the affected checks.
- Push the current branch with `git push -u origin HEAD`. Push directly to the default branch only
  when the user explicitly asks for it or `icm/_rules/11-stack-adapters.md` declares a direct-to-main
  policy. Never force-push a published branch without explicit approval.
- After pushing, `git status -sb` must be clean and in sync. Report the branch and commit hash.

## 4. Hygiene

Keep dependencies, build output, local databases, coverage, logs, `.env*`, and editor files
untracked. The project's ignore file is the source of truth; update it when a new artifact class
appears. Archived runs under `icm/_archive/runs/` are committed with their run and are never added
to `.gitignore`.

## 5. Release notes

State user-visible changes and breaking changes in the task summary. Security and data-integrity
fixes are release-critical and flagged for mandatory deployment. Deployment itself follows
`icm/_rules/09-deployment.md` and is a separate approved step.
