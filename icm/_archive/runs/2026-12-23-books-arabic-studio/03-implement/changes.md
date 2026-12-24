## Slice 1 — Phonon: Arabic, font, BookReader button

Files changed (under `android-app/phonon/src/main/`): `AndroidManifest.xml`, `assets/voices.json`, `assets/licenses/Noto Kufi Arabic.txt`,
`res/values/strings.xml`, `res/values-ar/strings.xml`, `res/font/*`, `res/xml/file_paths.xml`, `MainActivity.kt`,
`engine/{AppLanguage,BookReaderInstaller,ModelFiles,PackDownloads,PackInstaller,PhononEngine,PhononSettings,VoiceCatalog}.kt`,
`theme/{Theme,Type}.kt`, `ui/{AboutTab,BookReaderButton,LanguagesTab,PhononScreen,VoicesTab}.kt`.

Tests added: `StringsTest`, `AppLanguageTest`, `BookReaderInstallerTest`.

Deviations: none in files. `PhononApp.kt` needed no edit. `UserError` (a failure carrying a string resource) lives in `PackInstaller.kt`.
Not run on a device: the download, install and language switch flows.

## Slice 2 — Phonon: Studio tab

Files changed (under `android-app/phonon/`): `build.gradle.kts`, `proguard-rules.pro`, `src/main/AndroidManifest.xml`,
`src/main/res/xml/file_paths.xml`, both `strings.xml`, `engine/PhononSettings.kt`, `ui/{VoicePreview,PhononScreen,StudioTab,StudioControls}.kt`,
`studio/{TextPieces,WavWriter,Mp3,StudioExport,AudioFiles}.kt`.

Tests added: `studio/{TextPiecesTest,WavAndNamesTest,StudioExportTest}`.

Supporting files not in the slice table: none. The jump3r notice is part of the `credit_libraries` string.

Not run on a device: listening, saving, sharing, the storage permission and MP3 encoding in the minified build.

## Slice 3 — Book model and text formats

Files changed: `B/data/importer/{Book,BookFormats,TextDecoding,ChapterSplitter,ZipBook,EpubReader,Fb2Reader,DocxReader,OdtReader,RtfReader,HtmlBookReader,TextBookReader}.kt` (all new).

Tests added (`BT/data/importer/`): `TestBooks` (helpers), one class per reader, plus `TextDecodingTest`, `ChapterSplitterTest`, `BookFormatsTest`, `ZipBookTest`.

Supporting files not in the slice table: none. Deviations: none.

Choices to know: RTF table cell text is dropped; `TextBookReader.read` has a `markdown` flag (default from the extension);
missing title, author and language are empty strings; a plain text file cut in the middle cannot be told from a whole one.

## Slice 4 — PDF and MOBI

Files changed: `android-app/gradle/libs.versions.toml`, `android-app/app/build.gradle.kts`, `android-app/app/proguard-rules.pro`,
`B/data/importer/{PdfReader,PdfPageText,PdfParagraphs,PdfOutline,MobiReader,MobiDecompress}.kt` (new).

Tests added: `PdfReaderTest`, `PdfPageTextTest`, `PdfParagraphsTest`, `PdfOutlineTest`, `MobiReaderTest`; fixtures `src/test/resources/books/`
`{english-outline,arabic-outline,arabic-pages,arabic-columns,image-only}.pdf` (`arabic-columns` is one more than the plan names).

Supporting files not in the slice table: `src/test/resources/robolectric.properties` (`sdk=34`). PDFBox needs `isIncludeAndroidResources` in tests, and
with it Robolectric 4.14 refuses the target SDK 36 for test classes without their own `@Config`.

Release APK: 4,560,948 bytes before, 10,396,026 after. No app code calls the readers yet, so R8 drops them; with them kept it was 10,674,543.
Most of the growth is PDFBox's fonts and character maps (4.7 MB unpacked) in the assets.

For Slice 5: `PdfReader.read(context, source, …)` returns `PdfBook(book, pages)`; `pages[i]` holds the first and last page (from 1) of chapter `i`, for "Pages 11-20".

Choices to know:
- Running lines go when they repeat on a third of the pages and on at least 3 (2 in a two-page file): in a 5-page file a body line was lost otherwise.
- `ActualText` of the file is used for single letter clusters; without it some Arabic vowel marks are missing.
- The ligatures U+FB00-FB06 are replaced by their letters from a small table, not by NFKC.
- A PDF without `startxref` or `%%EOF` near its end is `DAMAGED`: PDFBox would repair a cut download and leave text out silently.
- Shop encryption without a known handler is `PROTECTED`. A page that cannot be read is logged and left out; all pages failing is `DAMAGED`.
- KF8 books have no page breaks: each file inside the book is a chapter.

Known limits: chapters start at whole pages; drop capitals and poetry set in two columns can come out in the wrong order; the MOBI tests use files built
in the test, not real Kindle books. Not run on a device: PDFBox in the minified build.

## Slice 5 — Import flow and entry points

Files changed: all files of the slice table. New: `B/data/importer/{BookImporter,BookImports}.kt`, `B/ui/importer/BookImportHost.kt`.

Tests added: `BookImporterTest` (15), `ArabicChapterIdTest` (5). No earlier test was changed. Supporting files outside the slice table: none.

Beyond the listed symbols, all in listed files:
- `LibraryRepository`: a gate (`withoutScans`) keeps library scans and the writing of a book apart. The scan on every app resume would otherwise store
  a half-written book. A scan waits for the writing, and the writing waits for a running scan.
- `WebNovelDownloader`: for imports the shared copy is looked up in the exact folder. The search of downloads (`LIKE %title%`) would let the book "The"
  overwrite files of "The Mill", because chapter files of imports do not contain the title. Downloads search as before.
- `ReaderEmptyState` scrolls now; "Set root folder" is an outlined button below "Open a book". The drawer header buttons are 38 dp, so that six fit.

Choices to know:
- A name also counts as taken when it differs only in case, spaces, `_` or `-` (scans join such folders), and "Archive" is always taken.
- The text decides whether a book is Arabic, not the language in its metadata. A chapter of one page is named "Page 3" / "الصفحة 3".
- With several files, the messages of the failed ones come at the end, one by one; then the first imported book opens.
- Only `content://` addresses of other apps are opened; otherwise another app could have BookReader copy its own private files to Downloads.
- `BookImports.start` opens the files on the main thread, as the plan asks (permission); a slow cloud provider can delay it. Copying is in the background.
- `application/zip` is offered in the picker for `.fb2.zip`, but not in the manifest.
- The new interface texts are in English in the code, like the rest of the app. `ui/importer/` needs a slice that translates it.

Not run on a device: picker, opening and sharing from other apps, shared copies in Downloads, import in the minified build.

## Slice 6 — Arabic reading and speech

Files changed: all files of the slice table. New: `util/TextDirection.kt`, `theme/ArabicFont.kt`, the two fonts in `res/font/` and
`assets/licenses/noto-kufi-arabic.txt` (copied from `:phonon`).

Tests added: `TextDirectionTest`, `SentenceSplitterTest`, `SpeechTextChunkerTest`, `ChapterFileOperationsTest`; new cases in
`AudioExportEngineTest`, `FileFusionManagerTest`, `TextDecodingTest`. No earlier test was changed.

Supporting files outside the slice table: `playback/ServicePlaybackStateCoordinator.kt`, one line that calls
`AutoParagraphArtworkRenderer.loadFonts(service)`, because the renderer has no context to load the font with.

Choices to know:
- `…` ends a sentence only in mostly Arabic text, so that Latin and Chinese results stay as before.
- The old splitter dropped text before a mark with no space after it ("Pi is 3.14" kept only "14"); it keeps the whole sentence now.
- Both sanitizers share `FileFusionManager.safeFileName`. Names with non-ASCII characters are cut to 100 bytes, so that they stay under
  the 255-byte limit of file systems.

Not run on a device: how Arabic paragraphs, the car page and the media card look.

## Slice 6b — One entry per novel, clean names

New: `B/data/repository/TwinNovelMerger.kt`. Edited:
- `B/data/repository/`: `RootDirectoryScanner.kt`, `LibraryRefreshScanner.kt`, `WebNovelDownloadHandler.kt`
- `B/data/importer/BookImporter.kt`, `B/data/model/Models.kt`
- `displayTitle`: `ReaderScreen.kt`, `ReaderDialogs.kt`, `ReaderPlaybackDelegate.kt`, `ReaderChapterOperationsDelegate.kt`,
  `LibraryDeleteDialogs.kt`, `ReaderChaptersTab.kt`, `ArchivedChaptersDialog.kt`, `CoordinatorPlaybackNavigator.kt`,
  `CoordinatorSessionRestorer.kt`, `AutoMediaLibraryProvider.kt`, `CarLists.kt`, `FileFusionManager.kt`, `AudioExportEngine.kt`

`LibraryRepository.kt` and `ReaderConfigBackupDelegate.kt` needed no change. Supporting files outside the slice table: none. Deviations: none.

Tests added: `TwinNovelTest` (7), `DisplayTitleTest` (3). No earlier test was changed.

Choices to know:
- The root scan checks for an owner twice, before reading a folder and again when it saves, because the web scan can run at the same time.
- Pairs are joined at the end of every scan of downloaded novels. The joined novel takes the place of the web entry (folder, files, type).
- A pair is left when the folder entry has no chapters: the database returns the same when it cannot be read.
- Novels directly inside a NovelReader root are not scanned again as linked folders, and the web scan also finds a novel by its
  `subfolderPath`. Without this, a renamed novel was stored a second time.
- Names of exported audio files and files in an exported zip use `displayTitle` too; they already carry the chapter number.

Known limit: if the entry open in the reader is the one removed by the join, the reader and player keep its old id, so progress is not
saved until the novel is opened again or the app restarts. `lastActiveNovelId` is already right. A fix belongs in `ReaderViewModel` and
the player, which this slice does not name.

Not run on a device: joining the pair on the emulator.

## Slice 7 — Language setting, font, settings screens

Files changed: all files of the slice table, and for step 0 `TwinNovelMerger.kt` and `TwinNovelTest.kt`.

Supporting files outside the slice table:
- `ui/reader/components/ReaderActiveFiltersDialog.kt`: one label now comes from `labelRes`. The rest of the file is still English (slice 8).
- `BR/values/strings.xml`: `app_name` is `translatable="false"`, so that the parity test leaves it out.
- `AmbientAnimationSettingsTest`, `HardwareButtonCoordinatorTest`: check the label resources instead of the English labels.

Tests added: `UiTextTest` (7), `AppLanguageTest` (5), two cases in `TwinNovelTest` for each side being active. They replace
`activeNovelThatIsRemovedIsReplacedByTheKeptOne`: the active entry is never the removed one now. For the same reason
`oldPairIsJoinedWithTheProgressOfBoth` stores no active novel any more.

How slices 8 to 11 use this:
- Composables: `stringResource(R.string.x)`, `pluralStringResource(R.plurals.x, count, count)`. In click handlers of an activity's
  screen: `context.getString(…)`. ViewModels, services, notifications, data classes: `AppText.get(R.string.x, …)` and
  `AppText.plural(R.plurals.x, count, count)`; `count` only picks the form, pass it again to show it. Read the text when it is needed,
  not into a `val` of an `object`: it would keep the old language.
- Views on another display: `AppLanguage.context(context)`. An activity needs the `attachBaseContext` of `MainActivity`.
  Names of countries and languages: `locale.getDisplayCountry(AppLanguage.displayLocale(LocalConfiguration.current.locales[0]))`.
- `AppLanguage.set` posts the toolbar and playback notifications again. Notification channels are not made again (slice 10).
  The tile is filled each time the panel opens.
- Look in `strings_common.xml` first. `common_speed` takes the number as text ("1.25"), `common_example` is "e.g. …".
- New file `strings_<area>.xml` in `values/` and `values-ar/`, same names in both. Escape `'` and `"` with a backslash.
- In Arabic, put `\u2068%1$s\u2069` around titles and words of the user, `\u2066%1$s\u2069` around addresses, selectors and versions.
- Styles: `BookReaderTheme` picks the Arabic typography. Take sizes from `MaterialTheme.typography` with `copy`; a bare `TextStyle(…)`
  misses the font. `CodeTextStyle` is always left to right; for other text there is `TextStyle.ltr()`.
- `UiTextTest`: add the folder or file (`"ui/reader"`, `"MainActivity.kt"`) to `DONE`. It finds literals given directly to visible
  arguments, not those that go through a variable, `listOf`, or a parameter with another name: search for those by hand.
  Names that are the same in both languages go in `NAMES`.

Choices to know:
- English texts changed slightly: `…` for `...`, `"` for `'`, "Try a different search term" and "Exact word boundary" in one wording.
- The names of voice countries follow the interface: English on, for example, a French phone, where they were French.
- `ui/settings` still shows two English texts made elsewhere, for slice 10: `VoiceGroupingHelper.formatQuality` and
  `PhononEngineStatus.Failed.message`.
- Rule names saved by the app ("Default Next Buttons") stay English.

Not run on a device: the language change, Arabic layout of the settings screens, notifications after the change.

## Slice 8 — Arabic: reader, dialogs, onboarding

Files changed: `ui/reader/` (`ReaderEmptyState`, `ReaderDialogs`, `ReaderScreen`, `ReaderContentView`, `TtsDock`, all of `components/`, and in
`delegate/` the update, chapter, backup, content, novel and playback delegates), the four files of `ui/common/`, `ui/importer/BookImportHost.kt`,
`ui/onboarding/*.kt`, `MainActivity.kt`, `GlobalAppDialogs.kt`, `UpdateDialogs.kt`, `IncomingShareDialogs.kt`, `ReaderApplication.kt`, `UiTextTest.kt`.
Created: `strings_reader.xml`, `strings_dialogs.xml`, `strings_onboarding.xml` in `values/` and `values-ar/`.
Nothing to change in `ui/ambient`, `AppNavHost.kt` and `data/importer` (the messages are in `BookImportHost`); they are in `DONE` too.

Tests: no new cases; the new packages and files are in `DONE`, and "BookReader Pro" is in `NAMES`.
`ui/common` is listed file by file, because `ui/common/code` belongs to slice 9: replace the four entries with `"ui/common"` there.

For the next slices: `speedText(rate)` in `ui/common/UnifiedAudioSettingsDialog.kt` gives "1.25x"; `reader_sleep_timer`, `reader_off`,
`reader_minutes_short`, `reader_audio_studio`, `reader_new_tab`, `reader_close_tab`, `reader_browsing_history` can be used again.

Choices to know:
- Numbers formatted in the code of these screens use `Locale.US`, so digits and the decimal point are the same on every phone.
- `TtsDock`: the button row is left to right; the slider and the lines of text follow the layout.
- Three fixed `lineHeight` values are gone (home screen, permission card, release notes); the release notes lines are 16 sp instead of 18 sp.
- Kept in English because they are file names or go into the library: "Shared_Note", "…_selection", "WebPage", and "Book" for a book without a name.
  The copied error report and the clipboard labels stay English as well.
- The title of the crash message is translated, so `AppErrorBus` also logs it in the interface language; the English log line before it stays.

Still English on these screens, made in the data layer, for slice 10: `ExistingConfigsReport.summaryText`, `RuleImpact.details`,
the messages of `CheckUpdateResult.Error`, and the text of exceptions after "Download failed:" and similar.

Not run on a device: Arabic layout of these screens, the dock and the onboarding pages.

## Slice 9 — Arabic: browser and code editor

Files changed: in `ui/browser/` all screens and dialogs, `BackgroundAwareWebView`, `BrowserToolbarModels`, `components/` and in `delegate/` every
file except `BrowserPageReader`; in `ui/common/code/` `CodeEditorDialog`, `CodeSearchPanel`, `CodeToolbar`; `UiTextTest.kt`.
Created: `strings_browser.xml`, `strings_browser_tools.xml` (scripts, clickables, shortcuts, button order), `strings_code.xml` in `values/` and `values-ar/`.
`WebContentExtractor.kt` has no visible message and is unchanged. No supporting files outside the slice.

Tests: no new cases. `DONE` has `"ui/common"` (whole folder), `"ui/browser"` and `WebContentExtractor.kt`; "Google" and "Aa" are in `NAMES`.

For the next slices: `rememberTimeFormat("yyyyMMMdHm")` in `BrowserHistoryDialog.kt` gives dates in the interface language; `browser_size_kb` and
`browser_size_mb` take the number as text.

Choices to know:
- `DocumentationScreen.kt`: only its buttons and titles are translated. The guide itself stays English, from left to right.
- Toolbar buttons carry `titleRes`; buttons of page scripts and shortcuts keep their own `title`. The toolbar and the reorder screen now share one
  wording ("Reload Page", "Navigate Back", "Extensions & Userscripts").
- In Arabic the toolbar is mirrored, so the texts about the button order say left to right there. The back and forward arrows are mirrored too.
- A new tab is stored without a title instead of "New Tab"; the lists of tabs already show the translated text for that, the car list the address.
- Dates take the order of the language: "Dec 23, 2026, 14:05" instead of "Dec 23, 2026 • 14:05". File sizes use a decimal point on every phone.
- Kept in English because they are stored or used for file names: "Web Page" (page without a title, also seen in the history), "Web Novel" in saved
  files, "… Chapter 5", the default names of selector rules, shortcuts and new scripts, clipboard labels, and the spoken voice sample.
- Texts of exceptions after "Failed to save script:" and similar stay English, as in slice 8.

Not run on a device: Arabic layout of the browser, the code editor and the guide.

## Slice 10 — Arabic: studio, playback, car, data

Files changed: all of `ui/studio/` and `ui/archive/`; in `playback/` the export service, jobs and notifications, both notification builders and the
toolbar service, tile, Android Auto lists, buttons and timeline, artwork, `AudioPlaybackCoordinator`, `CoordinatorPlaybackNavigator`,
`CoordinatorSessionRestorer`, `CoordinatorSpeechQueue`, `ServicePlaybackStateCoordinator`, `NovelAudioPlaybackService`, `ExoAudioFileDelegate`,
`TtsManager`, `VoiceGroupingHelper`; `car/CarDisplay.kt` and `car/ui/*.kt`; in `data/` the updater, export, backup, parser and scanner messages and
`ChapterFileOperations`; both notification layouts, the manifest (two labels), `UiTextTest.kt`.
Created: `strings_studio.xml` (also the archive), `strings_playback.xml`, `strings_car.xml`, `strings_data.xml` in `values/` and `values-ar/`.

Supporting files outside the slice list:
- `util/AppLanguage.kt`: a language change renames the three notification channels (same ids), refreshes the player's texts, and counts up
  `AppLanguage.changes`, which the car window watches.
- `ui/settings/VoiceItemRow.kt`, `ui/settings/PhononEngineCard.kt`: call sites; voice quality and engine errors are string resources now.
- Tests that compared English texts: `VoiceGroupingTest` compares the resources; `BackupRestoreManagerTest`, `AudioLibraryScannerTest`,
  `AudioLibraryScannerAdversarialStressTest`, `AudioExportStressTest`, `AppUpdateManagerTest`, `QuickToolbarFormattingTest` run with Robolectric and
  keep their checks.

Tests added: `AppLanguageTest.channelsAreRenamedAndKeepTheirIds`. `DONE` has `ui/studio`, `ui/archive`, `playback`, `car` and `data` (whole folders).
`UiTextTest` also knows `STORED` (sample novel titles, a file name), skips `\uXXXX` escapes, and takes `"onSearch()"` for a log label.

Choices to know:
- Position texts of the player are functions (`PositionText`), so they follow a language change. "No chapter loaded" is an empty title in
  `PlaybackProgress`, filled in when shown.
- The car window builds its pages from an `AppLanguage` context, with the layout direction set on the view, and again after a language change.
  Host margins are absolute now, because they would swap sides in Arabic. A tap on the car's progress line counts from the right in Arabic.
- The system draws the toolbar notification in the phone's language: visible texts and button descriptions are set from the code.
- English texts changed slightly: `…` for `...`, counts with a real singular, "3 chapters • 2/3" and "Ch. 2 / 3" in Android Auto, one "Export complete",
  "Could not delete file" without the exception text (it is in the log).
- `AudioStudioGeneratorTab`: the five step titles share one `StepTitle`, which keeps the file below 500 lines.
- Kept in English: voice samples (spoken in the language of the voice; unknown languages get English), exception texts shown after a translated
  sentence (HTTP errors, speech engine error codes), "Web Novel", "Imported Folder", "(Chapters)", script names, and text written into exported files.

Seen in Arabic: the car pages, drawn by `CarPagesTest` with a temporary Arabic setting (not kept).
Not run on a device: notifications, tile, Android Auto lists, the real car window and its language change, Arabic layout of studio and archive.

## Slice 11 — Arabic: about, history, guide, gate

Files changed: all of `ui/about/`, `DocumentationScreen.kt`, `DocumentationActivity.kt`, `UiTextTest.kt`.
Created: `strings_about.xml` (also the Dev Logs), `strings_history.xml` (v5 and v3), `strings_history_old.xml` (v2 and v1) in `values/` and `values-ar/`,
and `raw-ar/api_docs.md`. `raw/api_docs.md` is unchanged, and nothing in `util/` needed a change: its remaining texts are log lines.

Supporting files outside the slice list:
- `data/updater/AppUpdateManager.kt`, `strings_data.xml`: the note for a release without notes ("Performance improvements and bug fixes.") was still English.
- `values-ar/` `strings_common`, `strings_browser`, `strings_browser_tools`, `strings_data`, `strings_dialogs`, `strings_studio`: corrections from step 5.
- `android-app/phonon/src/main/res/values-ar/strings.xml`: the guide named buttons that BookReader does not have; it now uses its real labels
  ("محرك النطق والأصوات", "تغيير المحرك"). "تعذّر" and "النطق" as in BookReader.

Tests: `DONE` and `STORED` are gone. `UiTextTest` reads all of `com/novelarrow/reader`; `ALLOWED` has six entries with reasons (sample novel, export file
name, "GitHub: " before the address) and fails when one is no longer needed. Added: lists have the same length, both guides have the same code.
New file `DocumentationGuideTest` (3): direction of prose and code, language of the guide, inline code.

Choices to know:
- v5.3.0 is at the top of the history, marked "Latest"; the app's own version number changes in slice 12.
- The language card on the About page said that more languages were planned. It now shows the current language and points to Settings.
- The Arabic guide has a list where the English one has a table, because the app's Markdown view does not draw tables.
- Inline code gets direction marks only when shown; "Copy Markdown" gives the text without them.
- Log cards are left to right as a whole; the exported log, clipboard labels and the share subject stay English.
- Arabic corrections: sizes in full words (ميغابايت), "أعد المحاولة" everywhere, "إشارة مرجعية", "شاشة القراءة" for the reader, questions with "هل تريد".
- A failure to open the guide or the project page is logged now; both were silent.

Seen in Arabic, drawn by a temporary test (not kept): About, version history, Dev Logs and the guide.
Not run on a device.

## Slice 12 — Versions and docs

Files changed: the three BookReader version sources (68, 5.3.0), `phonon/build.gradle.kts` (2, 1.1.0), `release.yml`, `11-stack-adapters.md`,
`history.md`, `features/{book-import,arabic-and-languages}.md` (new), the listed feature pages and both `CONTEXT.md` files. Step 4:
`phonon` `ui/{StudioTab,StudioControls,BookReaderButton}.kt`, `theme/Type.kt`, `values-ar/strings.xml`, `B/theme/Type.kt`.
`ui/about/ReleaseHistory.kt`: v5.3.0 dated 2026-12-24, as the orchestrator asked. `values/strings.xml` of `:phonon` needed no change.

Tests added: none. Supporting files not in the slice table: none besides `ReleaseHistory.kt`.

Choices to know: "Save to Downloads" and "Share" are placed by a new `ButtonPair`: side by side at equal size, else below each other
(in either language).

Not run on a device: the Phonon polish (slider, button colours and layout, Arabic small text, BookReader button fallback).

## Slice 13 — Web pages with hidden parts

Files changed: `WebContentExtractor.kt`, `WebScriptInjector.kt`, `BrowserTopBar.kt`. `BrowserOverflowMenu.kt` needed no change: it shows the label
the top bar gives it. Created: `ContentExtractionScriptTest.kt` (4 tests). Supporting files outside the slice table: none.

Headless Chrome, generated scripts: the saved shamela page gave 0 paragraphs from `#content` with the old script, now 11 from `article`, next address
`https://shamela.ws/book/158/17#p1`, previous `…/15#p1`. The small page with a hidden `#content` gives the article. An English page gives the same
result with the old and the new script. The page's own scripts were removed for these runs.

Choices to know:
- An element with `display: contents` has no box of its own; it counts as visible when one of its children is. Without this, pages that worked before would change.
- An Arabic next link must lead to another page than the current one in the extraction script too, as `isCandidateValidNext` asks in the other file.
- Raw HTML: when nothing fits, the whole document is returned as before, not only `body`.
- The downloader's button is recognised by its button id and title; the app does not store which script registered a button.
- The screen for the button order (`BrowserReorderButtonsScreen.kt`, not in this slice) still shows "Batch Download Loop" once the script has registered.

Not run on a device: the fix on the live site, and the toolbar text.

## Fix by the orchestrator — installing BookReader from Phonon (slice 1)

Found on the emulator: after the download the installer did not open, because `file_paths.xml` named the APK itself and `FileProvider` shares folders only.
`BookReaderInstaller.downloadFile` now puts it in `cacheDir/bookreader/`. Files: `BookReaderInstaller.kt`, `file_paths.xml`, `BookReaderInstallerTest.kt` (new test for both shared folders).

## Slice 14 — Folder button menu, archives

Files changed: all files of the slice table, `BrowserReorderButtonsScreen.kt` (9a), `onboarding-and-sharing.md` and `reader-view.md` (9b). The onboarding
texts named no old entry point. `ReleaseHistory.kt` needed no change, only its texts.

Tests added: `ArchiveReaderTest` (16). Changed: `BookFormatsTest` expects `ARCHIVE` for a zip with only a photo (it was "unknown").

Supporting files outside the slice table: `BrowserTopBar.kt` (`builtInScriptButtonTitle` is `internal` now), `BookImporterTest.kt` and `TwinNovelTest.kt`
(`BookImporter.import` returns an `ImportResult` with novels and failures).

Choices to know:
- The zip directory is read by our own code in `ArchiveReader.kt`: `ZipFile` shows neither locked entries nor the bytes of a name, and from
  Android 14 it refuses a whole archive with a path such as `../a`.
- A `.gz` or `.tar.gz` is unpacked to the cache first; the limits count there too. The archive file itself may have up to 2 GB, a book still 500 MB.
- Too little free storage gives `TOO_LARGE`, as the plan says; the message for archives names both causes.
- Failures in an archive are joined to one message for each reason, with the file names. Otherwise hundreds of bad files would be hundreds of dialogs.
- Chapter files keep their names, except when the library would join two of them or sort them in another way: then all get "0001 - " in front, which
  the app does not show. `.xhtml` is stored as `.html`. HTML in another character set is stored in UTF-8 and its declaration is adapted.
- A novel exported as ZIP comes back with the title of the file, "The Mill_archive", because the plan names it after the archive.
- A text file next to a book, such as a readme, becomes a novel of its own, as the plan says.
- The button of the empty library list also opens the new choice. Unknown types are also accepted by the names `.zip`, `.gz` and `.tgz`.

Not run on a device: the dialog, the pickers, opening and sharing archives from other apps, large archives.

## Fix after verification — three small defects

- `EpubReader.kt`: a bare `%` in a link stands for itself instead of refusing the book (new test in `EpubReaderTest`).
- `PdfReader.kt`: any error of PDFBox on one page leaves out that page only, not just an `IOException`.
- `AudioExportEngine.kt`, `FileFusionManager.kt`: numbers in file names use `Locale.US`, so digits are 0-9 on every phone.
