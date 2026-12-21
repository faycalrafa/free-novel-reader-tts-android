# Verification — Performance Optimization & Android Auto Support

Run slug: `perf-optimization-and-android-auto` · Plan: `icm/_archive/runs/2026-12-21-perf-optimization-and-android-auto/02-plan/master-plan.md` (archived)

## Commands run

| Command | Result |
|---|---|
| `cd android-app && ./gradlew testDebugUnitTest` | pass — `BUILD SUCCESSFUL in 823ms` (26 actionable tasks UP-TO-DATE); 56 suites, 311 tests, 0 failures, 0 errors, 0 skipped (including `DatabaseMigrationV1ToV2Test` 2/2, `ChapterMutationTargetedSyncTest` 2/2, `DirectoryFingerprintTest` 3/3, `ReaderStartupAndResumePerfTest` 2/2, `HeadlessPlaybackByIdTest` 2/2, `AutoMediaLibraryProviderTest` 6/6, `AutoMediaLibraryCallbackTest` 3/3) |
| `cd android-app && ./gradlew assembleRelease -PappVersionName=4.7.0` | pass — `BUILD SUCCESSFUL in 1m 20s` (44 actionable tasks: 37 executed, 7 from cache); `android-app/app/build/outputs/apk/release/app-release.apk` (21M, `versionCode='60'`, `versionName='4.7.0'`, `minSdkVersion='26'`, `targetSdkVersion='36'`) |
| `apksigner verify --print-certs android-app/app/build/outputs/apk/release/app-release.apk` | pass — `Signer #1 certificate DN: CN=NovelArrow, OU=NovelArrow Reader, O=FOSS, C=US`, SHA-256 `4ea5e2a7e5cd53e7847c93e54d1085510190a926a0019757ede93763d7976b5e` (exact match to `release.keystore`) |
| `aapt2 dump xmltree / resources` on release APK | pass — `com.google.android.gms.car.application=@0x7f0d0000` (`res/oc.xml`: `automotiveApp/uses[@name="media"]`), `NovelAudioPlaybackService` exposes `MediaLibraryService`, `MediaSessionService`, `MediaBrowserService`, and `MEDIA_BUTTON` |
| Version bump check (3 canonical files) | pass — `android-app/app/build.gradle.kts` (`versionCode = 60`, fallback `"4.7.0"`), `.github/workflows/release.yml` (`DATE_TAG="v4.7.0"`, `APP_VERSION_NAME: "4.7.0"`, `-PappVersionName=4.7.0`), `AppUpdateManager.kt` (`getInstalledVersionName()` fallbacks `"4.7.0"`) |
| Boundary & secret check | pass — 0 `ui.*` imports in `data/` or `playback/`, 0 `TtsManager(` instantiations in `ui/`, 0 tracked secrets/APKs/build outputs |
| `python3 -I icm/_tools/links.py` | pass — `38 files, 74 links and inputs checked, 0 broken` (re-run post-archive below) |
| `python3 -I icm/_tools/check_caps.py --skip assets --skip source` | pass (0 new/modified violations) — `261 files checked, 16 violations, 0 exceptions`; all 16 violations are pre-existing untouched legacy `.kt` files (0 overlap with modified or newly created files) |
| `python3 -I icm/_tools/check_icm.py --require-clean-specs` | pass (post-archive — see final check output in run report) |

## Context Sync

- [x] `android-app/CONTEXT.md` updated (`NovelAudioPlaybackService` as `MediaLibraryService`, Room schema v2 + `dirSignature`, `BackgroundPersistenceQueue`, `DirectoryFingerprint`)
- [x] `AGENTS.md` unchanged (module/route map did not change)
- [x] `icm/_rules/11-stack-adapters.md` updated (Room schema v2, version sources `4.7.0` / `versionCode = 60`)
- [x] `icm/docs/history.md` updated (prepended `2026-12-21` shipped row for `v4.7.0`)
- [x] Run archived to `icm/_archive/runs/2026-12-21-perf-optimization-and-android-auto/` and indexed in `icm/_archive/runs/INDEX.md`

## Decisions made

- **Slice 1 exhaustive `when` branch (Option A)**: Added a minimal 1-line `is LibraryUpdateEvent.ProgressUpdated -> Unit` branch in `ReaderViewModel.kt:232` during Slice 1 so `:app:compileDebugKotlin` stayed green without pulling Slice 4's full lightweight progress handler forward.
- **Headless playback placement**: Placed `playNovelChapterById(...)` inside `CoordinatorSessionRestorer.kt` with a thin forwarder in `CoordinatorPlaybackNavigator.kt` to keep `CoordinatorPlaybackNavigator.kt` at or below the 500-line cap (it was already 492 lines).
- **Auto custom layout placement**: Placed `buildAutoCustomLayout()` in `MediaSessionPlayerDelegate.kt` (401 lines) to keep `NovelAudioPlaybackService.kt` (471 lines) comfortably below the 500-line cap.
- **Version bump & gated step**: Applied synchronized version bump `4.6.1` → `4.7.0` (`versionCode` `59` → `60`) across all 3 canonical files (`build.gradle.kts`, `release.yml`, `AppUpdateManager.kt`) and ticked the Final gated step checkbox per explicit user approval for auto-proceed, version bump, push to `main`, and device install.

## Verdict

pass — recorded in `check.md`, whose first line is exactly `pass`.
