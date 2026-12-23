# Master plan — Phonon voices companion app

- Run slug: `phonon-voices-companion` (the archive folder becomes `icm/_archive/runs/2026-12-23-phonon-voices-companion/`)
- Spec: `icm/specs/01-spec/output/spec.md`
- Status: auto-approved 2026-12-23 (auto-proceed)

## Goal

Add module `:phonon`, an Android speech engine app on the official Phonon runtime with built-in voices. BookReader
installs and uses it, and CI publishes it beside BookReader, building it only when it changed.

## Inputs read

- `android-app/CONTEXT.md`, `icm/_rules/02`, `07`, `08`, `11`; `AppUpdateManager.kt`, `AudioExportEngine.kt`,
  `AudioExportJobs.kt`, `VoiceEngineScreen.kt`, `VoiceSelectionContent.kt`, `theme/*.kt`, `release.yml`
- `gradium-ai/xn-ptts` v0.10.1: `ptts-ffi`, `android/PhononTTS.kt`, `android/tts-engine`; `OnjLouis/phononAndroid` 2.0.9

## Shared facts

- Shell environment for every Gradle command: `export JAVA_HOME=$HOME/Android/jdk ANDROID_HOME=$HOME/Android/Sdk`.
- For Rust: `export RUSTUP_HOME=$HOME/Android/rust/rustup CARGO_HOME=$HOME/Android/rust/cargo PATH=$HOME/Android/rust/cargo/bin:$PATH ANDROID_NDK_HOME=$HOME/Android/Sdk/ndk/28.2.13676358`.
- Paths below starting with `P/` mean `android-app/phonon/`; `K/` means `android-app/phonon/src/main/java/com/novelarrow/phonon/`;
  `B/` means `android-app/app/src/main/java/com/novelarrow/reader/`.
- Every source file at most 500 lines. No empty `catch`: every failure is logged with `Log.w` in `:phonon`, `AppLogger` in `:app`.
- User-facing text is plain, short English. Comments only where the reason is not obvious. No commits by slices.

## Slice checklist

- [x] Slice 1 — Module, runtime and model preparation
- [x] Slice 2 — Speech engine and language packs
- [x] Slice 3 — Companion app screens
- [x] Slice 4 — BookReader installs and uses it
- [x] Slice 5 — Guarded release, version and docs

## Slice 1 — Module, runtime and model preparation

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `android-app/settings.gradle.kts` | edit | `include(":phonon")` |
| `android-app/gradle/libs.versions.toml` | edit | `jna = "5.17.0"`, library `jna` = `net.java.dev.jna:jna` |
| `P/build.gradle.kts` | create | application module |
| `P/proguard-rules.pro` | create | JNA keep rules |
| `P/.gitignore` | create | `/build`, `/prebuilt` |
| `P/tools/prepare.sh` | create | models and native libraries |
| `P/src/main/AndroidManifest.xml` | create | minimal application |
| `P/src/main/res/values/strings.xml`, `P/src/main/res/values/themes.xml` | create | `app_name` = `Phonon Voices`, `Theme.Phonon` |
| `P/src/main/res/drawable/ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `P/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | create | adaptive icon |
| `P/src/main/assets/voices.json` | create | 107 voices |
| `K/engine/PhononTTS.kt` | create | official JNA wrapper |

**Edit instructions**

1. `P/build.gradle.kts`: plugins `libs.plugins.android.application`, `libs.plugins.compose.compiler`. Namespace and
   `applicationId` `com.novelarrow.phonon`, compileSdk/targetSdk 36, minSdk 26, `versionCode = 1`, `versionName = "1.0.0"` (both
   literals on their own line: CI reads them), `abiFilters` arm64-v8a and x86_64, Java 17, `kotlin { jvmToolchain(17) }`,
   compose on, buildConfig on. Signing config `release` identical to `android-app/app/build.gradle.kts` but with
   `storeFile = file("../app/keystore/release.keystore")`, used by BOTH build types. Release: minify and shrink resources on.
   `sourceSets["main"]`: extra assets dir `prebuilt/assets`, jniLibs dir `prebuilt/jniLibs`. `packaging { jniLibs.useLegacyPackaging = true }`
   (a compressed library makes the download smaller). `testOptions.unitTests.isReturnDefaultValues = true` and
   `isIncludeAndroidResources = true`; lint as in `:app`. Dependencies: compose BOM, ui, material3, material-icons-extended,
   activity-compose, core-ktx, lifecycle-runtime-compose, lifecycle-viewmodel-compose, media3-common, coroutines through
   lifecycle; JNA as `implementation("net.java.dev.jna:jna:${libs.versions.jna.get()}@aar")`; tests: junit, coroutines-test,
   androidx-test-core, robolectric 4.14.1, `org.json:json:20240303`; androidTest: test core, ext junit, runner, with
   `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"`.
   The tasks `merge*Assets` must fail with `Run android-app/phonon/tools/prepare.sh first` when
   `prebuilt/assets/model/model.q8.gguf` or `prebuilt/jniLibs/arm64-v8a/libptts_ffi.so` is missing. This must work with the
   configuration cache (capture plain `File` values) and must not run for unit tests of `:app`. If `:phonon:testDebugUnitTest`
   itself needs merged assets, that is fine: prebuilt files exist when it runs.
2. `P/tools/prepare.sh` (bash, `set -euo pipefail`, executable; usage `prepare.sh [--work DIR]`, default work dir
   `android-app/phonon/build/prepare`; output `android-app/phonon/prebuilt`). Header comment: what, why, inputs. Constants:
   `XN_REPO=https://github.com/gradium-ai/xn-ptts.git`, `XN_COMMIT=111e57a8d63a8a2a58b00f5731e824ecca0e766b`,
   `MODEL_APK_URL=https://github.com/OnjLouis/phononAndroid/releases/download/v2.0.9/Phonon-Android-2.0.9.apk`,
   `MODEL_APK_SHA256=2a4e4011d9e37a795191b6cd495f729418184206ae3c8d622ac3f7be35681783`.
   Skip everything when `prebuilt/.stamp` equals the SHA-256 of the script itself. Steps:
   a. Fetch exactly `XN_COMMIT` (`git init`, `git fetch --depth 1 origin <commit>`, `git checkout FETCH_HEAD`) into `$WORK/xn-ptts`, reused when its HEAD already matches.
   b. Download the APK (`curl -fL --retry 3`), verify its SHA-256, `unzip` `assets/model/*` and `assets/Licenses/*` into a new empty folder.
      Models live there because the original is gated on Hugging Face; the licence allows non-commercial copies.
   c. `cargo build --release -p ptts --example quantize`, then
      `quantize model.safetensors <out>/model.q8.gguf --quant q8 --no-mimi-encoder --force-bf16` (about 74.5 MB).
      Fail if the result is smaller than 60 MB.
   d. Copy `config.json`, `tokenizer.json`, the GGUF and `voices/*.safetensors` except `default.safetensors` to `prebuilt/assets/model/`,
      the licence files to `prebuilt/assets/licenses/`, and write the first 16 hex digits of the SHA-256 over the sorted
      `sha256sum` list of the model folder to `prebuilt/assets/model-id.txt`.
   e. Native: `rustup target add aarch64-linux-android x86_64-linux-android` and install `cargo-ndk` 4.1.2 if the command is missing.
      Flags as in upstream `android/build.sh`: common `-C strip=symbols -C link-arg=-Wl,-z,max-page-size=16384`; arm64
      `-C target-cpu=generic -C target-feature=+dotprod,+fp16`; x86_64 `-C target-cpu=x86-64`, given through
      `CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS` and `CARGO_TARGET_X86_64_LINUX_ANDROID_RUSTFLAGS` with `RUSTFLAGS` and
      `CARGO_ENCODED_RUSTFLAGS` unset. `cargo ndk -t arm64-v8a -t x86_64 -o prebuilt/jniLibs build --release -p ptts-ffi`.
      Then a second arm64 build without `target-feature` into its own `CARGO_TARGET_DIR`, copied to
      `prebuilt/jniLibs/arm64-v8a/libptts_ffi_base.so`, for phones without those instructions. Only `libptts_ffi*.so` may remain in `jniLibs`.
   f. Write the stamp last and print the sizes.
   To save time, pass `--work /tmp/claude-1000/s/126911629803/scratchpad/prepare`; before running, you may `cp -r` nothing else. The
   first run compiles for about 10 minutes: run it in the background and wait for its end.
3. `K/engine/PhononTTS.kt`: copy `/tmp/claude-1000/s/126911629803/scratchpad/xn/src/android/PhononTTS.kt` (Apache-2.0 OR MIT, keep its header and
   name the source and commit), package `com.novelarrow.phonon.engine`. Replace the library loading by
   `Native.load(CpuSupport.libraryName(), Lib::class.java)` and create in the same package `K/engine/CpuSupport.kt`:
   `object CpuSupport { fun libraryName(abi: String = Build.SUPPORTED_ABIS.first(), cpuInfo: String = File("/proc/cpuinfo").readText()): String }`,
   returning `ptts_ffi_base` only when `abi == "arm64-v8a"` and a `Features` line lacks `asimddp` or `asimdhp`, otherwise `ptts_ffi`;
   a failed read of `/proc/cpuinfo` is logged and gives `ptts_ffi_base` on arm64. (`CpuSupport.kt` belongs to this slice.)
4. `P/proguard-rules.pro`: `-keep class com.sun.jna.** { *; }`, `-keep class * implements com.sun.jna.** { *; }`, `-dontwarn java.awt.**`,
   `-keepattributes SourceFile,LineNumberTable`, each with a reason.
5. `P/src/main/assets/voices.json`: generate once with python from
   `/tmp/claude-1000/s/126911629803/scratchpad/dl/apk/assets/voices.json` (order, `name`, `locale`) joined by name with
   `/tmp/claude-1000/s/126911629803/scratchpad/dl/voices.jsonl` (`gender`, `description`). Output objects with keys `name`, `locale` (BCP 47;
   `characters` becomes `en-US`), `gender` (`female`/`male`/empty), `character` (boolean), `description`. One object per line so the
   file has at most 110 lines. UTF-8, not escaped.
6. Manifest: application with label, icon, `Theme.Phonon` (parent `android:Theme.Material.NoActionBar`), `allowBackup="false"`,
   `supportsRtl="true"`. Icon: vector, charcoal `#111113` background, foreground five rounded vertical bars of a sound wave in `#F4F4F5` inside the
   66 dp safe zone. Test: `P/src/test/java/com/novelarrow/phonon/engine/CpuSupportTest.kt` for the four cases (all features, one missing, x86_64, two-line features).

**Do not touch**: `android-app/app/**`, `.github/**`.

**Verification**

```bash
android-app/phonon/tools/prepare.sh --work /tmp/claude-1000/s/126911629803/scratchpad/prepare
cd android-app && ./gradlew :phonon:testDebugUnitTest :phonon:assembleDebug
```

Pass when: both exit 0, and the debug APK contains `assets/model/model.q8.gguf`, 107 files in `assets/model/voices/`, and `libptts_ffi.so` for both ABIs plus `libptts_ffi_base.so`.

**Line cap and boundaries**: `PhononTTS.kt` ~210, `prepare.sh` ~130. **Rollback**: delete `android-app/phonon`, revert the two Gradle files.

## Slice 2 — Speech engine and language packs

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `K/PhononApp.kt` | create | `PhononApp : Application` |
| `K/engine/VoiceCatalog.kt` | create | `PhononVoice`, `VoiceCatalog` |
| `K/engine/LanguagePacks.kt` | create | `LanguagePack`, `LanguagePacks` |
| `K/engine/PackInstaller.kt` | create | `PackInstaller` |
| `K/engine/PackDownloads.kt` | create | `PackState`, `PackDownloads` |
| `K/engine/ModelFiles.kt` | create | `ModelFiles` |
| `K/engine/PhononEngine.kt` | create | `EngineState`, `PhononEngine` |
| `K/engine/SpeedAndPitch.kt` | create | `SpeedAndPitch` |
| `K/engine/PhononSettings.kt` | create | `PhononSettings` |
| `K/service/PhononService.kt`, `K/service/TtsDataActivity.kt` | create | the Android engine |
| `P/src/main/AndroidManifest.xml`, `P/src/main/res/xml/tts_engine.xml` | edit / create | service, activity, INTERNET |
| `P/src/test/java/com/novelarrow/phonon/engine/*Test.kt` | create | see 6 |
| `P/src/androidTest/java/com/novelarrow/phonon/EngineSpeaksTest.kt` | create | see 6 |

**Edit instructions**

1. `VoiceCatalog.kt`: `data class PhononVoice(val name: String, val locale: Locale, val gender: String, val isCharacter: Boolean, val description: String, val packCode: String? = null)`
   with `val language get() = locale.language`. The voice name is what Android and BookReader show and store ("Freya"), so it is the plain, unique name.
   `object VoiceCatalog`: `parse(json: String): List<PhononVoice>`; `builtIn(context)` (cached); `all(context)` = built-in plus the voices of installed packs;
   `find(context, name)`; `matches(voice, lang, country)` comparing ISO 639-1 or -3 and ISO 3166 alpha-2 or -3, ignoring case;
   `default(context, lang, country): PhononVoice?` = the user's chosen voice (`PhononSettings.defaultVoice`) when its language matches, else the first non-character voice
   with language and country, else the first non-character voice with the language, else null; `engineLanguage(voice)`: `no` for `nb`/`no`, otherwise the ISO 639-1 language.
2. `LanguagePacks.kt`: `data class LanguagePack(val code: String, val locale: Locale, val sha256: String, val bytes: Long, val voices: List<String>)`; `LanguagePacks.ALL`, Arabic first, with exactly the
   data (tags, SHA-256, sizes, names) of `CATALOGUE` in `/home/faycal/perso/phononAndroid/app/src/main/java/me/onj/phonon/android/LanguagePacks.java`;
   `url(pack)` = `https://github.com/OnjLouis/phononNVDA/releases/download/language-packs-v1/phonon-<code>.zip`; `members(pack)` = `config.json`, `tokenizer.json`, `model.safetensors`,
   `default-voice.safetensors`, `NOTICE.txt`, `LICENSE-model.txt`, `LICENSE-voices.txt` and `voices/<name>.safetensors`; `folder(context, pack)` = `noBackupFilesDir/packs/<code>-<first 12 of sha256>`;
   `isInstalled` = the folder exists (it only appears by an atomic rename). Mention in a comment that the packs are published by phononNVDA.
   `PackInstaller.install(pack, target: File, input: InputStream, isCancelled: () -> Boolean, onBytes: (Long) -> Unit)`: needs free space of `bytes + 160 MB` else `IOException("Not enough free storage")`;
   writes to a sibling folder `.incoming-<code>`, checks size and SHA-256 (`IOException("The download is damaged. Please try again.")`), unpacks only entries in `members`, refuses any other entry, missing members, or more than 160 MB unpacked,
   deletes the ZIP and `default-voice.safetensors`, renames to `target`; always removes `.incoming-*` on failure. `InterruptedIOException` when cancelled.
   `PackInstaller.download(pack, target, ...)`: HTTPS with `HttpURLConnection`, connect/read timeouts 15 s, redirects followed (HTTPS only), HTTP errors as `IOException("The server answered <code>")`.
3. `PackDownloads` (object): `sealed interface PackState { NotInstalled; Downloading(progress: Float); Installed; Failed(message: String) }`, `states: StateFlow<Map<String, PackState>>`, `initialize(context)`,
   `download(context, pack)`, `cancel(pack)`, `remove(context, pack)`; one job per pack in the application scope (`CoroutineScope(SupervisorJob() + Dispatchers.IO)`), leftovers of interrupted downloads deleted on `initialize`.
   Removing first tells `PhononEngine.release(folder)`, then renames to `.removing-<code>` and deletes. Progress updates at most once per percent.
4. `ModelFiles.prepare(context): File`: reads `assets/model-id.txt`; the target is `noBackupFilesDir/models/<id>`; when absent, checks free space against the asset sizes, copies `assets/model/**` to `<id>.partial`, fsyncs, renames, then deletes other model folders.
   `PhononEngine` (object): `sealed interface EngineState { Preparing; Ready; Failed(message: String) }` as `state: StateFlow`; `prepare(context)` starts loading once off the main thread and can be retried after a failure;
   sets `RAYON_NUM_THREADS=2` with `Os.setenv(..., false)` before the first load. One lock for all native calls. The built-in model stays loaded; at most one pack model is kept beside it, the last used.
   `speak(context, voice, text, isStopped: () -> Boolean, onAudio: (FloatArray) -> Boolean)` blocks: waits for the model, picks the folder, `setLanguage`, `setVoice(voice.name)`, `speak`. When a pack fails to load it logs and throws `IOException`. `release(folder)` closes that model under the lock.
   `SpeedAndPitch(rate: Float, pitch: Float)`: 16-bit mono 24 kHz PCM in, PCM out, using Media3 `SonicAudioProcessor` (`androidx.media3.common.audio`): `process(samples: FloatArray): ByteArray` and `finish(): ByteArray`; rate clamped to 0.5..3, pitch to 0.5..2; both 1 means plain conversion without Sonic. Samples are clamped to [-1, 1] and NaN becomes 0.
   `PhononSettings(context)`: SharedPreferences `phonon`, `defaultVoice: String?`.
5. `PhononService : TextToSpeechService`: the pattern of `/tmp/claude-1000/s/126911629803/scratchpad/xn/src/android/tts-engine/src/main/java/ai/gradium/phonon/tts/PhononService.kt` with the catalogue above.
   `onCreate` starts `PhononEngine.prepare`. `onIsLanguageAvailable`: `LANG_COUNTRY_AVAILABLE` with a matching country, `LANG_AVAILABLE` for the language, `LANG_MISSING_DATA` for a pack that is not installed, else `LANG_NOT_SUPPORTED`; never waits for the model.
   `onLoadLanguage` remembers the language. `onGetVoices`: all voices, `QUALITY_VERY_HIGH`, `LATENCY_LOW`, offline, no features. `onIsValidVoiceName`/`onLoadVoice` by `VoiceCatalog.find`. `onGetDefaultVoiceNameFor` by `VoiceCatalog.default`.
   `onSynthesizeText`: voice by `request.voiceName`, else default for the requested language, else `ERROR_INVALID_REQUEST`; blank text gives start and done; `request.speechRate`/`pitch` are percent;
   audio is cut into pieces of at most `callback.maxBufferSize`, an even number of bytes; stops when `onStop` was called or `audioAvailable` fails; the stop flag is a generation counter so that a late stop cannot hit the next request; errors are logged and reported with `callback.error(code)` followed by `callback.done()`.
   `TtsDataActivity` answers `CHECK_TTS_DATA` (`CHECK_VOICE_DATA_PASS`, `EXTRA_AVAILABLE_VOICES` in the `eng-USA` form, `EXTRA_UNAVAILABLE_VOICES` for packs) and `GET_SAMPLE_TEXT` (a sentence in the asked language from `SampleTexts`, an object in `VoiceCatalog.kt`'s package with one sentence for each of the 15 languages, English as fallback).
   Manifest: service exported, permission `android.permission.BIND_TEXT_SERVICE`, action `android.intent.action.TTS_SERVICE` with DEFAULT category, meta-data `android.speech.tts` → `@xml/tts_engine` (settingsActivity `com.novelarrow.phonon.MainActivity`, added in slice 3); `TtsDataActivity` exported, `Theme.NoDisplay`. Permission `INTERNET`. `PhononApp` calls `PackDownloads.initialize`.
6. Unit tests (Robolectric only where a Context is needed): `VoiceCatalogTest` (the shipped `voices.json`: 107 unique names, every locale one of en-US, en-GB, fr-FR, de-DE, es-ES, es-MX, pt-BR; matching by `eng`/`GBR`; defaults: `en`+`GB` gives a GB voice, chosen voice wins only for its language, unknown language null; pack voice names do not collide with built-in names),
   `PackInstallerTest` (small in-memory ZIPs with a test `LanguagePack`: good one installs; wrong hash, unexpected entry, `../` entry, missing member and cancel leave neither target nor leftovers), `SpeedAndPitchTest` (one second of a 220 Hz tone: rate 2 gives 0.45..0.55 s, rate 1 gives exactly 48000 bytes, pitch 1.5 keeps the length within 5 %, NaN gives 0).
   `EngineSpeaksTest` (instrumented): connects `TextToSpeech` to `com.novelarrow.phonon`, `synthesizeToFile` for Freya in English and Lucien in French, checks a 24 kHz WAV longer than 1 s that is not silent, that rate 2.0 gives less than 0.7 of the length at 1.0, and that `voices` has at least 107 entries; allow 90 s for the first start.

**Do not touch**: `android-app/app/**`, `P/tools/**`.

**Verification**

```bash
cd android-app && ./gradlew :phonon:testDebugUnitTest :phonon:assembleDebug :phonon:assembleDebugAndroidTest
```

Pass when: exit 0. The orchestrator runs the instrumented test on an emulator.

**Line cap and boundaries**: each file under 300 lines. `engine` must not import `service` or `ui`. **Rollback**: delete the new files.

## Slice 3 — Companion app screens

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `K/theme/Theme.kt`, `K/theme/Color.kt` | create | `PhononTheme`, `hairlineBorder()`, `AppShapes`, `Typography` |
| `K/MainActivity.kt` | create | `MainActivity` |
| `K/ui/PhononScreen.kt` | create | `PhononScreen` with three tabs |
| `K/ui/VoicesTab.kt`, `K/ui/LanguagesTab.kt`, `K/ui/AboutTab.kt` | create | tab contents |
| `K/ui/VoicePreview.kt` | create | `VoicePreview` |
| `P/src/main/AndroidManifest.xml` | edit | launcher activity, `queries` |
| `P/src/test/java/com/novelarrow/phonon/ui/VoiceFilterTest.kt` | create | filter tests |

**Edit instructions**

1. Theme: the values of BookReader copied from `B/theme/Color.kt`, `Shape.kt`, `Type.kt`, `Theme.kt` and `hairlineBorder` from `AppTokens.kt` (only what is used; a comment says the look is kept equal to BookReader's). Dark or Light follows the phone (`isSystemInDarkTheme`). Edge to edge with matching system bar icons.
2. `PhononScreen`: Material 3 `Scaffold`, top bar "Phonon Voices" (`titleLarge`, surface colour, no shadow), a `TabRow` "Voices", "Languages", "About". Above the tabs a status card only while it matters: `Preparing` "Preparing the voices. This happens once after installing." with a linear progress bar; `Failed` with the message and "Try again".
   Below it, until dismissed (stored in `PhononSettings.isGuideDismissed`), a card "Use it in BookReader": "Open Voice Engine in BookReader, tap Switch Engine and choose Phonon Voices." with buttons "Open BookReader" (launch intent of `com.novelarrow.reader`, hidden when not installed) and "Got it". Cards: `shapes.medium`, `surfaceContainer`, `hairlineBorder()`, 16 dp side margins, no shadows.
3. `VoicesTab`: a row of `FilterChip`s, horizontally scrollable: one per language that has installed voices (English, French first, then the others by name) plus "Characters"; a search field (`shapes.large`) that filters name and description; `LazyColumn` keyed by voice name with rows: radio button = default voice of the engine (`PhononSettings.defaultVoice`), name (`bodyLarge`, SemiBold), "United Kingdom · Female" and the description in `bodySmall` muted, at most two lines, and a play/stop icon button with content descriptions "Play sample of <name>" / "Stop sample".
   Caption above the list: "The marked voice is used when an app does not ask for a particular one." Pure function `filterVoices(voices, language: String?, isCharacters: Boolean, query: String)` in `VoicesTab.kt`, unit-tested in `VoiceFilterTest`. Empty result: "No voice found."
4. `VoicePreview`: holds one `TextToSpeech` bound to the app's own package, `playing: StateFlow<String?>`, `toggle(voice)`, `stop()`, `close()`; it sets the voice, speaks `SampleTexts` for its language, resets on done and error; stopped in `onStop`, closed with the ViewModel or composition.
5. `LanguagesTab`: "Included" card listing English, French, German, Spanish, Portuguese; then one row per `LanguagePacks.ALL`: display name, "<n> voices · 105 MB", and by state: "Download" button; linear progress with percent and a cancel icon button; "Remove" text button with a confirmation dialog; failure message in the error colour with "Try again". A note: "Voices work offline once downloaded."
6. `AboutTab`: version from `BuildConfig`, one paragraph "Speech is made on this phone. No text or audio leaves it.", credits: Phonon models and voices by Gradium (models CC BY-NC 4.0, voices Apache 2.0), runtime xn-ptts (MIT or Apache 2.0), Phonon for Android by Andre Louis (MIT; language packs and model packaging), Media3 and JNA (Apache 2.0), with links to `https://gradium.ai/phonon`, `https://github.com/gradium-ai/xn-ptts`, `https://github.com/OnjLouis/phononAndroid`; a "Licences" list that opens each file of `assets/licenses` in a scrollable dialog (loaded off the main thread, shown as a lazy list of lines); a button "Android speech settings" (`com.android.settings.TTS_SETTINGS`, falling back to general settings).
   Manifest: `MainActivity` exported, launcher filter, `launchMode="singleTop"`; `<queries>` with package `com.novelarrow.reader` and the TTS service intent.

**Do not touch**: `K/engine/**` and `K/service/**` except adding `isGuideDismissed` to `PhononSettings`; `android-app/app/**`.

**Verification**

```bash
cd android-app && ./gradlew :phonon:testDebugUnitTest :phonon:assembleDebug :phonon:assembleRelease
```

Pass when: exit 0.

**Line cap and boundaries**: each file under 300 lines; `ui` calls `engine` objects, never `PhononTTS`. **Rollback**: delete the new files.

## Slice 4 — BookReader installs and uses it

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `B/data/updater/PhononEngineManager.kt` | create | `EngineRelease`, `PhononEngineStatus`, `PhononEngineManager` |
| `B/ui/settings/PhononEngineCard.kt` | create | `PhononEngineCard` |
| `B/ui/settings/VoiceSelectionContent.kt` | edit | engine list refresh, card |
| `B/data/updater/AppUpdateManager.kt` | edit | `parseReleaseJson`, `downloadApk` |
| `B/data/export/AudioExportEngine.kt` | edit | `exportToMp3`, `synthesizeTextToMp3` |
| `B/playback/AudioExportJobs.kt` | edit | the call of `synthesizeTextToMp3` |
| `android-app/app/src/test/java/com/novelarrow/reader/data/updater/PhononEngineManagerTest.kt` | create | parser and status |
| `android-app/app/src/test/java/com/novelarrow/reader/data/updater/AppUpdateManagerTest.kt` | edit | engine asset is skipped |

**Edit instructions**

1. `AppUpdateManager.parseReleaseJson`: the first `.apk` asset whose name does not start with `phonon` (ignore case). `downloadApk` gets a last parameter-with-default `fileName: String = "update-latest.apk"` placed before `onProgress`, used for `targetFile`; existing calls stay valid. The file is at 494 lines and must stay at or under 500.
2. `PhononEngineManager` (object): `PACKAGE = "com.novelarrow.phonon"`, `INFO_URL = "https://github.com/faycalrafa/free-novel-reader-tts-android/releases/latest/download/phonon-engine.json"`. JSON: `{"versionName":"1.0.0","versionCode":1,"fingerprint":"…","apk":"phonon-engine.apk","size":123,"sha256":"…"}`.
   `data class EngineRelease(versionName: String, versionCode: Long, size: Long, sha256: String, downloadUrl: String)`; `parseRelease(json: String): EngineRelease?` (`downloadUrl` = the `latest/download/` address of the `apk` name; null when a field is missing or the name holds `/`).
   `sealed interface PhononEngineStatus`: `NotInstalled(release: EngineRelease?)`, `Installed(versionName)`, `UpdateAvailable(release)`, `Downloading(progress: Float)`, `ReadyToInstall(file: File)`, `Failed(message: String)`. `status: StateFlow<PhononEngineStatus>`.
   `resolve(installedCode: Long?, installedName: String?, release: EngineRelease?): PhononEngineStatus` is pure. `refresh(context)` reads the installed version off the main thread and asks the network at most once an hour unless forced; when offline an installed engine stays `Installed` and otherwise `NotInstalled(null)`. A refresh never replaces `Downloading`; `ReadyToInstall` becomes `Installed` when the installed code reached the release.
   `download(context)` in an application-wide `CoroutineScope(SupervisorJob() + Dispatchers.IO)`, one at a time, via `AppUpdateManager.downloadApk(fileName = "phonon-engine.apk")`; it checks the SHA-256, on mismatch deletes the file and gives `Failed("The download is damaged. Please try again.")`; no release: `Failed("Phonon Voices is not available right now. Check your connection and try again.")`; `cancel()`. After it, `ReadyToInstall` and the installer opens. `install(context, file)`: `openInstallPermissionSettings` when not allowed yet, else `installApk`.
3. `PhononEngineCard(activeEnginePackage: String?, onUseEngine: (String) -> Unit)`: same card style as the engine card above it, compact. Not installed: title "Phonon Voices", text "Natural voices that run on your phone, also offline. English and French included, Arabic as a download.", button "Get it (<size> MB)" (without size when unknown). Downloading: progress bar, percent, "Cancel". Ready: "Install". Failed: message and "Try again". Installed but not active: "Use Phonon Voices" and "Manage" (its launch intent). Installed and active: only "Manage voices and languages". Update: "Update to <version>" beside these. `refresh` runs on every `ON_RESUME`.
4. `VoiceSelectionContent`: `installedEngines` is read again on every `ON_RESUME` (`LifecycleEventEffect` with a counter as `remember` key), so that a newly installed engine appears; show `PhononEngineCard` below the engine card when `searchQuery.isBlank()`, with `onUseEngine = onSelectEnginePackage`. The file is at 374 lines.
5. `AudioExportEngine`: `exportToMp3` creates `TextToSpeech(context.applicationContext, listener, settings.selectedTtsEnginePackage)`; `synthesizeTextToMp3` gets a parameter `enginePackage: String? = null` after `voiceName` and uses it the same way; `AudioExportJobs` passes `selectedTtsEnginePackage` and, when none was given, `selectedVoiceName` of the current settings from the settings repository it already uses. If it has none, use `AudioPlaybackCoordinator.settingsRepository`. `null` means the phone's default engine. The file is at 484 lines and must stay at or under 500.
6. Tests: parser (good, missing field, name with a slash), `resolve` (all combinations), a release JSON whose first asset is `phonon-engine.apk` still gives `app-release.apk`, and one with only the engine APK gives an empty `downloadUrl`.

**Do not touch**: `android-app/phonon/**`, version numbers, `TtsManager.kt`, `CoordinatorVoiceEngine.kt`.

**Verification**

```bash
cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Pass when: exit 0.

**Line cap and boundaries**: `data/updater` must not import `ui`. **Rollback**: `git checkout` the edited files, delete the new ones; keep the already uncommitted changes that removed the default-voice switch.

## Slice 5 — Guarded release, version and docs

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `android-app/phonon/tools/release_plan.py` | create | `fingerprint`, `decide`, `main` |
| `.github/workflows/release.yml` | edit | version, `:app:` tasks, notes, job `phonon` |
| `android-app/app/build.gradle.kts`, `B/data/updater/AppUpdateManager.kt`, `B/ui/about/ReleaseHistory.kt` | edit | 5.2.0, `versionCode = 67`, changelog |
| `icm/_rules/11-stack-adapters.md`, `AGENTS.md`, `CONTEXT.md`, `android-app/CONTEXT.md`, `android-app/phonon/CONTEXT.md` | edit / create | module facts |
| `icm/docs/features/phonon-voices.md`, `voices-and-speech-engines.md`, `app-updates.md`, `audio-studio-export.md`, `icm/docs/features/CONTEXT.md`, `icm/docs/history.md`, `README.md` | create / edit | docs |

**Edit instructions**

1. `release_plan.py` (Python 3 standard library, `argparse`; `--repo OWNER/NAME`, `--self-test`): `fingerprint()` = SHA-256 of the lines of `git ls-tree -r HEAD android-app/phonon`, without `*.md`, `src/test/`, `src/androidTest/` and `tools/release_plan.py`;
   it reads `versionCode` and `versionName` from `android-app/phonon/build.gradle.kts`; it lists releases with `gh api repos/<repo>/releases`, takes the newest that has both `phonon-engine.json` and `phonon-engine.apk`, and reads that JSON with `gh release download --output -`.
   Pure `decide(fingerprint, version_code, previous: dict | None)` returns `{"action": "build"}` without a previous one; `{"action": "reuse", "tag": …}` with the same fingerprint; raises `ValueError("Phonon Voices changed: raise versionCode above <n> in android-app/phonon/build.gradle.kts")` when changed and not higher; otherwise build. Prints one JSON object, exit 1 with `{"error": …}`; `--self-test` checks the four cases. Writes `action`, `tag`, `fingerprint`, `version_code`, `version_name` to `$GITHUB_OUTPUT` when set.
2. `release.yml`: version 5.2.0 in all places; `assembleRelease` becomes `:app:assembleRelease`; job `build` exposes `outputs.release_tag`. New notes on top of the body: **Phonon Voices** companion app; the switch removed; Audio Studio uses the chosen engine. The line about downloads says that `phonon-engine.apk` is the optional voice app.
   New job `phonon` (`needs: build`, ubuntu-latest, timeout 60 minutes): checkout; `release_plan.py`; on `reuse` `gh release download <tag> -p 'phonon-engine.*' -D out`; on `build` JDK 17, Gradle setup, `sdkmanager "ndk;28.2.13676358"`, a cargo cache (`actions/cache@v4`, key = hash of `prepare.sh`), `tools/prepare.sh`, `./gradlew :phonon:testDebugUnitTest :phonon:assembleRelease --no-daemon`, copy to `out/phonon-engine.apk` and write `out/phonon-engine.json` with the keys of slice 4;
   finally, always, `gh release upload <release tag> out/phonon-engine.json out/phonon-engine.apk --clobber`. A comment explains why it is uploaded last and on BookReader's own release: installed versions up to 5.1.0 take the first APK of the newest release. A top-level `concurrency: { group: release, cancel-in-progress: false }`.
3. Version: `versionCode = 67`, fallback `5.2.0`, both fallbacks in `AppUpdateManager`, a `ReleaseItem` v5.2.0 dated 2026-12-23 "Phonon Voices", and the version row of `icm/_rules/11`.
4. `icm/_rules/11`: source root `android-app/phonon/`; the commands with `:app:` and `:phonon:` tasks and `tools/prepare.sh`; the engine's own version source and rule (raise its `versionCode` with every change of the module); the pinned runtime commit and model source; JNA `5.17.0`. `AGENTS.md` one folder row (stay under 60 lines); `CONTEXT.md` one module row; `android-app/phonon/CONTEXT.md` from `icm/_templates/module-CONTEXT.md` (under 80 lines).
5. Docs: `phonon-voices.md` with the same seven sections as the other feature pages: what, how (engine, model copy, packs, speed and pitch, install from BookReader, guarded release), key files, stored data, invariants (names are stored by BookReader, upload order, licences CC BY-NC: non-commercial only), tests, how to extend (new pack, new runtime version). Update the other pages where they say otherwise (updater asset choice; export uses the chosen engine), one line in `history.md`, one short README paragraph.

**Do not touch**: Kotlin sources other than those named.

**Verification**

```bash
python3 -I android-app/phonon/tools/release_plan.py --self-test
python3 -c "import yaml;d=yaml.safe_load(open('.github/workflows/release.yml'));print(list(d['jobs']))"
cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleRelease :phonon:assembleRelease
python3 -I icm/_tools/links.py
python3 -I icm/_tools/check_caps.py --skip assets --skip source
python3 -I icm/_tools/check_icm.py
```

Pass when: all exit 0; the jobs are `['build', 'phonon']`.

**Rollback**: `git checkout` the listed files.

## Final gated step (irreversible)

- [x] Commit and push to `origin/main`, which publishes v5.2.0 — explicitly requested by the user ("proceed until you push to main").

## Risks

- `phononAndroid` or `phononNVDA` could remove their release files. An unchanged engine is copied from our own last release, so only a changed one needs them.
- The Arabic pack is not quantized and is slower on weak phones.
- Real-phone speed is measured only on an emulator here.
