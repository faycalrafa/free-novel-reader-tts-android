# Run archive index

One row per finished pipeline run, appended by `specs/04-verify` (`_rules/03-docs-and-context-sync.md`
§3).
Read this file only for bug-fix or regression triage (`_rules/00-invariants.md`, Archive
access); then open only the matching run's `03-implement/changes.md` and `04-verify/verify.md`.

| Date | Run Slug | Summary | Modules / Key Files Touched | Path |
|---|---|---|---|---|
| 2026-12-21 | perf-optimization-and-android-auto | Shipped v4.7.0 (`versionCode = 60`): Room schema v2 (`dirSignature`) + lazy per-novel cache, off-lock `BackgroundPersistenceQueue`, `DirectoryFingerprint` delta scan + 30 s resume debounce, async startup I/O + keyed Compose lists, and Android Auto `MediaLibraryService` (chunked browse tree, Audio Studio, voice search, resumption, custom actions) | `android-app/app/src/main/java/com/novelarrow/reader/{data/db,data/repository,data/backup,data/userscript,data/updater,playback,ui/reader}/`, `android-app/app/src/main/res/xml/automotive_app_desc.xml`, `AndroidManifest.xml`, `build.gradle.kts`, `.github/workflows/release.yml` | `icm/_archive/runs/2026-12-21-perf-optimization-and-android-auto/` |
| 2026-12-21 | android-auto-paragraph-view-and-crash-fix | Shipped v4.8.0 (`versionCode = 61`): Android Auto 3-paragraph Now Playing reading card (`AutoParagraphArtworkRenderer`) and queue timeline (`AutoParagraphWindowTimeline`), visible live Speed toggle (`1.0x`–`2.0x`) with `-1 ¶`/`+1 ¶` in overflow, crash-safe `AutoForwardingPlayer` (URI-less guard, `searchQuery` dispatch, permissive `onConnect`), and `onUpdateNotification` channel race fix | `android-app/app/src/main/java/com/novelarrow/reader/{playback,data/updater}/`, `android-app/app/src/main/res/drawable/ic_auto_speed*.xml`, `android-app/app/src/test/java/com/novelarrow/reader/playback/`, `android-app/app/build.gradle.kts`, `.github/workflows/release.yml` | `icm/_archive/runs/2026-12-21-android-auto-paragraph-view-and-crash-fix/` |
