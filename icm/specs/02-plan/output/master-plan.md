# Master plan — reliable, faster, lighter playback and new ambient animations

- Run slug: `perf-reliability-and-ambient-animations`
- Spec: `icm/specs/01-spec/output/spec.md`
- Status: auto-approved 2026-12-22 (user: "go ahead work in a beta branch, do all you said")
- Branch: `beta`. Every slice runs on it. Slices never commit, push or switch branch; the orchestrator commits.

## Goal

Fix the resume, jump and data-loss bugs; make chapter changes near gapless; shrink the APK; ship the
Linear/Obsidian dark theme, a native code editor, a shared ambient scene engine for the card and the
reader, and a separate picker screen; bring every source file to 500 lines or fewer; document every feature.

## Inputs read

- `android-app/CONTEXT.md`, `icm/_rules/02-auto-plan.md`, `icm/_rules/07-file-size-and-boundaries.md`, `icm/_rules/11-stack-adapters.md`
- Every source file named below

## Conventions for all slices

- `P` = `android-app/app/src/main/java/com/novelarrow/reader`; `T` = `android-app/app/src/test/java/com/novelarrow/reader`.
- Gradle: `export JAVA_HOME=/home/faycal/Android/jdk`. Run only the tests a slice names while working; run the full suite once at the end.
- Log through `AppLogger`; never an empty `catch`; never disk, database or JSON work on Main; new files at most 400 lines.
- A test that asserted the old, wrong behaviour named by the slice is updated, and listed in `changes.md`. No other test is weakened or deleted.
- "Suite" = `cd android-app && ./gradlew testDebugUnitTest`, exit 0.

## Slice checklist

- [x] Slice 1 — Protect stored library and progress
- [x] Slice 2 — Make player own its position
- [x] Slice 2b — Keep chapters when titles match
- [x] Slice 3 — Preload and queue next chapter
- [x] Slice 4 — Apply Linear dark theme
- [x] Slice 5 — Replace Monaco with native editor
- [x] Slice 6 — Build ambient scenes and card
- [x] Slice 7 — Reader ambience and picker screen
- [ ] Slice 8 — Split oversized logic and tests
- [ ] Slice 9 — Split oversized screens
- [ ] Slice 10 — Shrink release, version, document features

## Slice 1 — Protect stored library and progress

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `P/data/db/NovelDao.kt`, `P/data/db/ChapterDao.kt` | edit | `insertNovel(s)`, `insertChapter(s)` |
| `P/data/repository/LibraryRoomDelegate.kt` | edit | `saveDatabase` |
| `P/data/repository/ChapterMutationHandler.kt` | edit | `updateChapterProgress`, `deleteChapter` |
| `P/data/repository/LibraryRepository.kt` | edit | `updateChapterProgress`, `scanRootDirectory` |
| `P/data/repository/ScanCommitMerger.kt` | create | `ScanCommitMerger.merge` |
| `P/data/repository/RootDirectoryScanner.kt`, `P/data/repository/LibraryRefreshScanner.kt`, `P/data/repository/WebNovelDownloadHandler.kt` | edit | commit blocks |
| `T/data/repository/ProgressSafetyTest.kt` | create | tests below |

**Edit instructions**

1. DAOs: change the four `@Insert(onConflict = REPLACE)` annotations to Room `@Upsert`, keeping function names. Reason: `REPLACE` deletes the parent row, and `ON DELETE CASCADE` then deletes all its chapters.
2. `saveDatabase`: per novel, delete removed ids with `deleteChaptersByIds` in chunks of 500 and upsert only entities that differ from the stored ones. A novel in `db.novels` with no key in `db.chapters` keeps its stored chapters; a key with an empty list clears them.
3. `updateChapterProgress`: add last parameter `chapterId: String? = null`. The target is the chapter with that id; if it is null or absent, use `chapterIndex`. Under the lock, when the cached last active id differs from `novelId` or was never loaded, call `roomDelegate.saveLastActiveNovelId(novelId)`. Pass the resolved index onwards.  `deleteChapter`: keep `currentChapterId` when it still exists, and derive the index from it; if the deleted chapter was current, use the one now at its index.
4. `ScanCommitMerger.merge(scanned: Novel, scannedChapters, snapshotLastUpdated: Long?, fresh: Novel?, freshChapters): Pair<Novel, List<Chapter>>`. No `fresh`: return scanned. Always keep `isArchived`, `webUrl`, `lastUpdated` and `isWebNovel` from fresh. If `fresh.lastUpdated > snapshotLastUpdated`, progress was made during the scan: take `lastReadParagraphIndex`, `lastScrollOffset`, `isCompleted` and the current chapter from fresh, matching by id. Always recompute `currentChapterIndex` from `currentChapterId` in the merged list and `completedCount`. If the current chapter vanished, use its old index clamped to the list.
5. Use the merger inside the locked commit of all three scanners, reading fresh data from the caches or Room. `RootDirectoryScanner.scanRootDirectoryWithDelta` gets `activateFirst: Boolean = false`; only `scanRootDirectoryInternal` (explicit import) passes true. When false, keep the stored active id, and set the first novel only if none is stored. `LibraryRefreshScanner` final save merges into the library as it is at commit time, not `reloadedDb`.
6. `WebNovelDownloadHandler.addDownloadedChapter` and `commitBatch`: `lastActiveNovelId = currentDb.lastActiveNovelId ?: updatedNovel.id`; resolve `currentChapterIndex` from the existing `currentChapterId`.

**Tests** (`ProgressSafetyTest`, Robolectric sdk 34; simulate a restart with `LibraryRepository.clearCacheForTesting()`): last read novel survives restart; refresh with a changed other folder keeps the active novel; download keeps it; progress made in the `onProgress` callback of a scan is kept; deleting 1 of 20 chapters leaves 19 after restart; renaming a novel keeps its chapters after restart.

**Do not touch**: `playback/`, `ui/`, the Room schema version.

**Verification**: Suite. Pass when exit 0.

**Caps**: `WebNovelDownloadHandler.kt`, `ChapterMutationHandler.kt`, `RootDirectoryScanner.kt` stay at most 500. **Sync**: none until slice 10. **Rollback**: `git checkout -- android-app`.

## Slice 2 — Make player own its position

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `P/playback/CoordinatorPlaybackNavigator.kt` | edit | whole class |
| `P/playback/ChapterTransitionController.kt` | create | `ChapterTransitionController` |
| `P/playback/CoordinatorSessionRestorer.kt` | edit | both functions |
| `P/playback/AudioPlaybackCoordinator.kt` | edit | `updateMetadata`, `play`, `pause`, `stop`, `nextChapter`, `previousChapter` |
| `P/ui/reader/delegate/ReaderContentLoader.kt`, `P/ui/reader/delegate/ReaderPlaybackDelegate.kt`, `P/ui/reader/ReaderViewModel.kt` | edit | named below |
| `T/playback/PlaybackPositionTest.kt` | create | tests below |
| `P/data/repository/WebNovelDownloadHandler.kt`, `T/data/repository/ProgressSafetyTest.kt` | edit | instruction 7 (found in slice 1) |

**Edit instructions**

1. `ChapterTransitionController` owns one `Job` and `pendingTargetChapterId`. `request(direction)` resolves from `pendingTargetChapterId ?: currentChapterId`, cancels the running job, loads the target and commits on Main only if it is still the latest request. Two quick "next" calls advance exactly two chapters. Move the load/commit code of `advanceToNextChapter` and `advanceToPreviousChapter` here.
2. Resolve position by id in the current chapter list. If the playing chapter was removed, "next" is the chapter now at its old index and "previous" is old index minus 1.
3. `cancel()` is called by `playReaderChapter`, `playBrowserParagraphs`, `restoreLastHearingSession`, `playNovelChapterById`, audio file start, `pause` and `stop`. After a pause that interrupted a transition, keep the target so the next `play()` continues with it; every other entry point clears it.
4. Delete `updateMetadata`. Add `AudioPlaybackCoordinator.onReaderChapterOpened(novelId, novelTitle, chapterId, chapterTitle, chapterIndex, totalChapters, paragraphs, paragraphIndex)`: ignored while playing, during a transition, or when the source is `BROWSER` or `AUDIO_FILE`; otherwise it loads that chapter as the paused session, so headset play continues what is on screen. It never changes `isPlaying`.
5. Session restore: use `ChapterParser.parseWithSettings` plus `mergeShortParagraphs(minWordThreshold = 10)`, and find the chapter by `currentChapterId` before `currentChapterIndex`. All progress saves pass `chapterId`.
6. Reader UI: `loadChapterContent` skips `updateChapterProgress` whenever this novel is playing. `ReaderViewModel.observePlaybackService` loads a changed chapter in a separate job that cancels the previous one, so collection never blocks. `ReaderPlaybackDelegate.nextChapter/previousChapter`: when the player is playing this novel, only call the coordinator; otherwise save, then `selectChapter`. Remove their early `syncActiveProgress` calls. When another novel is playing, `isPlaying` in the reader state is false for the opened novel, so its play button starts it.
7. `WebNovelDownloadHandler.addDownloadedChapter` and `commitBatch`: when the title matches an existing novel with another id, use that novel's id for every chapter's `novelId` and new chapter ids, instead of `web_novel_<title>`, which breaks the foreign key and silently fails the save. First add a test that fails: import a folder novel, download a chapter with the same title, restart, and expect old and new chapters stored under the folder novel's id.

**Tests** (`PlaybackPositionTest`): opening B while A plays at 30, then next → A chapter 31 with title A, and A's stored progress unchanged by B; chapters added before the current one → next is still the following chapter; current chapter removed → nearest following; pause during a change stays paused, and play continues with the target; two quick nexts advance two; restored paragraph text equals the saved paragraph text; opening a chapter while paused makes `play()` use it.

**Do not touch**: the rest of `data/`, `CoordinatorSpeechQueue.kt`, `TtsManager.kt`.

**Verification**: Suite. **Caps**: navigator at most 480. **Rollback**: `git checkout -- android-app`.

## Slice 2b — Keep chapters when titles match

Added 2026-12-22 after slice 2 found it; covers spec requirement 6.

**Files and symbols**: `P/data/repository/WebNovelDownloadHandler.kt` (`scanDownloadedWebNovelsWithDelta`, `addDownloadedChapter`, `commitBatch`), `P/data/repository/RootDirectoryScanner.kt` (chapter list of an existing novel), `P/data/repository/StoredChapterMerger.kt` (create), `T/data/repository/SharedTitleNovelTest.kt` (create).

**Edit instructions**

1. First write failing tests: (a) folder novel with 5 chapters outside the download root, download chapter 6 under the same title, clear caches, run `scanDownloadedWebNovels` → 6 chapters stored, same novel id, progress and current chapter kept; (b) then `refreshAllLinkedFolders` → still 6; (c) both repeated with `forceFullRescan = true`; (d) a chapter file deleted from its own scanned folder is still removed from the library.
2. `StoredChapterMerger.merge(scanned, stored, scannedRoots: List<String>)`: keep each stored chapter that is not in the scanned list and whose file lies outside every scanned root (`content://` counts as outside a local root). Drop stored chapters inside a scanned root that no longer exist on disk. Never list the same file or the same title twice: the scanned one wins and keeps the stored id and progress. Sort by `NaturalOrderComparator` on title and reindex.
3. Use it in both scanners and in `commitBatch` in place of its own rule from slice 2.
4. The download functions and the web scan never change `rootTreeUri`, `subfolderPath`, `folderDocId`, `isLooseRootFiles` or `isWebNovel` of an existing novel whose files are outside the download root. The folder scanner keeps skipping unchanged folders; a signature written by one scanner must not make the other rebuild the novel on every start.

**Do not touch**: `playback/`, `ui/`, the Room schema.

**Verification**: Suite. **Caps**: both scanners at most 500. **Rollback**: `git checkout -- android-app`.

## Slice 3 — Preload and queue next chapter

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `P/playback/ChapterPreloader.kt` | create | `ChapterPreloader`, `ParsedChapter`, `ParseKey` |
| `P/playback/CoordinatorSpeechQueue.kt`, `P/playback/TtsManager.kt` | edit | epochs, voice cache |
| `P/playback/VoiceCatalog.kt` | create | cached voice list and lookup, moved from `TtsManager` |
| `P/playback/CoordinatorPlaybackNavigator.kt`, `P/playback/ChapterTransitionController.kt`, `P/playback/CoordinatorSessionRestorer.kt`, `P/playback/AudioPlaybackCoordinator.kt`, `P/playback/CoordinatorVoiceEngine.kt` | edit | use preloader, persist once |
| `P/data/repository/SettingsRepository.kt` | edit | `setTtsSettings` |
| `P/data/repository/BackgroundPersistenceQueue.kt`, `P/data/repository/ChapterMutationHandler.kt`, `P/MainActivity.kt` | edit | write interval, flush |
| `P/ui/reader/delegate/ReaderContentLoader.kt`, `P/ui/reader/delegate/ReaderChapterOperationsDelegate.kt` | edit | use shared parse |
| `T/playback/ChapterPreloadAndQueueTest.kt` | create | tests below |

**Edit instructions**

1. `ChapterPreloader`: holds at most 3 `Deferred<ParsedChapter>` keyed by chapter id, `fileUri` and `ParseKey` (every `ReaderSettings` field that affects parsing). `ParsedChapter(chapterId, paragraphs, ruleImpacts)` comes from `parseWithDiagnostics` with all settings, then `mergeShortParagraphs(10)`, on `Dispatchers.Default` after an IO read. `getOrLoad` joins a running load; failures are logged, not cached. `invalidate(chapterId)` runs after a chapter is saved in the editor. Player, restorer and reader screen all use it, so a chapter is parsed once.
2. Start preloading the following chapter from every `playReaderChapter` and prepared-chapter commit.
3. Utterance ids become `para_{index}_{epoch}` and `chunk_{index}_{i}_{n}_{epoch}`; callbacks pass `(index, epoch)`. `CoordinatorSpeechQueue` ignores callbacks from any epoch other than the current or prepared one. Every flush (`speakCurrentParagraph`, pause, seek, speed or voice change) starts a new epoch and drops the prepared chapter.
4. Gapless change: when the last readable paragraph of a `READER` chapter starts, auto-next is on and the preloaded next chapter has readable text, enqueue its first readable paragraph with `QUEUE_ADD` and the next epoch, and remember it as prepared. When the last paragraph ends with a prepared chapter, save completion, play the chapter cue, and do not call the advance path. On the prepared epoch's first `onStart`, commit the chapter on Main without `stop()` or `speak()`, then queue its lookahead. Before committing, check that it is still the chapter following the current one and its `ParseKey` is unchanged; otherwise stop and use the normal advance. If preloading ends after the last paragraph has started, prepare it then. Without a prepared chapter, use the normal advance. The watchdog must not restart the old paragraph while a transition or prepared start is pending for less than 6 s.
5. Voices: load the voice list once per engine initialisation; `setVoiceByName` returns at once when that voice is applied; `speak` skips language detection calls to the engine when a custom voice is active.
6. `CoordinatorVoiceEngine.updateTtsSettings` calls the new `SettingsRepository.setTtsSettings(rate, pitch, voiceName)`, which writes once and only when a value differs. Progress: no eager `buildFolderProgress` in `updateChapterProgress`; the queue builds it when writing. `PROGRESS_DEBOUNCE_MS = 15_000`. Add `requestFlush()` and call it on pause, stop, chapter change and `MainActivity` `ON_STOP`. Recount completed chapters only when a chapter's completed state changes. Log `Chapter gap: N ms (prepared=true|false)` from the last paragraph's `onDone` to the next chapter's first `onStart`.

**Tests**: first chapter start preloads the next; prepared chapter commits with no `stop`; stale epoch callbacks do nothing; seek and speed change drop the prepared chapter; filter change after preparing falls back to normal advance; last chapter ends with pause; `updateTtsSettings` with equal values writes nothing; editing a chapter invalidates it; flush writes `.progress.json` at once.

**Do not touch**: scanners, themes, card rendering.

**Verification**: Suite. **Caps**: `TtsManager.kt` at most 500 after moving voice code; `AudioPlaybackCoordinator.kt` at most 500. **Rollback**: `git checkout -- android-app`.

## Slice 4 — Apply Linear dark theme

**Files and symbols**: `P/data/model/Models.kt` (`ThemeMode`, default theme), `P/theme/Color.kt`, `P/theme/Theme.kt`, `P/theme/Type.kt`, `P/theme/Shape.kt` (create), `P/theme/AppTokens.kt` (create: `AppTokens`, `LocalAppTokens`), theme choosers in `P/ui/settings/GlobalSettingsScreen.kt` and `P/ui/reader/components/ReaderDialogs.kt`, `P/ui/reader/ReaderContentView.kt`, every `P/ui/**`, `P/MainActivity.kt`, `P/UpdateDialogs.kt`, `P/GlobalAppDialogs.kt` file with a hard-coded colour, gradient, elevation or emoji icon, `T/data/model/ThemeModeMigrationTest.kt` (create), `T/playback/HardwareButtonCoordinatorTest.kt` only if it fails.

**Edit instructions**

1. `@Serializable enum class ThemeMode { @JsonNames("SEPIA") DARK, LIGHT }`; default `DARK`. Every `Json` used for settings and backups must accept the old name. Test: settings JSON with `"SEPIA"` and other custom values loads as `DARK` with those values kept, through `SettingsRepository` and through backup restore.
2. Dark scheme from spec requirement 29. `primary = #F4F4F5`, `onPrimary = #111113`, `background = #111113`, `surface = #171719`, `surfaceContainer*` from `#1B1B1E` to `#1E1E21`, `surfaceVariant = #1E1E21`, `secondaryContainer` and `primaryContainer = #262629`, text `#E4E4E7`, `onSurfaceVariant = #8E8E93`, `outline` white 14 %, `outlineVariant` white 8 %, `error = #F87171`. `surfaceTint` transparent. Fill every role, so no default Material purple shows. Light is the same monochrome structure: canvas `#FAFAFA`, surfaces white, primary `#18181B` with a white icon, borders black 8 %.
3. `AppTokens` per theme: `hairline`, `panelDivider`, `codeBackground`, `codeText`, `success`, `successMuted`, `warning`, `danger`, `readerHighlight` (white 7 % dark, black 5 % light), `readerHighlightBar`. Shapes: 8 dp buttons, chips and list pills; 12 dp cards and dialogs; 18 dp input bars. Typography: system sans with weights 400/500/600, tighter titles; a mono style for code.
4. Replace all hard-coded colours, gradients (including `TtsDock`), glow and shadow elevations with scheme roles or tokens. Cards and dialogs get a 1 dp hairline border and zero elevation. The chapter "current" marker and status dots use tokens. Section labels use muted text, not the primary colour. Terminal-like panels use canvas and code tokens. Never white text on `primary`: use `onPrimary`.
5. Replace emoji used as icons in the interface with line icons (`Icons.Outlined`). Remove the Sepia option from both choosers, and give the reader dialog and the settings screen the same two-option segmented control.
6. System bars follow the theme: light icons on dark, dark icons on light. The reading column gets 20 dp side padding and a maximum width of 720 dp.

**Do not touch**: `ui/common/Monaco*` (removed next), `playback/AutoParagraph*`, notification colours, launcher icon.

**Verification**: Suite; `./gradlew assembleDebug`; `grep -rn "SEPIA\|Sepia" P` finds only the `JsonNames` line and the changelog; `grep -rn "Brush\." P/ui` finds nothing. **Rollback**: `git checkout -- android-app`.

## Slice 5 — Replace Monaco with native editor

**Files and symbols**: delete `P/ui/common/Monaco*.kt` (4 files) and `android-app/app/src/main/assets/monaco/`; create `P/ui/common/code/CodeEditorDialog.kt`, `CodeEditorState.kt`, `CodeFormatter.kt`, `CodeHighlighter.kt`, `CodeToolbar.kt`, `CodeSearchPanel.kt`; edit callers `P/ui/browser/BrowserDialogs.kt`, `P/ui/reader/ReaderDialogs.kt`, comments in `P/ui/reader/components/ReaderTopBar.kt`, `android-app/app/src/main/res/raw/api_docs.md`; create `T/ui/common/code/CodeFormatterTest.kt` and `CodeEditorStateTest.kt`.

**Edit instructions**

1. `CodeEditorDialog(title, initialContent, language, onDismiss, onSave: ((String) -> Unit)?)`: full-screen, theme tokens, monospace 13 sp. Read-only when `onSave` is null.
2. `CodeFormatter.format(text, language)`: HTML with Jsoup `indentAmount(2)` pretty print, JSON with 2-space indentation, anything else unchanged; on any parse failure return the input and log. Userscripts are never reformatted automatically.
3. `CodeHighlighter.highlight(text, language, colors): AnnotatedString`: small hand-written scanner for HTML tags, attributes, strings, comments; JavaScript keywords, strings, numbers, comments; JSON keys and values; Markdown headings. Muted colours: `codeText` for tags and keywords, `successMuted` for strings, muted grey for comments. It must be linear in input length.
4. Large text: a page source can be over 1 MB. Read-only and not-yet-editing views use a `LazyColumn` of lines with a line-number gutter and highlight visible lines only. Tapping "Edit" opens a `BasicTextField(TextFieldState)`; above 200,000 characters it is plain text without colouring. Formatting runs off Main with a progress indicator.
5. Keep features: search with match count, next, previous and match case; replace and replace all; copy all, cut, paste, select all; word wrap; save; rename for `javascript` (rewrites or inserts `// @name`). Leaving with unsaved changes asks for confirmation.
6. Update `api_docs.md` where it names Monaco.

**Tests**: HTML and JSON formatting, malformed input returned unchanged, search counts and wrap-around, replace all, rename with and without `@name`, highlighting 1 MB in under 2 s.

**Do not touch**: `SettingsRepository`, `playback/`, `ChangelogScreen` history entries.

**Verification**: Suite; `grep -rniq monaco P` finds only `ChangelogScreen.kt`; `test ! -e android-app/app/src/main/assets/monaco`. **Rollback**: `git checkout -- android-app`.

## Slice 6 — Build ambient scenes and card

**Files and symbols**: create package `P/ambient/`: `AmbientScene.kt` (`AmbientScene`, `AmbientStyle`, `AmbientScenes.of(theme)`), `AmbientMath.kt`, `GlowSprites.kt`, `RainThunderScene.kt`, `SnowfallScene.kt`, `FirefliesScene.kt`, `StarlightScene.kt`, `EmbersScene.kt`; create `P/playback/CardAnimationController.kt`; edit `P/playback/AutoParagraphArtworkRenderer.kt`, `P/playback/ServicePlaybackStateCoordinator.kt`; replace `P/playback/AutoParagraphAnimationOverlay.kt` with `P/playback/MediaCardPalettes.kt`; edit `T/playback/AutoParagraphArtworkRendererTest.kt`; create `T/ambient/AmbientSceneTest.kt`.

**Edit instructions**

1. `interface AmbientScene { fun drawBackground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle); fun drawForeground(...same...) }` using `android.graphics.Canvas`. A scene is a pure function of `t` seconds: no state between frames, so the card, the reader and previews share it. `AmbientStyle(isDark, density, intensity, motionScale, unit)`; `unit` is pixels per dp. No object allocation per frame: particle tables, paints, paths and shaders are created once or cached per size. `ambient/` imports only `data.model`, never `playback` or `ui`.
2. Quality rules: at least three depth layers with different size, speed and opacity; positions wrap off-screen so nothing pops; opacity eases in and out; motion uses sums of sines or value noise, never straight uniform movement; soft particles come from cached radial-gradient alpha sprites tinted by paint; muted colours, no neon.
3. Scenes: Rain — three streak layers with gradient tails and slight wind change, low mist bands, a branching bolt generated per strike from a seed, double-pulse flash with exponential decay, strikes 7-13 s apart, no more than 2 pulses per second. Snow — far dots, mid flakes, blurred near flakes, slow gusts. Fireflies — wandering paths, breathing glow with individual on/off rhythm, dark grass silhouettes swaying at the bottom. Starlight — two drifting nebula sprites, three star layers with independent twinkle, a shooting star with a fading tail every 6-11 s. Embers — curved rising sparks fading from yellow to orange to dark red, a flickering base glow, faint smoke.
4. `MediaCardPalettes.paletteFor(theme)` returns `MediaCardPalette` with base `#111113` and card `#1B1B1E` lightly tinted per theme; text contrast at least 4.5:1. Card layout, text and sizes stay as they are; the current-paragraph box uses a 1.5 px border.
5. `renderAnimatedFrame(input, timeSec)`: background scene, text layer, foreground scene with `density 0.8, motionScale 0.35`. Reuse two alternating frame bitmaps only if the previous one is no longer referenced by a posted notification; otherwise allocate.
6. `CardAnimationController` (moved out of `ServicePlaybackStateCoordinator`): elapsed-time clock kept across paragraphs so motion never restarts; 250 ms target interval measured from frame start; skips a frame when rendering is late. It runs only while playing, theme is not `NONE`, the screen is interactive and battery saver is off, and listens for screen on/off and power-save changes. It unregisters on release.

**Tests**: every scene draws at 512x512, 1080x2340 and 0 size without error; drawing twice at the same `t` is pixel-identical; `t` and `t + 0.25` differ; bitmaps are not blank; `NONE` draws nothing; controller stops on screen off and power save and resumes. Write one PNG per theme to `android-app/app/build/ambient-preview/` with Robolectric `@GraphicsMode(NATIVE)`.

**Do not touch**: `AutoForwardingPlayer.kt`, notification actions, Android Auto timeline.

**Verification**: Suite. Pass when exit 0 and 5 PNG files exist. **Caps**: each scene at most 250. **Rollback**: `git checkout -- android-app`.

## Slice 7 — Reader ambience and picker screen

**Files and symbols**: `P/data/model/Models.kt` (`ReaderSettings.readerAmbientEnabled: Boolean = true`; remove `emoji` from `MediaCardAnimationTheme`), `P/data/repository/SettingsRepository.kt` and `P/ui/reader/delegate/ReaderSettingsDelegate.kt` and `P/ui/reader/ReaderViewModel.kt` (`setReaderAmbientEnabled` / `updateReaderAmbientEnabled`), create `P/ui/ambient/AmbientBackground.kt`, `P/ui/ambient/AmbientMotionPolicy.kt`, create `P/ui/settings/AmbientAnimationScreen.kt`, delete `P/ui/settings/MediaCardAnimationPickerCard.kt`, edit `P/ui/settings/GlobalSettingsScreen.kt`, `P/AppScreen.kt` (`SETTINGS_AMBIENT_ANIMATION`), `P/AppNavHost.kt`, `P/MainActivity.kt` (back handling), `P/ui/reader/ReaderScreen.kt`, `P/ui/reader/ReaderContentView.kt`, `T/ui/settings/AmbientAnimationSettingsTest.kt` (create).

**Edit instructions**

1. `AmbientBackground(theme, active, isDark, modifier)`: a `Canvas` that draws the scene through `drawIntoCanvas { it.nativeCanvas }`. Time comes from `withFrameNanos` and is read only in the draw phase, so no recomposition happens per frame. It fades in over 900 ms and out over 700 ms; at zero opacity the frame loop ends and nothing is drawn. It stops when the lifecycle is below `RESUMED`.
2. `rememberAmbientMotionAllowed()`: false when `Settings.Global.ANIMATOR_DURATION_SCALE` is 0 or battery saver is on, updated live. When false and active, draw one still frame.
3. Reader: place it behind `ReaderContentView` when `readerAmbientEnabled`, the theme is not `NONE` and the opened novel is playing. Particles behind text use lower intensity than the card, and in Light they use darker, low-opacity tints. Text keeps at least 4.5:1.
   In the reader, lightning is at most 45 % as strong as on the card, so it glows behind the text instead of crossing it brightly; pass this through `AmbientStyle.intensity`, and edit `P/ambient/RainThunderScene.kt` only if it ignores that value for the bolt. Keep one scene instance per view and build it off Main.
4. Current paragraph: ease the highlight colour over 350 ms and animate the marker bar's height and opacity, with no layout jump: reserve its width on every row. Replace the fixed 140 dp spacer only if the dock covers text.
5. `AmbientAnimationScreen`: top bar with back; large live preview shaped like the media card with sample text; `LazyVerticalGrid` with adaptive 150 dp tiles showing live scenes, theme name, and a selected state (1.5 dp `primary` border and check icon); the off option is a still tile named "Static (Off)"; a "Show in reader" switch with a one-line description. Tiles have `Role.RadioButton` and `selected` semantics. Selecting applies at once.
6. Settings menu: one navigation row "Ambient animation" with the current theme name as subtitle. Back from the new screen returns to where it was opened from.
7. Found in slice 4: in `android-app/app/src/main/res/values/themes.xml` set the window background, status bar and navigation bar to `#111113` through `res/values/colors.xml`, so a cold start does not flash white. Keep the theme name and parent compatible with `ComponentActivity`.

**Tests**: settings JSON without the new field loads it as true; toggling persists; back target is registered; every theme has a non-blank label without emoji.

**Do not touch**: `playback/`, `ambient/` scene code except a defect that blocks this slice.

**Verification**: Suite; `./gradlew assembleDebug`. **Rollback**: `git checkout -- android-app`.

## Slice 8 — Split oversized logic and tests

**Files and symbols**: `P/data/export/AudioExportEngine.kt`, `P/playback/AudioExportService.kt`, `P/playback/TtsManager.kt` if still over, `P/browser/engine/WebScriptInjector.kt` and `P/data/userscript/DefaultUserscriptTemplates.kt` (add `// cap-exception: embedded userscript source` on line 1), `T/data/browser/Milestone4Challenger1Test.kt`, `T/data/parser/ChapterParserTest.kt`, plus any non-UI file `check_caps.py` lists. New files sit beside the original.

**Edit instructions**

1. Move code by responsibility without changing behaviour or public signatures: export engine → WAV encoding, MP3 encoding, speech synthesis, orchestration; export service → notifications, job handling, service. Callers keep compiling without edits.
2. Split tests by topic, moving test methods unchanged. The total number of tests must not drop.
3. Found in slice 2b: in `P/data/repository/LibraryRefreshScanner.kt`, the per-novel path rebuilds chapters from one folder. Pass its result through `StoredChapterMerger.merge` with that folder as the scanned root, so chapters stored elsewhere keep their place and progress. Add a test to `T/data/repository/SharedTitleNovelTest.kt` that fails first.
4. Found in slice 3: in `P/playback/CoordinatorSpeechQueue.kt` `speakCurrentParagraph`, a chapter with no paragraphs returns silently and stays "playing". With auto-next on, advance to the next chapter; after 5 empty chapters in a row, or with auto-next off, pause and show the toast "This chapter has no readable text". Add tests to `T/playback/ChapterPreloadAndQueueTest.kt` that fail first.
5. Found in slice 5: `P/ui/reader/delegate/ReaderChapterOperationsDelegate.kt` saves the raw editor's text to whatever chapter is current. Remember the chapter that was opened (`ReaderUiState.rawEditorChapter`), always save to that one, reload the screen only if it is still shown, and remove the refusal added in slice 5 in `P/ui/reader/ReaderDialogs.kt`. Test: open the editor on chapter 1, let playback move to chapter 2, save → chapter 1's file has the text and chapter 2's file is unchanged. This is the only `ui/` change allowed in this slice.

**Do not touch**: `ui/`.

**Verification**: Suite with the same or a higher test count; `python3 -I icm/_tools/check_caps.py --skip assets --skip source` lists only `ui/` files. **Rollback**: `git checkout -- android-app`.

## Slice 9 — Split oversized screens

**Files and symbols**: every `P/ui/**` file over 500 lines from `check_caps.py`: `about/AboutScreen.kt`, `archive/ArchiveScreen.kt`, `browser/BrowserClickablesScreen.kt`, `onboarding/OnboardingSlideshow.kt`, `reader/components/ReaderDialogs.kt`, `settings/BrowserNextSelectorScreen.kt`, `settings/ContentSelectorScreen.kt`, `settings/HeaderFooterSkipsScreen.kt`, `settings/SkipWordsScreen.kt`. New files sit beside the original.

**Edit instructions**

1. Move dialogs, list rows and sections into `internal` composables in sibling files named for their content, for example `SkipWordDialog.kt`. No behaviour, text or layout change. Each file ends at 400 lines or fewer.

**Do not touch**: non-UI code.

**Verification**: Suite; `./gradlew assembleDebug`; `check_caps.py --skip assets --skip source` reports 0 violations. **Rollback**: `git checkout -- android-app`.

## Slice 10 — Shrink release, version, document features

**Files and symbols**: `android-app/app/build.gradle.kts`, `android-app/app/proguard-rules.pro` (create), `.github/workflows/release.yml`, `P/data/updater/AppUpdateManager.kt`, `T/data/updater/AppUpdateManagerTest.kt`, `P/ui/about/ChangelogScreen.kt`, `android-app/CONTEXT.md`, `icm/docs/CONTEXT.md`, `icm/docs/features/*.md` (create), `icm/docs/architecture/android-guidelines.md`, `icm/_rules/11-stack-adapters.md`, `icm/docs/history.md`.

**Edit instructions**

1. Release: `isMinifyEnabled = true`, `isShrinkResources = true`. Rules: `-dontwarn javax.sound.**`, `-dontwarn java.awt.**`, keep `@android.webkit.JavascriptInterface` members, keep line numbers for crash logs, keep any class found through resources, reflection or service loading in `P`, Jump3r or Jsoup. Add a rule only with a one-line reason. Resources looked up by name go in `res/raw/keep.xml`.
2. Version `5.0.0-beta.1`, `versionCode = 63`, in the three sources of `icm/_rules/11-stack-adapters.md`. Test: with `5.0.0-beta.1` installed, `v4.9.0` is not offered, and `v5.0.0` and `v5.0.0-beta.2` are.
3. Release notes in `ChangelogScreen` and `release.yml` in plain words.
4. `icm/docs/features/CONTEXT.md` indexes one page per feature: `library-and-progress`, `chapter-parsing-and-filters`, `playback-engine`, `gapless-chapters`, `reader-view`, `ambient-animations`, `media-card-and-notification`, `android-auto`, `quick-toolbar-tile-and-hardware-buttons`, `voices-and-speech-engines`, `sleep-timer-and-sound-cues`, `browser-and-reader-mode`, `userscripts`, `web-novel-downloads`, `code-editor`, `audio-studio-export`, `settings-and-themes`, `backup-and-restore`, `app-updates`, `logging-and-diagnostics`, `onboarding-and-sharing`. Each has: What it does; How it works; Key files (real paths, checked to exist); Settings and stored data; Invariants; Tests; How to extend. 40-120 lines each, written from the code, not from this plan.
5. Update the other docs to match: remove Monaco and Sepia facts, the 16 legacy files note, add the `ambient` layer, `CONTEXT.md` under 80 lines.

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest assembleRelease
python3 -I icm/_tools/links.py
python3 -I icm/_tools/check_caps.py --skip assets --skip source
python3 -I icm/_tools/check_icm.py
```

Pass when all exit 0 and `app-release.apk` is at most 6 MB. **Rollback**: `git checkout -- .`

## Final gated step (irreversible — fresh explicit approval required)

- [ ] Merge to `main` and push (publishes a public release). Not part of this run.
- Approved in the request: install the beta on the connected Pixel 5, keeping app data.

## Risks

- The speech engine may report callbacks out of order; epochs and the watchdog cover it. Real gaps are only measurable on the phone.
- Shrinking can break code reached by reflection; every feature is checked on the shrunk build.
- The phone cannot go back to 4.9.0 without uninstalling, which clears app data. App data is backed up first where Android allows.
