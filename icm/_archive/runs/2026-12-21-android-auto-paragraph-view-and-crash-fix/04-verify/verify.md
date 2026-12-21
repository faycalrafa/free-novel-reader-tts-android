# Verification — Android Auto 3-Paragraph View, Visible Speed Toggle & Crash Fix

Run slug: `android-auto-paragraph-view-and-crash-fix` · Plan: `icm/specs/02-plan/output/master-plan.md`

## Commands run

| Command | Result |
|---|---|
| `cd android-app && ./gradlew testDebugUnitTest` | pass — `BUILD SUCCESSFUL in 1s` (26 actionable tasks up-to-date; 58 suites, 324 tests, 0 failures, 0 errors, 0 skipped) |
| `cd android-app && ./gradlew assembleRelease -PappVersionName=4.8.0` | pass — `BUILD SUCCESSFUL in 833ms` (44 actionable tasks up-to-date) |
| `/home/faycal/Android/Sdk/build-tools/36.0.0/apksigner verify --print-certs android-app/app/build/outputs/apk/release/app-release.apk` | pass — SHA-256 `4ea5e2a7e5cd53e7847c93e54d1085510190a926a0019757ede93763d7976b5e` (exact match to permanent `release.keystore`) |
| `/home/faycal/Android/Sdk/build-tools/36.0.0/aapt2 dump badging android-app/app/build/outputs/apk/release/app-release.apk` | pass — `package: name='com.novelarrow.reader' versionCode='61' versionName='4.8.0'` (`minSdkVersion:'26'`, `targetSdkVersion:'36'`) |
| Boundary check (`ui.*` imports in `playback/` or `data/`, `TtsManager(` in `ui/`, tracked secrets/APKs/build outputs) | pass — 0 `ui.*` imports, 0 `TtsManager(` instantiations in `ui/`, 0 tracked secrets/APKs/build outputs |
| Version parity (3 canonical version files) | pass — `build.gradle.kts` (`versionCode = 61`, fallback `"4.8.0"`), `.github/workflows/release.yml` (`v4.8.0`, `4.8.0`, 481 lines), `AppUpdateManager.kt` (`getInstalledVersionName()` fallbacks `"4.8.0"`, 497 lines) |
| `python3 -I icm/_tools/links.py` | pass — exit 0 (re-run post-archive) |
| `python3 -I icm/_tools/check_caps.py --skip assets --skip source` | pass (0 new/modified violations) — exit 1 due to 16 pre-existing untouched legacy `.kt` files (`266 files checked, 16 violations, 0 exceptions`) |
| `python3 -I icm/_tools/check_icm.py --require-clean-specs` | pass — exit 0 (re-run post-archive) |

## Context Sync

- [x] `android-app/CONTEXT.md` updated (`NovelAudioPlaybackService` interface summary)
- [x] `AGENTS.md` routing unchanged (no module or route map change)
- [x] `icm/_rules/11-stack-adapters.md` updated (`versionCode = 61`, `"4.8.0"`)
- [x] `icm/docs/history.md` updated (`2026-12-21` shipped row for `v4.8.0`)
- [x] Run archived to `icm/_archive/runs/2026-12-21-android-auto-paragraph-view-and-crash-fix/` and indexed in `icm/_archive/runs/INDEX.md`

## Decisions made

- Rendered the 3-paragraph Android Auto reading card using a 512×512 Canvas artwork bitmap (`AutoParagraphArtworkRenderer`, JPEG quality 88, memoized on `Dispatchers.Default`) combined with `AutoParagraphWindowTimeline` (queue window `[prev, current, next]`) and `MediaMetadata.description` so both official and open-source Android Auto clients surface the previous, current, and next paragraphs.
- Pinned the live-updating Speed toggle (`ACTION_CYCLE_SPEED`, `1.0x`–`2.0x` dynamic label + vector badge) to `CommandButton.SLOT_FORWARD_SECONDARY` (with `SLOT_BACK_SECONDARY` / `SLOT_OVERFLOW` fallbacks) and placed `-1 ¶` / `+1 ¶` in `CommandButton.SLOT_OVERFLOW` so Play/Pause, Next Chapter, and Speed remain directly visible on the player bar.
- Hardened all known Media3 virtual-method `NullPointerException` vectors (URI-less `setMediaItems`/`addMediaItems`/`clearMediaItems` interception in `AutoForwardingPlayer`, `searchQuery` resolution and blank-`mediaId` session restore, null `LibraryParams` tolerance, guarded `onConnect`/`onCustomCommand`/`onMediaButtonEvent`/`prepare`/`play`/`pause`/`stop`/`seekTo`) because the supplied crash log was truncated at `Attempt to invoke virtual method`.
- Overrode `MediaSessionService.onUpdateNotification` without calling `super` to delegate directly to `ServicePlaybackStateCoordinator.refreshNotificationIfActive`, eliminating the notification ID `1001` channel race between `DefaultMediaNotificationProvider` (`1001:default_channel_id`) and `novel_tts_channel`.
- Bumped version from `4.7.0` (`versionCode = 60`) to `4.8.0` (`versionCode = 61`) across all 3 canonical version sources synchronously.
- Trimmed the oldest legacy `v3.2.0` M1–M5 release notes section from `.github/workflows/release.yml` so the workflow file remains strictly `<= 500` lines (481 lines).

## Verdict

pass — recorded in `check.md`, whose first line is exactly `pass`.
