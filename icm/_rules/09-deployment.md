# Deployment and irreversible actions

Canonical source for releasing a verified build. Run only when deployment is explicitly approved.

## 1. Preconditions

- Repository clean and pushed; verification suite passed.
- The version bump is committed when runtime code changed.
- Required credentials and target access are available; never embed them in the repository.
- A rollback path exists and is named in the plan.

## 2. Environment

- Production mode, not development/debug mode; all auth bypasses and verbose fixtures disabled.
- High-entropy secrets; least-privilege credentials; secrets injected at runtime, never baked into
  the image or client bundle.
- Public surfaces expose only the intended ports/routes. Internal service, database, RPC, and
  admin ports stay on the private network.
- Data stores support the transactional/isolation guarantees the application assumes; document
  that requirement in `icm/_rules/11-stack-adapters.md`.

## 3. Sequence

1. Re-run the full verification suite from `icm/_rules/11-stack-adapters.md`.
2. Build and publish the artifact with an immutable version tag.
3. Deploy the exact tag; never deploy “latest” without noting the resolved digest/tag.
4. Verify health, version, and the changed route/shape live.
5. Record the result and rollback trigger in `icm/specs/04-verify/output/verify.md`.

## 4. Irreversible actions

Production deploy, publish, destructive migration, force-push, and release tagging are gated:
they require fresh explicit confirmation, even inside an approved plan. Docs-only changes do not
need a deployment.

## 5. Failure

If a check or deploy target is unreachable, stop and report the exact blocker. Do not mask exit
codes, retry destructively, or leave the environment in a partially updated state.
