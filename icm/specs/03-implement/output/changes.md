# Changes

## Slice 1 — Protect stored library and progress

- Files changed (`data/db/`): `NovelDao.kt`, `ChapterDao.kt`.
- Files changed (`data/repository/`): `LibraryRoomDelegate.kt`, `ChapterMutationHandler.kt`, `LibraryRepository.kt`, `RootDirectoryScanner.kt`, `LibraryRefreshScanner.kt`, `WebNovelDownloadHandler.kt`; created `ScanCommitMerger.kt`.
- Tests added: `ProgressSafetyTest.kt` (7 tests: the six in the plan, plus progress by chapter id). No existing test changed.
- Deviations: none.
- Found, not fixed (outside the slice): `WebNovelDownloadHandler` gives chapters `novelId = web_novel_<title>` even when the title matches an existing novel with another id. The foreign key then has no parent, so by code reading the save fails and is only logged.

## Slice 2 — Make player own its position

- Files changed (`playback/`): `CoordinatorPlaybackNavigator.kt`, `CoordinatorSessionRestorer.kt`, `AudioPlaybackCoordinator.kt`; created `ChapterTransitionController.kt`.
- Files changed (`ui/reader/`): `ReaderViewModel.kt`, `delegate/ReaderContentLoader.kt`, `delegate/ReaderPlaybackDelegate.kt`.
- Files changed (`data/repository/`): `WebNovelDownloadHandler.kt`.
- Tests added: `PlaybackPositionTest.kt` (11 tests: the seven in the plan, plus end of novel, reader play button after an interrupted change, forgotten target, browser session kept); one test in `ProgressSafetyTest.kt`, seen failing before the fix. No existing test changed.
- Deviations (additions inside the listed files):
  - A session load (restore, play by id) is dropped when a newer session started, and does not start playing after a pause.
  - `play()` after `stop()` restores the last session instead of speaking leftover text with source `NONE`, which saved no progress.
  - `hasInterruptedChapterChange` lets the reader's own play button continue with the interrupted target.
  - A chapter load replaced by a newer one no longer shows its text, and a paused player no longer pulls the reader back to its chapter.
  - `commitBatch` keeps chapters stored outside the download folder; otherwise it would delete the folder novel's old chapters.
- Found, not fixed (outside the slice), by code reading: `scanDownloadedWebNovelsWithDelta` matches a folder novel by title and rebuilds its chapter list from the download folder only, so the next scan can drop the old chapters that instruction 7 now keeps. Both download functions also overwrite the folder novel's `rootTreeUri`.
- `ReaderPlaybackDelegate.syncActiveProgress` is now unused; it stays because unlisted tests pass it.

## Slice 2b — Keep chapters when titles match

- Files changed (`data/repository/`): `WebNovelDownloadHandler.kt`, `RootDirectoryScanner.kt`; created `StoredChapterMerger.kt` (also holds `ScanSignatures`: `dirSignature` keeps one part per scanner, no schema change).
- Tests added: `SharedTitleNovelTest.kt` (9 tests; the scan, commit and same-title cases were seen failing before the change). No existing test changed.
- Deviations (additions inside the listed files):
  - A download no longer removes another same-title novel whose files are outside the download root.
  - With several same-title novels, downloads and the web scan use the `web_novel_` one, else the one that already has files of that download folder. Before, the first in the list won, so the target could change after reading.
  - `commitBatch` lists the download folder recursively, as the web scan does; otherwise the merge would drop chapters in its subfolders.
- Found, not fixed (outside the slice), by code reading: `LibraryRefreshScanner`'s per-novel path still rebuilds from one folder. It runs on the first refresh of an old library entry with a `content://` root, whose downloaded chapters then leave the list until the next web scan and may lose their progress.

## Slice 3 — Preload and queue next chapter

- Files changed (`playback/`): `CoordinatorSpeechQueue.kt`, `TtsManager.kt`, `CoordinatorPlaybackNavigator.kt`, `ChapterTransitionController.kt`, `CoordinatorSessionRestorer.kt`, `AudioPlaybackCoordinator.kt`, `CoordinatorVoiceEngine.kt`; created `ChapterPreloader.kt`, `VoiceCatalog.kt`.
- Files changed (others): `data/repository/SettingsRepository.kt`, `BackgroundPersistenceQueue.kt`, `ChapterMutationHandler.kt`, `MainActivity.kt`, `ui/reader/delegate/ReaderContentLoader.kt`, `ReaderChapterOperationsDelegate.kt`.
- Tests added: `ChapterPreloadAndQueueTest.kt` (13 tests: the nine in the plan, plus chapter loaded during the last paragraph, reordered chapters, watchdog, voice calls).
- Tests updated:
  - `Milestone2Challenger1Test.kt`: new utterance id format and callback parameters; the old bare-number ids are no longer accepted.
  - `ReaderPlaybackAndTtsToggleTest.kt`: new `CoordinatorSpeechQueue` parameters.
  - `PlaybackPositionTest.kt`: `setUp` now waits for the save that `stop()` starts. That late save could empty the library cache the test had just filled. The race exists without this slice (shown on a copy of the previous commit with a slowed database read), but the suite hit it twice after it.
- Deviations (additions inside the listed files):
  - Preloading starts whenever a reader chapter starts to speak, so also after a resume or a restored session.
  - The preloader also compares file time and size, so a chapter that is downloaded again is not shown from the cache. Empty results are not kept.
  - A speed or voice change made in settings while playing restarts the current paragraph; before, it applied from a later paragraph.
  - Speech callbacks now run on Main, in order. Folder progress is written one at a time, so an older state cannot replace a newer one.
- Found, not fixed (outside the slice), by code reading: a chapter with no text at all stays "playing" in silence on a normal advance, as before.
- Not checked on a device: the real gap between chapters. Look for `Chapter gap:` in the app log.

## Slice 4 — Apply Linear dark theme

- Files changed: `data/model/Models.kt`; `theme/` `Color.kt`, `Theme.kt`, `Type.kt`; created `theme/Shape.kt`, `theme/AppTokens.kt`; `MainActivity.kt`, `UpdateDialogs.kt`, `GlobalAppDialogs.kt`, and the screens and dialogs under `ui/` (not `ui/common/Monaco*`).
- Tests added: `ThemeModeMigrationTest.kt` (5 tests: saved settings, re-save, first-install backup, manual restore, default). All five were seen failing before the change. No existing test changed.
- `ThemeModeSelector` (in `GlobalSettingsScreen.kt`) is the shared two-option control. `AppTokens.kt` also holds `hairlineBorder`, `dialogHairline`, `panelEdge`, `flatFabElevation`, `appSwitchColors` and `readingColumn`.
- Deviations (additions inside the listed files):
  - Off switches use the muted text colour for thumb and border; the 14 % white `outline` would make them almost invisible.
  - `ReaderContentView` lost its unused `themeMode` parameter, and `MediaCardAnimationTheme` lost its `emoji` field; the current picker shows line icons until slice 7.
  - The browser's reading view got the same column width and highlight as the reader.
  - `DocumentationActivity` (built from Views) follows the app theme too.
- Files already over 500 lines grew by up to 12 lines, except `ReaderDialogs.kt`, which shrank, and `OnboardingSlideshow.kt`, which did not change in length; slice 9 splits them.
- Found, not fixed (outside the slice): the launch window theme in `res/values/themes.xml` is Material Light, so a cold start may flash white before the dark interface.
- Checked by rendered images: settings screen, reading view and playback dock in both themes. Not checked on a device: the other screens and the system bars.

## Slice 5 — Replace Monaco with native editor

- Deleted `ui/common/Monaco*.kt` (4 files) and `assets/monaco/`. Created `ui/common/code/`: `CodeEditorDialog.kt`, `CodeEditorState.kt`, `CodeFormatter.kt`, `CodeHighlighter.kt`, `CodeToolbar.kt`, `CodeSearchPanel.kt`.
- Files changed: `ui/browser/BrowserDialogs.kt`, `ui/reader/ReaderDialogs.kt`, `ui/reader/components/ReaderTopBar.kt`, `res/raw/api_docs.md`.
- Tests added: `CodeFormatterTest.kt` (12 tests), `CodeEditorStateTest.kt` (11 tests). No existing test changed.
- Deviations (inside the listed files):
  - Only the read-only page source is formatted on opening. Chapter files open exactly as they are on disk and change only through the Format button, which can be undone; formatting them on opening would rewrite the file at the next save.
  - HTML that ends inside a tag or comment, and XHTML with an XML declaration, stay unformatted, because Jsoup would drop or change that text. JSON formatting changes whitespace only.
  - `ReaderDialogs` refuses to save, with a message, when playback moved to another chapter while the editor was open. Before, the text was written over the other chapter.
  - Cut needs a selection; the old button without one removed the whole text. An Undo button was added. Rotation keeps unsaved edits (`retain`).
  - Renaming a script without a metadata block adds a small block, because the metadata reader ignores a `// @name` line outside one.
  - While editing, colours cover only the text around the screen: Android's layout time grows with the square of the number of coloured parts.
- Known limit: typing in a very large editable file is slow, because the text field draws every line again after each change. In the desktop test environment a redraw took about 0.8 s at 190,000 characters and 37 s at 1.1 million; not measured on a phone, which should be much faster. Viewing and searching such files is not affected. Editing one section at a time would fix it.
- Found, not fixed (outside the slice): chapter files are read as UTF-8 whatever their encoding, so saving a file in another encoding stores replacement characters. The reader could keep the edited chapter's id in `ReaderChapterOperationsDelegate`, so a save after playback moved on goes to the right file.
- Checked by rendered images: view, edit, search, no-wrap, 1.1 MB text, formatting, saving and rotation. Not checked on a device: keyboard, clipboard, system bars, and the rename and discard dialogs.

## Slice 6 — Build ambient scenes and card

- Created `ambient/`: `AmbientScene.kt`, `AmbientMath.kt`, `GlowSprites.kt`, `RainThunderScene.kt`, `SnowfallScene.kt`, `FirefliesScene.kt`, `StarlightScene.kt`, `EmbersScene.kt`; `playback/CardAnimationController.kt`. `playback/MediaCardPalettes.kt` replaces `AutoParagraphAnimationOverlay.kt`.
- Files changed: `playback/AutoParagraphArtworkRenderer.kt`, `playback/ServicePlaybackStateCoordinator.kt`.
- Tests added: `AmbientSceneTest.kt` (8 tests), and 6 in `AutoParagraphArtworkRendererTest.kt` (bitmap reuse, palettes, controller). Changed there: frames are asked for by seconds, native graphics are on, and the test of the old 18-frame thunder cycle is gone with that function.
- For slice 7: keep one scene from `AmbientScenes.of(theme)` per view, because a scene reuses its paints and must stay on one thread at a time. The first call builds the shared sprites, so make it off the main thread. `t` is in seconds; `unit` is pixels per dp.
- Deviations (additions inside the listed files):
  - A new paragraph, a pause, or a screen-off card now keeps the scene. Before, the card went back to the cover and then to a plain card at each paragraph.
  - The scene clock stops while the card is not animating, so motion continues from the same picture.
  - Snowfall also has faint hills and pines, and rain has ripples. The card draws scenes at 88 % intensity, and its grey text is lighter with a soft shadow; text sizes and layout are unchanged.
- Contrast is tested on rendered frames: at least 99 % of each reader page keeps 4.5:1 with the body text, and 97 % of the card with its grey text. Single small sparks and lightning bolts can be brighter; on the card, the check leaves out the 2 seconds after a strike.
- Checked by rendered images of all five themes on the card and on dark and light reader pages. Not checked on a device: real frame time at 90 Hz, and how smoothly the system shows 4 card updates per second.

## Slice 7 — Reader ambience and picker screen

- Created `ui/ambient/AmbientBackground.kt`, `ui/ambient/AmbientMotionPolicy.kt`, `ui/settings/AmbientAnimationScreen.kt`, `res/values/colors.xml`. Deleted `ui/settings/MediaCardAnimationPickerCard.kt`.
- Files changed: `data/model/Models.kt`, `data/repository/SettingsRepository.kt`, `ui/reader/` (`ReaderViewModel.kt`, `ReaderScreen.kt`, `ReaderContentView.kt`, `delegate/ReaderSettingsDelegate.kt`), `ui/settings/GlobalSettingsScreen.kt`, `AppScreen.kt`, `AppNavHost.kt`, `MainActivity.kt`, `res/values/themes.xml`.
- Tests added: `AmbientAnimationSettingsTest.kt` (10 tests; one also writes screen pictures to `app/build/ambient-preview/screens/`). No existing test changed.
- Reader strength: rain 0.39 (44 % of the card's 0.88, lightning included) with 1.3 times the drops; other scenes 0.62 in Dark and 0.55 in Light. `RainThunderScene.kt` already applies `intensity` to the bolt, so it was not edited. The 140 dp spacer stays: the dock sits below the text, not over it.
- Deviations (additions inside the listed files):
  - Contrast: in Light every sampled pixel keeps 4.5:1. In Dark up to 0.1 % of the page's pixels, the centres of sparks, stars, flakes and the bolt, come closer than that; the test allows no more.
  - The list of screens whose back button returns to their source moved from `MainActivity.kt` to `SUB_SCREENS` in `AppScreen.kt`, so a test can check it.
  - The marker bar now spans the paragraph instead of a fixed 20 dp. The selection check uses the same reserved space, so selecting no longer moves text either.
  - Tiles and the large preview are dark in both app themes, like the media card. The screen says why scenes stand still when battery saver or "Remove animations" is on.
- Checked by rendered images: picker, settings and reader in both themes. Not checked on a device: frame rate, live battery saver change, cold start colour, TalkBack.

Orchestrator fix after slice 7: `AmbientStyle.lightning` separates lightning strength from the scene, because the 45 % cap in the plan had made reader rain nearly invisible. Contrast test unchanged and passing.

## Slice 8 — Split oversized logic and tests

- Export engine: created `data/export/WavFiles.kt`, `Mp3Encoder.kt`, `SpeechFileSynthesizer.kt`; `AudioExportEngine.kt` keeps the export steps and all its public functions. Export service: created `playback/AudioExportJobs.kt`, `AudioExportNotifications.kt`; `AudioExportService.kt` keeps intents, state and the running job. `TtsManager.kt` is under the cap and was not touched.
- `// cap-exception` added to `WebScriptInjector.kt` and `DefaultUserscriptTemplates.kt`.
- Tests moved unchanged: `ChapterParserTest.kt` (32) → also `ChapterParserWordRulesTest.kt`, `ChapterParserContentTest.kt`; `Milestone4Challenger1Test.kt` (24) → also `Milestone4Challenger1UnicodeTest.kt`.
- `LibraryRefreshScanner.kt`: the per-novel refresh merges its result with chapters stored elsewhere.
- `CoordinatorSpeechQueue.kt`: a library chapter without readable text is skipped; the fifth in a row, or the first with auto-next off, pauses with the message. This also covers chapters whose paragraphs are all removed by filters. Browser pages behave as before.
- `ReaderChapterOperationsDelegate.kt`, `ReaderUiState.kt`, `ReaderDialogs.kt`: the raw editor saves to the chapter it opened; the refusal from slice 5 is gone.
- Tests added, each seen failing first: `SharedTitleNovelTest` 1, `ChapterPreloadAndQueueTest` 4. Changed: `savingChapterInEditorInvalidatesIt` now opens the editor before it saves, because a save needs an opened chapter.
- Deviations:
  - `ReaderUiState.kt` was edited: instruction 5 names its new field but not the file.
  - Log lines of the moved code carry the new file's name as tag, and a failed WAV duration read is now logged instead of silent.
- Found, not fixed (outside the slice): pressing play on an empty chapter, for example after such a pause, or starting one directly, ends in `CoordinatorSessionRestorer` `giveUp`. From the code, `AudioPlaybackCoordinator.play()` has already set "playing" by then and nothing resets it, so the player would show "playing" in silence. Not reproduced in a test.

Orchestrator fix after slice 8: pressing play when the last session has nothing to read now returns to paused (`CoordinatorPlaybackNavigator.abandonAutoPlay`). Test `playWithNothingToReadDoesNotStayPlaying` failed first.

## Slice 9 — Split oversized screens

- Pure move under `ui/`, no behaviour, text or layout change. New files beside each original: `AboutCards.kt`, `ArchivedChaptersDialog.kt`, `ClickableActionDialogs.kt`, `OnboardingSlides.kt`, `UpdateDialogs.kt`, `NextSelectorRuleDialog.kt`, `ContentSelectorItemCard.kt`, `ContentSelectorEditDialog.kt`, `SkipRuleItemCard.kt`, `SkipRuleEditDialog.kt`, `SkipWordCard.kt`, `SkipWordDialog.kt`.
- Moved `private` composables are now `internal`. Inline sections of `AboutScreen` and `BrowserClickablesScreen` became composables; their state stays in the screen or moved with the section that alone used it.
- Unused imports removed. Every other line matches the original (compared with `git show HEAD:`).
- Tests added: none. Deviations: none.

## Slice 10 — Shrink release, version, document features

- Release build: R8 and resource shrinking on in `build.gradle.kts`; created `app/proguard-rules.pro`. Room, Media3 and serialization bring their own rules, so only the two `-dontwarn` lines, the page bridge methods and the line numbers are listed. No `res/raw/keep.xml`: no resource is looked up by name.
- Checked in the APK, `mapping.txt`, `seeds.txt` and `usage.txt`: Room classes, serializers, all 13 bridge methods with their annotation, manifest classes, both ViewModel constructors, stored enum names, toolbar layouts, `api_docs`, car and file-path XML. Of Jump3r, the unused desktop classes are gone.
- Version `5.0.0-beta.1`, code 63, in the three sources. `isNewerVersion` now follows semantic versioning: before, `v5.0.0` was not offered to a beta.
- `release.yml`: release named "(Beta)" and `prerelease: true`. `ChangelogScreen.kt`: new entry; the "Latest" mark follows the first entry instead of a fixed `v3.5.4`.
- Docs: created `icm/docs/features/` (index and 21 pages); updated the listed docs. Paths in the pages were checked by script.
- Tests added: `betaIsOfferedOnlyLaterBetasAndStableReleases` in `AppUpdateManagerTest.kt`, seen failing first.
- Deviations (inside the listed files): version and date of each changelog entry share a line, to stay under 500 lines.
- Not checked on a device: any feature on the shrunk build. Try MP3 export, userscripts and page downloads first.
- Crash logs from the release show short class names. `mapping.txt` is not kept by the release workflow; rebuilding the same commit gives it again.
- Found, not fixed (outside the slice), by code reading:
  - `SharedTtsManager.mergeIntoBrowser` does not copy footer skips, so live reading ignores them. `mergeIntoReader` keeps the old list when the new one is empty, so the last header skip, footer skip or content selector cannot be deleted.
  - Audio export uses the system default engine, voice and pitch, and ignores the content selector list and ignored elements.
  - "Clear All" says it deletes files, but only empties the database; the next scan finds downloads again.
  - The update check takes the newest release including betas, so a published beta is also offered to 4.9.0 users.
  - `README.md` still mentions Sepia themes.
