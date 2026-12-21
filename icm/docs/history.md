# Change ledger

Newest first. One line per shipped change; link the archived run when useful. This is history,
not status: the active run lives in `icm/specs/*/output/`, finished runs in
`icm/_archive/runs/` (indexed by `icm/_archive/runs/INDEX.md`).

| Date | Change | Areas |
|---|---|---|
| `2026-12-21` | Shipped v4.8.0 (`versionCode = 61`): Android Auto 3-paragraph Now Playing reading card (`AutoParagraphArtworkRenderer`) and queue timeline (`AutoParagraphWindowTimeline`), visible live Speed toggle (`1.0x`–`2.0x`) with `-1 ¶`/`+1 ¶` in overflow, crash-safe `AutoForwardingPlayer` (URI-less guard, searchQuery dispatch, permissive `onConnect`), and `onUpdateNotification` channel race fix | `android-app/`, `.github/workflows/release.yml`, `icm/` |
| `2026-12-21` | Shipped v4.7.0 (`versionCode = 60`): Room schema v2 (`dirSignature`) + lazy per-novel cache, off-lock `BackgroundPersistenceQueue`, `DirectoryFingerprint` delta scan + 30 s resume debounce, async startup I/O + keyed Compose lists, and Android Auto `MediaLibraryService` (chunked browse tree, Audio Studio, voice search, resumption, custom actions) | `android-app/`, `.github/workflows/release.yml`, `icm/` |
| `2026-12-21` | Instantiated ICM workspace from `icm-template`, archived legacy root docs, authored performance & Android Auto audit report, drafted spec & 8-slice master plan (no app code edited) | `AGENTS.md`, `CONTEXT.md`, `android-app/CONTEXT.md`, `icm/` |
