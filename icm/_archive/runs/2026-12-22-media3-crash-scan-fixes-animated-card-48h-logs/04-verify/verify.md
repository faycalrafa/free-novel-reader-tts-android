# Verification — Media3 crash fix, scan/toolbar/TTS fixes, animated media card themes, and 48h error/crash logs

Run slug: `media3-crash-scan-fixes-animated-card-48h-logs` · Plan: `icm/specs/02-plan/output/master-plan.md` (historical archive: `icm/_archive/runs/2026-12-22-media3-crash-scan-fixes-animated-card-48h-logs/02-plan/master-plan.md`)

## Commands run

| Command | Result |
|---|---|
| `JAVA_HOME=/home/faycal/Android/jdk ANDROID_HOME=/home/faycal/Android/Sdk bash -c 'cd android-app && ./gradlew testDebugUnitTest && ./gradlew assembleDebug assembleRelease'` | pass — `BUILD SUCCESSFUL in 780ms` (`testDebugUnitTest`, 26 actionable tasks up-to-date; 60 suites, 337 tests, 0 failures, 0 errors, 0 skipped) and `BUILD SUCCESSFUL in 775ms` (`assembleDebug assembleRelease`, 81 actionable tasks up-to-date) |
| `apksigner verify --print-certs` on `app-debug.apk` & `app-release.apk` | pass — both signed with `release.keystore` SHA-256 `4ea5e2a7e5cd53e7847c93e54d1085510190a926a0019757ede93763d7976b5e` (`versionCode = 62`, `versionName = "4.9.0"`) |
| Boundary, secret & legacy-file checks | pass — 0 layer violations (`ui` / `playback` / `data`), 0 `TtsManager` instantiations in UI, 0 empty catches in new files, 0 secrets/APKs/logs tracked, 0 of the 16 pre-existing legacy >500-line files modified, 3-file version bump synced (`build.gradle.kts`, `release.yml`, `AppUpdateManager.kt` all `4.9.0` / `versionCode = 62`) |
| `python3 -I icm/_tools/links.py` (post-archive) | pass — `33 files, 73 links and inputs checked, 0 broken` (exit `0`) |
| `python3 -I icm/_tools/check_caps.py --skip assets --skip source` | expected legacy-only exit `1` — `273 files checked, 16 violations, 0 exceptions` (0 new violations; all 16 are pre-existing legacy files listed in `icm/_rules/11-stack-adapters.md`, and all 28 new/edited files are ≤500 lines) |
| `python3 -I icm/_tools/check_icm.py --require-clean-specs` (post-archive) | pass — `3 archived runs, 0 violations` (exit `0`) |

## Context Sync

- [x] `android-app/CONTEXT.md` updated (42 lines: `AutoForwardingListener`, `AutoParagraphAnimationOverlay` with 5 `MediaCardAnimationTheme` themes + `NONE`, `FileIdentityDeduplicator`, and 48h `PersistentErrorLogStore`)
- [x] `AGENTS.md` routing unchanged (56 lines; no module or route map change)
- [x] `icm/_rules/11-stack-adapters.md` updated (87 lines: Delivery version sources bumped to `versionCode = 62`, `"4.9.0"`)
- [x] `icm/docs/history.md` updated (`2026-12-22` v4.9.0 row prepended)
- [x] Run archived to `icm/_archive/runs/2026-12-22-media3-crash-scan-fixes-animated-card-48h-logs/` and indexed in `icm/_archive/runs/INDEX.md`

## Decisions made

- **No-op Gradle UP-TO-DATE reuse:** Full `testDebugUnitTest` and `assembleDebug assembleRelease` matched existing build inputs from Slice 5; test XML reports confirmed 60 suites / 337 tests / 0 failures / 0 errors / 0 skipped.
- **Voice-dedup testability (`Slice 1`):** Kept legacy 543-line `TtsManager.kt` untouched by exposing `CoordinatorVoiceEngine.Companion.shouldApplyVoice(...)` for deterministic unit testing.
- **Inode-0 fallback and scan epoch (`Slice 2`):** `FileIdentityDeduplicator.identityKey` checks `st.st_ino != 0L` before using inode keys (handling stub/virtual filesystems in Robolectric) and logs failures with `AppLogger.d`; `WebNovelDownloadHandler` adds `completedScanEpoch` alongside `lastCompletedScanMs` to avoid falsely coalescing sequential same-millisecond scans.
- **Helper extraction for 500-line cap (`Slice 3`):** Extracted `buildNotification(...)` in `ServicePlaybackStateCoordinator.kt` (440 lines) and trimmed oldest legacy bullets in `.github/workflows/release.yml` (494 lines).
- **Robolectric runner & sync logging (`Slice 4`):** `PersistentErrorLogStoreTest` uses Robolectric SDK 33 so `android.util.Log.w` runs on malformed JSON lines; `fd.sync()` failures log via `android.util.Log.w` to avoid silent catches and recursion into `AppLogger`.
- **Legacy cap violations (`check_caps.py`):** Exited `1` solely for the 16 pre-existing legacy files documented in `icm/_rules/11-stack-adapters.md`; zero new or edited files exceed 500 lines.
- **No commit/push in Stage 04:** Left git staging, commit, and push to the orchestrator.

## Verdict

pass — recorded in `check.md`, whose first line is exactly `pass`.
