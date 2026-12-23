# Change ledger

Newest first. One line per shipped change; link the archived run when useful. This is history,
not status: the active run lives in `icm/specs/*/output/`, finished runs in
`icm/_archive/runs/` (indexed by `icm/_archive/runs/INDEX.md`).

| Date | Change | Areas |
|---|---|---|
| `2026-12-23` | Shipped v5.1.0 (`versionCode = 66`): own car screen in AutoDroid (`car/`) with reader, library, chapter jumps, Audio Studio and browser tabs, one browser shared by phone and car (`BrowserSession`), still media card in the car | `android-app/`, `.github/workflows/release.yml`, `icm/` |
| `2026-12-23` | Shipped v5.0.1 (`versionCode = 65`): highlight no longer one paragraph behind, all speech engines visible (`<queries>`), option to follow Android's default voice, engine started once | `android-app/`, `.github/workflows/release.yml`, `icm/` |
| `2026-12-23` | Shipped v5.0.0 (`versionCode = 64`; tested first as v5.0.0-beta.1): player owns its position, scans keep progress and chapters, next chapter preloaded and queued, Dark and Light theme (Sepia removed), native code editor instead of the bundled web editor, `ambient` scene engine for card and reader with a picker screen, all source files within the line cap, shrunk release build, one documentation page per feature | `android-app/`, `.github/workflows/release.yml`, `icm/` |
| `2026-12-22` | Shipped v4.9.0 (`versionCode = 62`): Media3 `PlayerInfo` crash fix (`AutoForwardingListener`, clamped indices, metadata-only updates), quick-toolbar FGS churn & TTS default-voice reset fixes, `FileIdentityDeduplicator` + multi-root coalesced delta scans, unobstructed mobile & Android Auto cards with 5 selectable `MediaCardAnimationTheme` themes + `NONE`, and 48h `PersistentErrorLogStore` error/crash persistence | `android-app/`, `.github/workflows/release.yml`, `icm/` |
| `2026-12-21` | Shipped v4.8.0 (`versionCode = 61`): Android Auto 3-paragraph Now Playing reading card (`AutoParagraphArtworkRenderer`) and queue timeline (`AutoParagraphWindowTimeline`), visible live Speed toggle (`1.0x`–`2.0x`) with `-1 ¶`/`+1 ¶` in overflow, crash-safe `AutoForwardingPlayer` (URI-less guard, searchQuery dispatch, permissive `onConnect`), and `onUpdateNotification` channel race fix | `android-app/`, `.github/workflows/release.yml`, `icm/` |
| `2026-12-21` | Shipped v4.7.0 (`versionCode = 60`): Room schema v2 (`dirSignature`) + lazy per-novel cache, off-lock `BackgroundPersistenceQueue`, `DirectoryFingerprint` delta scan + 30 s resume debounce, async startup I/O + keyed Compose lists, and Android Auto `MediaLibraryService` (chunked browse tree, Audio Studio, voice search, resumption, custom actions) | `android-app/`, `.github/workflows/release.yml`, `icm/` |
| `2026-12-21` | Instantiated ICM workspace from `icm-template`, archived legacy root docs, authored performance & Android Auto audit report, drafted spec & 8-slice master plan (no app code edited) | `AGENTS.md`, `CONTEXT.md`, `android-app/CONTEXT.md`, `icm/` |
