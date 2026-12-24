# Stack adapters — BookReader TTS

Canonical source for every project-specific fact. When any other doc conflicts with this file, this file wins.

## Scope

- **Lives only here:** exact language/runtime/framework versions, stack CLI commands (test, build, release), signing keystore details, version sources, and repo paths.
- **May appear elsewhere:** names of stack layers, libraries, frameworks, folders, and architectural patterns.
- **Workspace tools:** `python3 -I icm/_tools/links.py`, `python3 -I icm/_tools/check_caps.py`, `python3 -I icm/_tools/check_icm.py`, and `python3 icm/tools/tg_notify.py`.

## Identity

| Item | Value |
|---|---|
| Project | BookReader TTS |
| Purpose | Offline-first Android novel reader with native Text-to-Speech, Room library persistence, userscript browser engine, Audio Studio MP3 export, and Media3 background audio |
| Artifact that leaves the workspace | Signed Android APK (`app-release.apk` / `update-latest.apk`) |
| Owner | Faycal Rafa |
| Repository | `https://github.com/faycalrafa/free-novel-reader-tts-android` |

## Source roots and layers

| Item | Value |
|---|---|
| Source roots | `android-app/` (app module `app/`), `android-app/phonon/` (engine module) (legacy `source/` web prototype is read-only and skipped by cap checks) |
| Languages / runtimes (exact versions) | AGP `9.0.1`, Kotlin `2.3.20`, KSP `2.3.12`, JDK `17`, `compileSdk 36`, `targetSdk 36`, `minSdk 26`, ABIs `arm64-v8a`, `x86_64` |
| Key dependencies (exact versions) | Compose BOM `2026.03.01`, Media3 `1.5.1`, Room `2.8.5`, Coroutines `1.10.2`, Kotlinx Serialization `1.8.0`, Jsoup `1.18.3`, Markwon `4.6.2`, Jump3r `1.0.5`, PdfBox-Android `2.0.27.0`, DataStore `1.1.2`, DocumentFile `1.0.1`, Navigation3 `1.0.1`, Lifecycle `2.10.0`, Activity `1.13.0`, Core KTX `1.18.0`, JUnit `4.13.2`, Robolectric `4.14.1`, JNA `5.17.0` (`:phonon`) |
| Speech runtime and models (`:phonon`) | `gradium-ai/xn-ptts` commit `111e57a8d63a8a2a58b00f5731e824ecca0e766b`; built-in model from the release APK of `OnjLouis/phononAndroid` `v2.0.9`, pinned by SHA-256 in `android-app/phonon/tools/prepare.sh`; NDK `28.2.13676358` |
| Package manager and lockfile | Gradle Wrapper (`android-app/gradlew`) + version catalog (`android-app/gradle/libs.versions.toml`) |
| Layers (inner → outer) | `data.model` → `ambient` (drawing only) / `data.db` / `data.parser` / `data.repository` → `playback` / `browser.engine` → `ui.*` (ViewModel + delegates + Compose screens); `theme` and `util` serve all layers |
| Forbidden dependencies | UI/ViewModels must not instantiate `TtsManager` directly or embed multi-line JS strings; ViewModels must not hold `Context`/`Activity`/`View`/`WebView` references; Main thread must not execute disk/DB/JSON I/O |

## Commands

| Check | Exact command |
|---|---|
| Prepare engine files (once, and after `prepare.sh` changes) | `android-app/phonon/tools/prepare.sh` (needs Rust and `ANDROID_NDK_HOME`) |
| Test | `cd android-app && ./gradlew :app:testDebugUnitTest :phonon:testDebugUnitTest` |
| Build (debug) | `cd android-app && ./gradlew :app:assembleDebug :phonon:assembleDebug` |
| Build (release) | `cd android-app && ./gradlew :app:assembleRelease :phonon:assembleRelease` |
| Engine release decision | `python3 -I android-app/phonon/tools/release_plan.py --self-test` |
| Link / doc check | `python3 -I icm/_tools/links.py` |
| Size caps | `python3 -I icm/_tools/check_caps.py --skip assets --skip source` |
| ICM integrity check | `python3 -I icm/_tools/check_icm.py` (add `--require-clean-specs` when no run is active) |

## Limits

| Item | Value |
|---|---|
| File extensions covered by the size cap | `.kt, .java, .xml, .yml, .yaml, .json, .sh, .py` (matches `icm/_tools/check_caps.py` defaults) |
| Max source lines | `500` |
| Extra folders `check_caps.py` skips | `assets` (`assets/screenshots/`, pictures of the README), `source` (legacy web prototype) |
| Files allowed over 500 lines | `DefaultUserscriptTemplates.kt` and `WebScriptInjector.kt`, each with a `cap-exception` line for embedded JavaScript |
| Generated files (never hand-edit) | `android-app/app/build/`, `android-app/phonon/build/`, `android-app/phonon/prebuilt/`, Room generated DAO impls |

## Data and contracts

| Item | Value |
|---|---|
| Room database | `bookreader_room.db` (WAL mode, schema v2 via `MIGRATION_1_2` adding `novels.dirSignature`) — entities: `NovelEntity`, `ChapterEntity`, `AppMetaEntity` |
| Domain models | `android-app/app/src/main/java/com/novelarrow/reader/data/model/Models.kt` |
| Sync & settings files | `.progress.json`, `novel_settings_v1.json`, `novel_browser_settings_v1.json`, `novel_shared_tts_settings_v1.json`, `userscripts_db_v1.json`, `browser_history_v1.json`, `download_history_v1.json` |
| Backup files | `.novelreader_library.json`, `.novelreader_folders.json`, `.novelreader_preferences.json` |

## Security and signing

| Item | Value |
|---|---|
| Permanent release keystore | `android-app/app/keystore/release.keystore` (alias `novelarrow`, SHA-256 `4E:A5:E2:A7:E5:CD:53:E7:84:7C:93:E5:4D:10:85:51:01:90:A9:26:A0:01:97:57:ED:E9:37:63:D7:97:6B:5E`) |
| Build signing invariant | BOTH `debug` and `release` buildTypes MUST reference `signingConfigs.getByName("release")` to prevent `INSTALL_FAILED_UPDATE_INCOMPATIBLE` |
| Release shrinking | R8 code and resource shrinking is on for `release`; rules with reasons in `android-app/app/proguard-rules.pro`; `mapping.txt` in `android-app/app/build/outputs/mapping/release/` (not in git) |
| Irreversible actions | Version bump, `git push origin main`, destructive DB migration, release publish |

## Experience

| Item | Value |
|---|---|
| Supported locales | English and Arabic UI in both apps (Arabic is right to left, font Noto Kufi Arabic); TTS language support includes EN, AR, FR, CJK sentence splitting |
| Interface texts | `res/values/` and `res/values-ar/` of each app, never in code. Every new text goes to both languages; `UiTextTest` (`:app`) and `StringsTest` (`:phonon`) check it |
| Book formats | PDF, EPUB, FB2 (also zipped), MOBI, AZW, AZW3, DOCX, ODT, RTF, TXT, Markdown, HTML; also inside ZIP, GZ and TAR.GZ archives |
| Themes | `DARK` (default), `LIGHT` (Material 3 Jetpack Compose); a stored `SEPIA` loads as `DARK` |
| Accessibility baseline | Content descriptions on icon actions, responsive `FlowRow` layouts, `AUDIO_BECOMING_NOISY` pause |

## Delivery

| Item | Value |
|---|---|
| Default branch | `main` |
| CI/CD release workflow | `.github/workflows/release.yml` (builds & publishes GitHub release on push to `main`) |
| Version sources (update ALL 3 synchronously; `versionCode` +1) | 1. `android-app/app/build.gradle.kts` (`versionCode = 68`, fallback `"5.3.0"`) · 2. `.github/workflows/release.yml` (`DATE_TAG`, `APP_VERSION_NAME`, `-PappVersionName`, release `name`, `prerelease` & `body`) · 3. `android-app/app/src/main/java/com/novelarrow/reader/data/updater/AppUpdateManager.kt` (`getInstalledVersionName()` fallback `"5.3.0"`) |
| Engine version source | `android-app/phonon/build.gradle.kts` (`versionCode`, `versionName`, each a literal on its own line). Raise its `versionCode` with every change of the module; the release fails otherwise |
| Push policy | Always run `git pull origin main` before starting; push to `origin main` only after explicit approval, tests passing, and version bump |
| Browser automation allowed by default | `no` |
| Human-in-the-loop channel | `icm/tools/tg_config.json` (git-ignored, `chmod 600`) or `TG_BOT_TOKEN` / `TG_CHAT_ID` |
