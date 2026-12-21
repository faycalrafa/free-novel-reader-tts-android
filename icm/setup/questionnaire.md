# Project adapters — answer once

Answers go into `icm/_rules/11-stack-adapters.md`, `AGENTS.md`, and the source-root `CONTEXT.md`
files. Do not restate them in stage contracts.

## Identity

1. Project name, one-sentence purpose, owner, and repository URL?
2. What artifact leaves the workspace (service, library, app, document)?

## Source roots

3. Which top-level folders hold source code (e.g. `backend/`, `frontend/`, `src/`, `app/`)?
4. Which languages, runtimes, and package managers?
5. Which folders are factory (stable) vs product (per run)?

## Commands

6. Exact test command(s), including the coverage or manifest gate.
7. Exact build command(s).
8. Exact lint, type-check, and boundary command(s).
9. Exact link/documentation check command.

## Structure and limits

10. Layer boundaries that must never be crossed.
11. File extensions covered by the size limit, and the line limit.
12. Generated files that must never be hand-edited.

## Data and contracts

13. Where is the schema documented, and which model/type files must stay in parity?
14. Which collections, tables, APIs, events, or wire contracts are owned by this project?

## Security and tenancy

15. How are callers authenticated and authorized?
16. How is the tenant or scope resolved (server-side only)?
17. Which routes or operations are public, and why?
18. Which actions are irreversible or release-critical?

## Experience

19. Which locales and direction(s) are supported?
20. Which accessibility rules are non-negotiable?

## Verification and delivery

21. What is the deployment target (ports, hosts, image), and what is the rollback?
22. Is browser automation allowed by default? (Default: no.)
23. Which legacy rule or docs folders should be archived?
24. Which source extensions does the 500-line cap cover, and which extra folders should
    `icm/_tools/check_caps.py` skip (`--skip`)?

## Human-in-the-loop

25. Telegram bot token and chat id: copy `icm/tools/tg_config.example.json` to
    `icm/tools/tg_config.json` (git-ignored, `chmod 600`) or set `TG_BOT_TOKEN` / `TG_CHAT_ID`.
    Never paste the token into a tracked file.
