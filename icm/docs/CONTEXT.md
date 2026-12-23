# Documentation shelf

One job: route to the detailed documentation packs and the change ledger.

## Contents

| Path | Holds |
|---|---|
| [`architecture/android-guidelines.md`](architecture/android-guidelines.md) | Android subsystem contracts, TTS, Browser, Storage, Compose, logging, and signing rules |
| [`features/CONTEXT.md`](features/CONTEXT.md) | One page per app feature: behaviour, key files, stored data, invariants, tests, how to extend |
| [`audits/2026-12-21-performance-and-android-auto-audit.md`](audits/2026-12-21-performance-and-android-auto-audit.md) | Performance bottlenecks (700+ chapter novels) and Android Auto architecture/gap audit |
| [`history.md`](history.md) | Change ledger, newest first |

## Rules

- One canonical home per fact. A module `CONTEXT.md` summarizes and links here; it does not duplicate the pack.
- A changed feature updates its page in `features/`; a new feature gets a page and a row in the index there.
- Update the affected pack in the same change as the code.
- Superseded docs move to `icm/_archive/`; never leave a stale active copy.

## Applies

- [`icm/_rules/03-docs-and-context-sync.md`](../_rules/03-docs-and-context-sync.md)
