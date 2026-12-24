# Master plan — Book import, Arabic interface and Phonon studio

- Run slug: `books-arabic-studio` (the archive folder becomes `icm/_archive/runs/2026-12-23-books-arabic-studio/`)
- Spec: `icm/specs/01-spec/output/spec.md`
- Status: auto-approved 2026-12-23 (approved with the spec; push is gated)

## Goal

Implement the spec: importers and Arabic support in `:app`, studio, BookReader button and Arabic in `:phonon`.

## Inputs read

- `android-app/CONTEXT.md`, `android-app/phonon/CONTEXT.md`, `icm/_rules/01`, `02`, `07`, `08`, `09`, `11`
- `WebNovelDownloader.kt`, `WebNovelDownloadHandler.kt`, `NovelDeduplicator.kt`, `SentenceSplitter.kt`, `SpeechTextChunker.kt`,
  `ChapterFileOperations.kt`, `ReaderContentView.kt`, `ReaderDrawerContent.kt`, `ReaderEmptyState.kt`, `MainActivity.kt`, `theme/*`,
  `PhononEngineManager.kt`, all of `:phonon` UI and engine

## Shared facts

- Gradle environment: `export JAVA_HOME=$HOME/Android/jdk ANDROID_HOME=$HOME/Android/Sdk`; run from `android-app/`.
- `B/` = `android-app/app/src/main/java/com/novelarrow/reader/`, `BR/` = `android-app/app/src/main/res/`, `BT/` =
  `android-app/app/src/test/java/com/novelarrow/reader/`, `P/` = `android-app/phonon/`, `K/` = `P/src/main/java/com/novelarrow/phonon/`.
- Source files at most 500 lines (XML too). No empty `catch`: `AppLogger` in `:app`, `Log.w` in `:phonon`. File, network and parsing work
  never on the main thread. Comments only where the reason is not obvious. Slices do not commit and do not touch git history.
- New Arabic text: Modern Standard Arabic, short, natural, imperative as `افتح`, `احفظ`; punctuation `،` `؟`; Latin digits.
  Glossary: Library المكتبة · Novel رواية · Book كتاب · Chapter فصل · Settings الإعدادات · Voice صوت · Speech engine محرك النطق ·
  Speed السرعة · Pitch حدة الصوت · Browser المتصفح · Tab علامة تبويب · Bookmark إشارة مرجعية · Download تنزيل · Export تصدير · Share مشاركة · Save حفظ ·
  Cancel إلغاء · Close إغلاق · Delete حذف · Archive الأرشيف · Resume متابعة · Play تشغيل · Pause إيقاف مؤقت · Stop إيقاف · Next التالي · Previous السابق ·
  Sleep timer مؤقت النوم · Audio Studio استوديو الصوت · Notification إشعار · Toolbar شريط الأدوات · Pronunciation النطق · Rule قاعدة · Skip تخطي ·
  Selector محدِّد · Userscript سكربت · Theme المظهر · Dark داكن · Light فاتح · Paragraph فقرة · Folder مجلد · File ملف · Update تحديث.
  Names stay: BookReader, Phonon Voices, Android, PDF, EPUB, MP3, WAV, CSS.

- Agreed by the user on 2026-12-23: a slice may also edit supporting files its own instructions directly need although its table does not
  list them: resources, manifest, tests, build and shrinker settings, and Kotlin call sites that stop compiling because of a listed change.
  Name each in `changes.md`. Anything else unlisted is still a deviation.

## Slice checklist

- [x] Slice 1 — Phonon: Arabic, font, BookReader button
- [x] Slice 2 — Phonon: Studio tab
- [x] Slice 3 — Book model and text formats
- [x] Slice 4 — PDF and MOBI
- [x] Slice 5 — Import flow and entry points
- [x] Slice 6 — Arabic reading and speech
- [x] Slice 6b — One entry per novel, clean names
- [x] Slice 7 — Language setting, font, settings screens
- [x] Slice 8 — Arabic: reader, dialogs, onboarding
- [x] Slice 9 — Arabic: browser and code editor
- [x] Slice 10 — Arabic: studio, playback, car, data
- [x] Slice 11 — Arabic: about, history, guide, gate
- [x] Slice 12 — Versions and docs
- [x] Slice 13 — Web pages with hidden parts
- [x] Slice 14 — Folder button menu, archives

## Slice 1 — Phonon: Arabic, font, BookReader button

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `K/engine/AppLanguage.kt` | create | `enum UiLanguage`, `object AppLanguage` |
| `K/engine/BookReaderInstaller.kt` | create | `sealed interface InstallState`, `object BookReaderInstaller` |
| `K/ui/BookReaderButton.kt` | create | `BookReaderButton()` |
| `K/MainActivity.kt`, `K/PhononApp.kt`, `K/engine/PhononSettings.kt` | edit | `attachBaseContext`, `uiLanguage` |
| `K/theme/Theme.kt`, `K/theme/Type.kt` (create) | edit | typography for Arabic |
| `K/ui/*.kt`, `K/engine/*.kt`, `K/service/*.kt` | edit | every user-facing literal to a resource |
| `P/src/main/res/font/kufi_arabic.xml`, `noto_kufi_arabic_regular.ttf`, `noto_kufi_arabic_bold.ttf` | create | font family |
| `P/src/main/assets/licenses/Noto Kufi Arabic.txt` | create | OFL 1.1 text |
| `P/src/main/res/values/strings.xml`, `P/src/main/res/values-ar/strings.xml` | edit / create | all texts |
| `P/src/main/assets/voices.json`, `K/engine/VoiceCatalog.kt` | edit | optional `descriptionAr` |
| `P/src/main/AndroidManifest.xml`, `P/src/main/res/xml/file_paths.xml` | edit / create | permission, `FileProvider` |
| `P/src/test/java/com/novelarrow/phonon/` | create | `StringsTest`, `BookReaderInstallerTest`, `AppLanguageTest` |

**Edit instructions**

1. `UiLanguage { SYSTEM, ENGLISH, ARABIC }`, stored as its name in `PhononSettings.uiLanguage` (unknown value: `SYSTEM`).
   `AppLanguage.localeFor(choice, systemLocale): Locale?` gives `Locale.forLanguageTag("ar-u-nu-latn")` for `ARABIC` or for `SYSTEM` on an
   Arabic phone (`-u-nu-latn` keeps digits 0-9), `Locale.ENGLISH` for `ENGLISH`, otherwise null (no override).
   `AppLanguage.override(context): Configuration?` returns a `Configuration` with ONLY locale and layout direction set and `fontScale = 0f`
   (a new `Configuration` has fontScale 1, which would cancel the user's font size). `MainActivity.attachBaseContext` calls super, then
   `applyOverrideConfiguration`. `AppLanguage.context(context)` gives a context with that configuration for texts made outside the activity;
   use it for `EngineState.Failed` and pack messages. Read the system locale from `Resources.getSystem()`.
2. Language choice: a card in `AboutTab`, first item, title "Language" / "اللغة", three `FilterChip`s ("Phone's language", "English", "العربية").
   A change saves and calls `activity.recreate()`.
3. Fonts: copy `/usr/share/fonts/truetype/noto/NotoKufiArabic-{Regular,Bold}.ttf` (OFL). In Arabic every text style uses
   `FontFamily(Font(regular, Normal), Font(bold, Medium), Font(bold, SemiBold), Font(bold, Bold))`, letter spacing 0, line height at least 1.55 x size.
   Latin letters are not in the font and fall back to the system font, which is intended. Add the font to the credits.
4. Move every visible text (also content descriptions, `CREDITS`, state messages, `languageName`, licence errors, service label) to `values/strings.xml`
   and `values-ar/strings.xml`. Counts use `<plurals>` with all six Arabic forms. `languageName(locale)` uses the interface locale.
   Voice descriptions: add an Arabic `descriptionAr` to every entry of `voices.json` that has a description and show it in Arabic; search matches
   both. Voice names are never translated.
5. `BookReaderInstaller` mirrors `B/data/updater/PhononEngineManager.kt` (read it): states `Idle`, `Downloading(progress)`, `ReadyToInstall(file)`,
   `Failed(messageRes)`. Release info from `https://api.github.com/repos/faycalrafa/free-novel-reader-tts-android/releases/latest`; pick the asset named
   `app-release.apk`, keep `size`, `browser_download_url` and, when present, `digest` (`sha256:<hex>`). User-Agent `PhononVoices-Android`. Download to
   `cacheDir/bookreader.apk` in a process-wide scope, cancellable. Before installing check size, digest, package name `com.novelarrow.reader`, and
   that the signing certificates equal this app's own (both builds use one keystore); otherwise delete the file and fail. Install with
   `FileProvider` (`${applicationId}.fileprovider`, cache path) and `ACTION_VIEW`; without `canRequestPackageInstalls()` open
   `ACTION_MANAGE_UNKNOWN_APP_SOURCES` and continue on return.
6. `BookReaderButton` in `TopAppBar.actions` of `PhononScreen`, so it is visible on every tab: a filled tonal button with a book icon and "BookReader".
   Installed: launch intent. Missing: dialog "BookReader is not installed" with a sentence about what it is, the size, "Install" and
   "Not now"; the same dialog shows progress, cancel, errors and "Try again". Installed state is re-read on resume. Remove the
   "Open BookReader" button from `GuideCard`, which is now redundant.

**Do not touch**: `android-app/app/**`, `P/tools/**`, `P/build.gradle.kts` version (slice 12), voice names.

**Verification**

```bash
cd android-app && ./gradlew :phonon:testDebugUnitTest :phonon:assembleDebug
```

Pass when: exit 0; `StringsTest` proves equal keys and placeholders in both languages and that no `Text("`, `contentDescription = "` or `title = "` with
letters is left in `K/`.

**Line cap and boundaries**: `PhononScreen.kt` stays under 250. No code shared with `:app`. **Rollback**: `git checkout -- android-app/phonon`, delete new files.

## Slice 2 — Phonon: Studio tab

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `K/studio/TextPieces.kt` | create | `splitForSpeech(text, max = 400): List<String>` |
| `K/studio/WavWriter.kt` | create | `class WavWriter(file): Closeable` |
| `K/studio/Mp3.kt` | create | `encodeMp3(wav, mp3)` |
| `K/studio/StudioExport.kt` | create | `enum AudioFormat`, `sealed interface ExportState`, `object StudioExport` |
| `K/studio/AudioFiles.kt` | create | `saveToDownloads`, `shareIntent` |
| `K/ui/StudioTab.kt`, `K/ui/StudioControls.kt` | create | `StudioTab` |
| `K/ui/VoicePreview.kt`, `K/ui/PhononScreen.kt` | edit | `speak(text, voice, speed)`, tab order |
| `K/engine/PhononSettings.kt` | edit | `studioVoice`, `studioSpeed`, `studioFormat` |
| `P/build.gradle.kts`, `P/proguard-rules.pro`, `P/src/main/AndroidManifest.xml` | edit | jump3r, `WRITE_EXTERNAL_STORAGE` maxSdk 28 |
| `P/src/main/res/xml/file_paths.xml` | edit | `<cache-path name="studio" path="studio/" />` |
| both `strings.xml` | edit | studio texts |
| `P/src/test/java/com/novelarrow/phonon/studio/` | create | tests |

**Edit instructions**

1. `splitForSpeech`: paragraphs, then sentences ending in `. ! ? ؟ ۔ … 。 ！ ？` or line breaks, then `، ؛ , ;`, then spaces; never drops a character
   that is not white space; never cuts a surrogate pair.
2. `StudioExport.start(context, text, voice, speed, format)` runs in a process-wide scope so rotation does not stop it. It speaks each piece with
   `PhononEngine.speak` (voice through `VoiceCatalog.forText`), through one `SpeedAndPitch(speed, 1f)`, into `WavWriter` (16-bit, 24 kHz, mono, streamed, header
   sizes fixed on close), 200 ms of silence between paragraphs. MP3 through `implementation(libs.jump3r)` as in `B/data/export/Mp3Encoder.kt`, but a
   result that is missing or empty is a failure. States `Idle`, `Working(progress)`, `Done(file, name, seconds)`, `Failed(messageRes)`. Cancel stops within one
   piece and deletes the parts. Files live in `cacheDir/studio`; the folder is emptied when a new export starts.
   File name: the first words of the text, at most 40 characters, all letters of any script kept, `/ \ ? % * : | " < >` and control characters removed;
   fallback `Phonon`.
3. `saveToDownloads`: Android 10+ through `MediaStore.Downloads` in `Download/Phonon Voices` with `IS_PENDING`; older versions write there after the
   runtime permission. An existing name gets ` (2)`. `shareIntent` uses the `FileProvider` with a read grant and `audio/wav` or `audio/mpeg`.
4. `StudioTab`, tab order Voices, Studio, Languages, About (scrollable tab row if the labels do not fit): multi-line text field with Paste and Clear and a
   character count, text direction from content; voice row that opens a searchable list; speed slider 0.5 to 3.0 in steps of 0.05 with the value and a reset to 1x;
   Listen/Stop; WAV/MP3 segmented choice; buttons "Save to Downloads" and "Share". Either button makes the file first when text, voice, speed or format
   changed since the last one, showing progress and Cancel. The screen stays on while working. Empty text disables the buttons.
   Text survives rotation (`rememberSaveable` only under 50,000 characters; longer text is kept in `cacheDir`).
   Mostly Arabic text without an Arabic voice: a note with the button "Get the Arabic voice" to the Languages tab.
5. `VoicePreview.speak(text, voice, speed)` queues the pieces with `setSpeechRate`; stopping, leaving the tab and starting an export stop it.
6. jump3r: LGPL notice in the credits, `-dontwarn javax.sound.**`; the release build must encode.

**Do not touch**: `android-app/app/**`, `K/service/**`.

**Verification**

```bash
cd android-app && ./gradlew :phonon:testDebugUnitTest :phonon:assembleRelease
```

Pass when: exit 0; tests cover splitting (Arabic, long words, nothing lost), WAV header and length, MP3 of a synthetic tone, file names, and cancel.

**Line cap and boundaries**: every new file under 300 lines; `studio` does not import `ui`. **Rollback**: delete `K/studio`, revert the rest.

## Slice 3 — Book model and text formats

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `B/data/importer/Book.kt` | create | `BookChapter(title, paragraphs)`, `Book(title, author, language, chapters)`, `enum BookFormat`, `BookException(reason: Reason)` |
| `B/data/importer/BookFormats.kt` | create | `detect(name, mime, head: ByteArray): BookFormat?` |
| `B/data/importer/TextDecoding.kt` | create | `decode(bytes): String` |
| `B/data/importer/ChapterSplitter.kt` | create | `splitText`, `splitByHeadings` |
| `B/data/importer/ZipBook.kt` | create | bounded in-memory zip reading |
| `B/data/importer/EpubReader.kt`, `Fb2Reader.kt`, `DocxReader.kt`, `OdtReader.kt`, `RtfReader.kt`, `HtmlBookReader.kt`, `TextBookReader.kt` | create | `read(source, …): Book` |
| `BT/data/importer/` | create | one test class per reader |

**Edit instructions**

1. `Reason { UNSUPPORTED, LOCKED, PROTECTED, NO_TEXT, DAMAGED, TOO_LARGE, NO_SPACE, NOT_READABLE }`. Every reader takes a local `File` and `onProgress: (Float) -> Unit` and
   checks for cancellation through `ensureActive: () -> Unit`. Readers do not use Android classes except logging.
2. `detect`: signature first (`%PDF`, zip with `mimetype` epub / `word/document.xml` / `content.xml` / one `.fb2`, `BOOKMOBI` at 60, `{\rtf`), then extension, then MIME.
3. `decode`: BOM, strict UTF-8, UTF-16 without BOM by zero bytes, a declared charset in HTML/XML, else windows-1256 when the bytes decode there to mostly Arabic
   letters in plausible words, else windows-1252.
4. `EpubReader`: container.xml, OPF spine, titles from nav.xhtml or NCX. Chapters are the top-level toc entries; spine files between two entries belong to the
   earlier; a toc entry with a fragment splits the file at that id; without toc one chapter per spine file with its first heading.
   Skip nav, cover and empty files. `META-INF/encryption.xml` covering text content: `PROTECTED` (font obfuscation alone is fine).
5. `Fb2Reader`: top-level `section`s of the main `body`, notes left out; DOCX: `Heading1`/`Title` styles (also localized style ids through `styles.xml` outline level 0);
   ODT: `text:h` level 1; HTML: `h1`, else `h2`; RTF: text with `\u`, `\'xx` by `\ansicpg` and `\fcharset178`, paragraphs, tables and pictures ignored; Markdown `#`/`##`.
   Parse XML with Jsoup's XML parser: no external entities.
6. `splitText`: a heading is a line of at most 80 characters starting with Chapter, Part, Prologue, Epilogue, Chapitre, Partie, `الفصل`, `فصل`, `الباب`, `الجزء`,
   `المقدمة`, `الخاتمة` or `第…章`, with number or alone; at least 2 are needed. Otherwise parts of about 18,000 characters (10 pages) ending at a paragraph, named by
   number only: `title = ""`, which later becomes "Part N". Lines wrapped at a fixed width are joined.
7. `ZipBook`: at most 20,000 entries, 64 MB per entry and 400 MB in total read; more is `TOO_LARGE`. Paths are only keys, never files.

**Do not touch**: UI, repositories, build files.

**Verification**

```bash
cd android-app && ./gradlew :app:testDebugUnitTest --tests "com.novelarrow.reader.data.importer.*"
```

Pass when: exit 0, with tests per format built in the test itself, Arabic content in each, windows-1256 text, a protected EPUB, and a truncated file of each kind
giving `DAMAGED` or `NO_TEXT`, never another exception.

**Line cap and boundaries**: each file under 300. `importer` imports neither `ui` nor `playback`. **Rollback**: delete `data/importer`.

## Slice 4 — PDF and MOBI

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `android-app/gradle/libs.versions.toml`, `android-app/app/build.gradle.kts` | edit | `pdfboxAndroid = "2.0.27.0"`, `com.tom-roush:pdfbox-android` |
| `android-app/app/proguard-rules.pro` | edit | rules PDFBox needs, each with a reason |
| `B/data/importer/PdfReader.kt` | create | opening, chapters |
| `B/data/importer/PdfPageText.kt` | create | lines of a page |
| `B/data/importer/PdfParagraphs.kt` | create | pure: lines to paragraphs |
| `B/data/importer/PdfOutline.kt` | create | `chapterRanges(entries, pageCount): List<PageRange>` pure |
| `B/data/importer/MobiReader.kt`, `MobiDecompress.kt` | create | PalmDOC, HUFF/CDIC, KF8 |
| `android-app/app/src/test/resources/books/*.pdf`, `BT/data/importer/Pdf*Test.kt`, `MobiReaderTest.kt` | create | fixtures and tests |

**Edit instructions**

1. `PDFBoxResourceLoader.init(context)` once. Load with `MemoryUsageSetting.setupTempFileOnly()` in a cache folder that is deleted afterwards. Password needed:
   `LOCKED`. Encrypted with an empty password: read. `OutOfMemoryError` becomes `TOO_LARGE`.
2. `PdfOutline`: entries (title, page index); one root with children uses the children; sorted by page; same page merged with ` · `; fewer than 2 distinct pages is
   unusable. Pages before the first entry are their own chapter when they have text. Unusable outline: 10 pages per chapter
   (`PAGES_PER_CHAPTER = 10`), title "" with first and last page kept for the name "Pages 11-20".
3. `PdfPageText` extends `PDFTextStripper` with `sortByPosition = true` and gives lines with text, left, right, top, height and font size. Arabic must come out in reading
   order with base letters, not presentation forms (NFKC only on U+FB50-FDFF and U+FE70-FEFF). Two columns: read column by column when a page has a clear gutter.
4. `PdfParagraphs`: drop lines at the top or bottom that repeat on at least a third of the pages (digits ignored) and lone page numbers (also Arabic digits).
   A new paragraph starts at a larger gap, an indent (from the right for Arabic), a short previous line that ends a sentence, or a clearly larger font. Join a trailing
   hyphen with a lower-case next line. A paragraph may continue on the next page.
5. A document with under 20 letters in total is `NO_TEXT`; the message for it says that scanned books cannot be read.
6. Fixtures: make small PDFs with `google-chrome --headless --print-to-pdf` from HTML in the scratchpad: English with outline (`--generate-pdf-document-outline`, 6
   chapters), Arabic with outline, Arabic 25 pages without outline, and one image only. Each under 200 KB; commit only the PDFs. Tests run under Robolectric.
   Assert exact chapter titles and at least one exact Arabic sentence.
7. MOBI: PalmDB records, compression 1, 2 and 17480, encodings 1252 and 65001, trailing bytes, EXTH title/author/language; encryption not 0 is `PROTECTED`. Combined files use the
   KF8 part. Chapters by `mbp:pagebreak`, else headings, else `splitText`.

**Do not touch**: UI, repositories.

**Verification**

```bash
cd android-app && ./gradlew :app:testDebugUnitTest --tests "com.novelarrow.reader.data.importer.*" && ./gradlew :app:assembleRelease
```

Pass when: exit 0 for both; report the size of the release APK before and after.

**Line cap and boundaries**: each file under 350. **Rollback**: delete the files, revert the build files.

## Slice 5 — Import flow and entry points

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `B/data/importer/BookImporter.kt` | create | `suspend fun import(uri, name, mime, onProgress): Novel` |
| `B/data/importer/BookImports.kt` | create | `object BookImports`, `ImportState` |
| `B/data/browser/WebNovelDownloader.kt` | edit | `generateCleanChapterHtml(language)`, `saveChapterFile` |
| `B/data/repository/NovelDeduplicator.kt` | edit | `generateCanonicalChapterId` |
| `B/data/repository/LibraryRepository.kt` | edit | `suspend fun addImportedBook(title): Novel?` |
| `B/ui/importer/BookImportHost.kt` | create | picker and progress dialog |
| `B/MainActivity.kt`, `B/AppNavHost.kt`, `B/ui/reader/ReaderScreen.kt`, `B/ui/reader/ReaderEmptyState.kt`, `B/ui/reader/components/ReaderDrawerContent.kt`, `ReaderNovelsTab.kt` | edit | "Open a book" |
| `android-app/app/src/main/AndroidManifest.xml` | edit | `VIEW`, `SEND`, `SEND_MULTIPLE` filters |
| `BT/data/importer/BookImporterTest.kt`, `BT/data/repository/ArabicChapterIdTest.kt` | create | tests |

**Edit instructions**

1. `BookImporter`: copy the content to a cache file (limit 500 MB), detect, read completely, and only then write, so a cancelled or failed import leaves no novel.
   Title: metadata title when it is meaningful (not blank, not "Untitled", not a file path or "Microsoft Word - …"), else the file name without extension.
   `sanitizeFileName`, at most 80 characters. If a folder or novel with that name exists, append ` (2)`, ` (3)`.
2. One file per chapter named `0001 - <chapter title>.html` (number padded to 4, title at most 80 characters and sanitized; without title "Part 1" or "Pages 1-10"; Arabic
   books use "الجزء 1" and "الصفحات 1-10"). Content from `generateCleanChapterHtml`, the clean format of downloads. New optional parameter `language: String? = null`: Arabic,
   or null with mostly Arabic text, writes `<html lang="ar" dir="rtl">`; every other output stays byte for byte as today (keep a test for it).
   Write through a new public `saveChapterFile(context, novelTitle, fileName, html)` that uses the existing private writer, so the copies are those of a download.
   If a write fails, delete what was written and throw `NO_SPACE` or `NOT_READABLE`.
3. `addImportedBook` calls the handler's `commitBatch(title)` and returns the stored novel. A later library scan must keep the same novel, order, titles, ids and progress.
4. `generateCanonicalChapterId`: when the name has letters or digits outside ASCII, append `_` and 8 hex digits of its SHA-256, so equally long Arabic names differ.
   Names in ASCII give the same id as today. Chapters already stored keep their id and progress: prove it with tests for the web scan, folder scan and `commitBatch`.
5. `BookImports`: process-wide scope, `StateFlow<ImportState>` (`Idle`, `Working(name, progress, index, count)`, `Done(novelId, chapters)`, `Failed(reason, name)`), queue for several files, cancel.
   Take the URI permission while the activity is alive: open the stream before returning from `start`.
6. `BookImportHost`: `OpenMultipleDocuments` with the MIME types plus `application/octet-stream`; progress dialog with name, bar and Cancel; a message per `Reason`.
   On `Done` select the novel and go to `AppScreen.READER`. Buttons: book-plus icon in the drawer header, a full-width "Open a book" at the top of the library tab, and the first
   button of `EmptyState` with the text "PDF, EPUB, Word, text and more".
7. Manifest: `VIEW` (content scheme, listed MIME types, plus `application/octet-stream` by path suffix), `SEND`/`SEND_MULTIPLE` with `EXTRA_STREAM`. `text/plain` shared
   with `EXTRA_TEXT` keeps today's behaviour; with `EXTRA_STREAM` it is a book. After handling, clear the intent so rotation does not import again.

**Do not touch**: frozen HTML code, download range logic, Room schema.

**Verification**

```bash
cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Pass when: exit 0 with all earlier tests unchanged.

**Line cap and boundaries**: `MainActivity.kt`, `WebNovelDownloader.kt` and `ReaderDrawerContent.kt` stay under 500; new logic goes to the new files. **Rollback**: revert the listed files.

## Slice 6 — Arabic reading and speech

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `B/util/TextDirection.kt` | create | `isRtl(text)`, `mostlyArabic(text)` |
| `B/theme/ArabicFont.kt`, `BR/font/noto_kufi_arabic_regular.ttf`, `noto_kufi_arabic_bold.ttf`, `android-app/app/src/main/assets/licenses/noto-kufi-arabic.txt` | create | `ArabicFontFamily` |
| `B/ui/reader/ReaderContentView.kt`, `B/ui/browser/BrowserReaderView.kt`, `B/car/ui/CarReaderPage.kt` | edit | paragraph direction, font, marker side |
| `B/playback/AutoParagraphArtworkRenderer.kt` | edit | direction and typeface of the drawn text |
| `B/data/parser/SentenceSplitter.kt`, `B/playback/SpeechTextChunker.kt`, `B/data/export/SpeechFileSynthesizer.kt`, `B/data/parser/HtmlContentExtractor.kt` | edit | Arabic sentence ends |
| `B/data/export/AudioExportEngine.kt`, `B/data/export/FileFusionManager.kt` | edit | `sanitizeFilename` |
| `B/data/repository/ChapterFileOperations.kt` | edit | `readChapterContent` through `TextDecoding.decode` |
| `BT/…` | create / edit | tests |

**Edit instructions**

1. Reading paragraphs use `TextDirection.Content` and fill the width, so an Arabic paragraph starts at the right also in the English interface. The gutter with check mark and
   marker is on the start side of that paragraph's own direction. Arabic paragraphs use `ArabicFontFamily`, line height 1.9 x size; headings bold.
2. Sentence ends also `؟`, `۔` and `…`; `؛` and `،` only as places to cut text that is too long. Numbers like `3.14` stay whole. Existing results for Latin and Chinese do not change.
3. `sanitizeFilename` keeps letters, marks and digits of every script and replaces only characters that file systems refuse. ASCII results stay as today.
4. `readChapterContent` decodes bytes with `TextDecoding.decode`; UTF-8 files give the same text as before.
   First edit `B/data/importer/TextDecoding.kt`: a file with valid multi-byte UTF-8 sequences and only a few malformed ones (at most 1 per 50 valid) is UTF-8
   with replacement characters, not windows-1256: UTF-8 Arabic read as windows-1256 also looks like Arabic letters. Test an Arabic UTF-8 text with one damaged byte.
5. The media card text and its fallback use the Arabic typeface when mostly Arabic.

**Do not touch**: `TtsManager`, voice choice, `WebScriptInjector.kt`.

**Verification**

```bash
cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Pass when: exit 0; new tests for each splitter with Arabic, for file names, for windows-1256 chapters.

**Line cap and boundaries**: `util` stays free of Compose. **Rollback**: revert.

## Slice 6b — One entry per novel, clean names

Found on the emulator after slice 6. After importing "X", the library shows it twice: `web_novel_X` (files in the app folder, copies in public Downloads) and
`folder_<hash>` with `rootTreeUri = file:///storage/emulated/0/Download/novelreader`. That public folder was linked by
`checkAndImportDefaultDownloadFolderOnFirstLaunch`, and both `WebNovelDownloadHandler.scanDownloadedWebNovelsWithDelta` and
`RootDirectoryScanner.scanRootDirectoryWithDelta` list it. Downloaded novels have the same fault. Chapter names show as `0001 - الفصل الأول_ القرية`.

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `B/data/repository/RootDirectoryScanner.kt`, `B/data/repository/LibraryRefreshScanner.kt`, `B/data/repository/WebNovelDownloadHandler.kt` | edit | scan of a NovelReader root |
| `B/data/repository/TwinNovelMerger.kt` | create | pure merge of a pair |
| `B/data/repository/LibraryRepository.kt`, `B/ui/reader/delegate/ReaderConfigBackupDelegate.kt` | edit if needed | first launch |
| `B/data/importer/BookImporter.kt` | edit | chapter file name |
| `B/data/model/Models.kt` | edit | `Chapter.displayTitle` |
| the places that show a chapter title: `B/ui/reader/**`, `B/ui/archive/*.kt`, `B/playback/*.kt`, `B/car/ui/*.kt`, `B/ui/studio/*.kt`, `B/data/export/*.kt` | edit | use `displayTitle` for display only |
| `BT/data/repository/TwinNovelTest.kt`, `BT/data/model/DisplayTitleTest.kt` | create | tests |

**Edit instructions**

1. A subfolder of a local root that is one of `BackupRestoreManager.getNovelReaderRoots` (compare with `FileIdentityDeduplicator.identityKey`) belongs to the web scan. The root scan must not
   create a second novel for it: when a novel with the same normalized title has chapters under any NovelReader root, or was created by the web scan, that novel is the one. Folders the user linked
   elsewhere, also with the same title, stay separate novels as today.
2. Pairs already stored are joined once, at the next scan, inside `dbMutex`: same normalized title, one `folder_` entry whose root is a NovelReader root, one `web_novel_` entry, and every
   chapter of the folder entry has a chapter with the same file name in the other. Keep the entry with the later `lastUpdated` position; chapter progress is the larger of both, completed if either is.
   Archived only if both are. `lastActiveNovelId` follows the kept id. Only database rows are removed, never files. If the condition is not met, leave both.
3. `BookImporter`: `:` in a chapter title becomes ` -` in the file name instead of `_`.
4. `Chapter.displayTitle`: the title without a leading `^\d{4} - ` when something is left. Matching, progress files, ids, sorting, media ids and stored titles keep using `title`.

**Do not touch**: file layout on disk, Room schema, `.progress.json` format.

**Verification**: `cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleDebug`. Pass when: exit 0; tests cover a new import followed by a full refresh with the public root linked (one entry),
joining an old pair with different progress, an active novel that is the removed one, and a same-title folder elsewhere that stays.

**Line cap and boundaries**: `RootDirectoryScanner.kt` and `WebNovelDownloadHandler.kt` are near 500: new logic goes to the new file. **Rollback**: revert.

## Slice 7 — Language setting, font, settings screens

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `B/util/AppLanguage.kt` | create | `UiLanguage`, `AppLanguage` as in slice 1 |
| `B/util/AppText.kt` | create | `AppText.get(id, vararg)`, `AppText.plural(id, count, vararg)` |
| `B/ReaderApplication.kt`, `B/MainActivity.kt`, `B/ui/browser/DocumentationActivity.kt` | edit | start, `attachBaseContext` |
| `B/theme/Theme.kt`, `B/theme/Type.kt` | edit | Arabic typography |
| `B/ui/settings/*.kt` | edit | all texts; language card in `GlobalSettingsScreen` |
| `B/data/model/Models.kt` and users of its labels | edit | enum `label` becomes `@StringRes labelRes` |
| `BR/values/strings_settings.xml`, `strings_common.xml`, `strings_model.xml` and `BR/values-ar/` with the same names | create | texts |
| `BT/util/UiTextTest.kt`, `BT/util/AppLanguageTest.kt` | create | parity and hard-coded text check |

**Edit instructions**

0. `B/data/repository/TwinNovelMerger.kt` (`joinPairs`, `merge`) and `BT/data/repository/TwinNovelTest.kt`: when one of the pair is `lastActiveNovelId`, that entry is the kept one, whatever
   `lastUpdated` says, because the reader may have it open and saves progress under its id. Chapter progress stays the larger of both. Add a test for each side being active.
1. `AppLanguage` as in slice 1 step 1, stored under `ui_language` in the preferences `novel_reader_prefs` (readable before `onCreate`). `AppText` holds a localized application context,
   rebuilt by `AppLanguage.set`, for texts made in ViewModels, services, notifications and data classes. Before the application starts it falls back to `ReaderApplication` or, in plain unit
   tests without resources, returns an empty text instead of crashing. Composables use `stringResource`/`pluralStringResource` only.
2. Changing the language: save, refresh `AppText`, update notifications and tile, `recreate()` the activity. The browser's pages survive (`BrowserSession`).
3. Typography in Arabic as in slice 1 step 3, from `ArabicFontFamily`. Fixed `letterSpacing` and `lineHeight` overrides in screens must not cut Arabic letters: prefer the style's values.
4. Resource names: `<area>_<what>`, lower case. Reuse `common_*` for Cancel, Close, Save, Delete, Share and similar. Whole sentences with placeholders `%1$s`, never pieces joined in code.
   Counts are `<plurals>` with six Arabic forms. Upper-case section titles stay upper case in English only.
5. Mirroring: `Icons.AutoMirrored` for arrows, lists and send; `start`/`end` instead of left/right; swipes and drags follow the layout direction. Media control rows, code, addresses, selectors and
   version numbers stay left to right (`CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr)` or `TextDirection.Ltr`).
6. Stored or compared texts are never translated: preference values, rule names saved by the app, database text, log lines, notification channel ids.
7. `UiTextTest`: same keys, same placeholders and all plural forms in both languages; Arabic values contain Arabic letters unless listed in `NAMES`; and for every package in `DONE` no Kotlin
   string literal with letters is passed to `Text`, `contentDescription`, `label`, `title`, `placeholder`, `Toast.makeText`, `toastMessage` or a notification builder. `DONE` starts with `ui/settings`, `theme`, `data/model`.

**Do not touch**: other `ui` packages (later slices), behaviour of any setting.

**Verification**

```bash
cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Pass when: exit 0. Tests that compared English labels are changed to compare the resource, not removed.

**Line cap and boundaries**: files at the cap are split by component. `data.model` may import `R` and `androidx.annotation`. **Rollback**: revert.

## Slice 8 — Arabic: reader, dialogs, onboarding

**Files**: `B/ui/reader/**`, `B/ui/common/*.kt`, `B/ui/importer/*.kt`, `B/ui/onboarding/*.kt`, `B/ui/ambient/*.kt`, `B/MainActivity.kt`, `B/GlobalAppDialogs.kt`, `B/UpdateDialogs.kt`, `B/IncomingShareDialogs.kt`,
`B/AppNavHost.kt`, `B/ReaderApplication.kt`, `B/data/importer/*.kt` (messages only); create `strings_reader.xml`, `strings_dialogs.xml`, `strings_onboarding.xml` in `BR/values/` and `BR/values-ar/`; edit `BT/util/UiTextTest.kt` (`DONE`).

**Edit instructions**: apply slice 7 steps 3 to 6 to every visible text, including delegates and ViewModels through `AppText`. `TtsDock` transport buttons stay left to right; the progress line of a chapter follows the
layout. The sample novel stays English. Titles of novels and chapters keep their own direction (`TextDirection.Content`, `TextAlign.Start`).

**Do not touch**: `ui/common/code` (slice 9), behaviour.

**Verification**: `cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleDebug`. Pass when: exit 0 with these packages in `DONE`.

**Line cap and boundaries**: 500; split by component when a file passes it. **Rollback**: revert.

## Slice 9 — Arabic: browser and code editor

**Files**: `B/ui/browser/**` except `DocumentationScreen.kt` content, `B/ui/common/code/*.kt`, `B/browser/engine/WebContentExtractor.kt` (visible messages only); create `strings_browser.xml`, `strings_browser_tools.xml`,
`strings_code.xml` in both folders; edit `UiTextTest.kt`.

**Edit instructions**: as slice 8. Address bar, code, selectors and script names are left to right. Text that page scripts show inside web pages: pass translated text from Kotlin where the message is built in Kotlin;
JavaScript templates stay English. Toolbar button names stored in settings are translated when shown, by their id.

**Do not touch**: `WebScriptInjector.kt`, `DefaultUserscriptTemplates.kt`, download logic.

**Verification**: `cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleDebug`. Pass when: exit 0 with these packages in `DONE`.

**Line cap and boundaries**: 500. **Rollback**: revert.

## Slice 10 — Arabic: studio, playback, car, data

**Files**: `B/ui/studio/*.kt`, `B/ui/archive/*.kt`, `B/playback/*.kt`, `B/car/**`, `B/data/**` (visible messages only), `BR/layout/*.xml`, `BR/values/strings.xml`, the manifest (labels); create `strings_studio.xml`, `strings_playback.xml`, `strings_car.xml`,
`strings_data.xml` in both folders; edit `UiTextTest.kt`.

**Edit instructions**

1. As slice 8. Notification channel names are updated on language change by creating the channel again with the same id. Media session command labels, tile, Android Auto browse titles and voice sample texts included.
2. The car session's pages are shown on another display: give their `ComposeView` a context from `AppLanguage` so direction and texts match.
3. Errors shown to the user get translated text; the exception text goes to the log, or after the translated sentence when it helps.
4. Media ids, custom action names and stored titles stay unchanged.

**Do not touch**: playback behaviour, media ids, database.

**Verification**: `cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleDebug`. Pass when: exit 0 with these packages in `DONE`.

**Line cap and boundaries**: 500. **Rollback**: revert.

## Slice 11 — Arabic: about, history, guide, gate

**Files**: `B/ui/about/*.kt`, `B/ui/browser/DocumentationScreen.kt`, `B/ui/browser/DocumentationActivity.kt`, `BR/raw/api_docs.md`, `BR/raw-ar/api_docs.md` (create), `B/util/*.kt`; create `strings_about.xml`,
`strings_history.xml`, `strings_history_old.xml` in both folders; edit `UiTextTest.kt`.

**Edit instructions**

1. `ReleaseItem(version, date, @StringRes title, @ArrayRes changes)`; every release in both languages. Add v5.3.0 (2026-12-23) at the top: open PDF, EPUB, Word and other books as novels with chapters; the app in Arabic with
   its own font and right to left layout; better Arabic reading; Phonon Voices has a studio.
2. `api_docs.md` in Arabic with code, function names and code blocks unchanged; prose right to left, code left to right.
3. Remove `DONE` from `UiTextTest`: the check now covers all of `B/`, with a short `ALLOWED` list of file and text, each with its reason. Fix whatever it finds.
4. Dev Logs: controls translated, log lines not.
5. Look through all `values-ar` files once as a reader: wrong gender or number, literal translation, different words for one thing. Use the glossary.

**Do not touch**: log messages.

**Verification**: `cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleRelease`. Pass when: exit 0 without `DONE`.

**Line cap and boundaries**: XML files split before 500 lines. **Rollback**: revert.

## Slice 12 — Versions and docs

**Files**: the three version sources of BookReader, `P/build.gradle.kts`, `.github/workflows/release.yml`, `icm/_rules/11-stack-adapters.md`, `icm/docs/history.md`, `icm/docs/features/` (`book-import.md`, `arabic-and-languages.md` new; `CONTEXT.md`, `phonon-voices.md`, `reader-view.md`,
`settings-and-themes.md`, `chapter-parsing-and-filters.md`, `onboarding-and-sharing.md` edited), `android-app/CONTEXT.md`, `android-app/phonon/CONTEXT.md`.

**Edit instructions**

1. BookReader `versionCode = 68`, `5.3.0`; Phonon `versionCode = 2`, `versionName = "1.1.0"`; release name and notes in `release.yml` in plain words.
2. `icm/_rules/11-stack-adapters.md`: versions, PDFBox, locales "English and Arabic UI", where texts live, supported book formats.
3. Feature pages in the shape of the existing ones. Rule for the future: every new text goes to both languages; `UiTextTest` checks it.

4. Phonon polish, seen on the emulator (`K/ui/StudioTab.kt`, `K/ui/StudioControls.kt`, `K/theme/Type.kt`, both `strings.xml`): the speed slider without tick marks (still in steps of 0.05); the
   labels of the outlined voice and Listen buttons in `onSurface`, because grey looks disabled; "Save to Downloads" and "Share" equally high with centred text, and one line in Arabic
   (`حفظ في التنزيلات`, below each other if they do not fit); in Arabic `bodySmall` and `labelSmall` one sp larger, because the thin small letters are hard to read. The same sizes in
   `B/theme/Type.kt`. In `K/ui/BookReaderButton.kt`, when `open` returns false for the launch intent, show the install dialog instead of doing nothing.

**Do not touch**: `README.md` (the orchestrator adds it with the screenshots), other Kotlin code than the version fallback and step 4.

**Verification**

```bash
cd android-app && ./gradlew :app:testDebugUnitTest :phonon:testDebugUnitTest :app:assembleRelease :phonon:assembleRelease && cd ..
python3 -I android-app/phonon/tools/release_plan.py --self-test
python3 -I icm/_tools/links.py && python3 -I icm/_tools/check_caps.py --skip assets --skip source && python3 -I icm/_tools/check_icm.py
```

Pass when: all exit 0.

**Line cap and boundaries**: docs caps of `icm/_rules/07`. **Rollback**: revert.

## Slice 13 — Web pages with hidden parts

Cause, confirmed on the emulator with `https://shamela.ws/book/158/16` and default settings: `WebContentExtractor.buildContentExtractionScript` takes the first candidate with 2 `p` elements. On that site `#content` is a
tab inside a hidden search dialog; every paragraph in it is invisible, so nothing is left. The text is in `article.paper > div.nass > p`.

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `B/browser/engine/WebContentExtractor.kt` | edit | `buildContentExtractionScript`, `buildRawHtmlExtractionScript` |
| `B/browser/engine/WebScriptInjector.kt` | edit | `getNextEl`, `getPrevEl`, `resolveNextElement` |
| `B/ui/browser/BrowserTopBar.kt`, `B/ui/browser/BrowserOverflowMenu.kt` | edit | shown names of the built-in script's toolbar buttons |
| `BT/browser/engine/ContentExtractionScriptTest.kt` | create | runs the script |

**Edit instructions**

1. The script extracts from each container in order and keeps the first that gives readable paragraphs: the user's selectors, then the built-in candidates, then `document.body`. For each selector look at all matches
   (`querySelectorAll`, at most 10), not only the first. An element without a visible box (`getClientRects().length === 0`, `display: none` or `visibility: hidden` on it or an ancestor) is passed over.
   A built-in candidate still needs 2 `p` elements and, new, at least 2 kept paragraphs or 200 kept characters. A user's selector needs 1 kept paragraph. `matchedContainerSelector`, `containerFilteredChars` and
   `ignoredSelectorStats` belong to the container that was kept; reset the statistics between attempts. If the page's first good container is the same as before, the result is the same as before.
2. The same order and visibility check in `buildRawHtmlExtractionScript`.
3. `navRegex` also drops lines that are only `التالي`, `التالية`, `السابق`, `السابقة`, `الفصل|الصفحة` + one of these, `الفهرس`.
4. Next and previous page, in both files: links and buttons whose text, `title` or `aria-label` is exactly one of `التالي`, `التالية`, `الفصل التالي`, `الصفحة التالية`, `الجزء التالي` (previous: `السابق`, `السابقة`,
   `الفصل السابق`, `الصفحة السابقة`, `الجزء السابق`), after the present selectors and before the present text search. English results do not change. `isCandidateValidNext` still decides.
5. The toolbar button of the built-in downloader script shows "Batch Download Loop" in Arabic too: show the translated text for that script's known button titles, by script and title; the script stays as it is.
6. Test: the script needs a DOM with layout. Run it with `google-chrome --headless --dump-dom` only while developing, on a small page with a hidden `#content` and a visible `article`, and on
   `/tmp/claude-1000/s/126911629803/scratchpad/sham/p.html` (a saved copy of the page; do not commit it). The committed unit test checks the generated script text: order of attempts, visibility check, Arabic words.

**Do not touch**: `DefaultUserscriptTemplates.kt`, download loop logic, stored settings and their defaults.

**Verification**: `cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleDebug`. Pass when: exit 0, and the headless run gives the article's paragraphs for both pages and `…/book/158/17` as next address.

**Line cap and boundaries**: `WebContentExtractor.kt` under 500; `WebScriptInjector.kt` has a cap exception. **Rollback**: revert.

## Slice 14 — Folder button menu, archives

**Files and symbols**

| Path | Action | Symbols |
|---|---|---|
| `B/ui/importer/AddToLibraryDialog.kt` | create | `AddToLibraryDialog(onBook, onArchive, onFolder, onDismiss)` |
| `B/ui/importer/BookImportHost.kt`, `B/MainActivity.kt`, `B/AppNavHost.kt` | edit | picker for archives, dialog state |
| `B/ui/reader/components/ReaderDrawerContent.kt`, `ReaderNovelsTab.kt`, `B/ui/reader/ReaderEmptyState.kt`, `B/ui/reader/ReaderScreen.kt` | edit | buttons |
| `B/data/importer/ArchiveReader.kt`, `B/data/importer/TarReader.kt` | create | contents of an archive |
| `B/data/importer/BookFormats.kt`, `Book.kt`, `BookImporter.kt`, `BookImports.kt` | edit | `ARCHIVE`, several novels from one file |
| `strings_dialogs.xml`, `strings_reader.xml` in both languages, the manifest | edit | texts, MIME types |
| `BT/data/importer/ArchiveReaderTest.kt` | create | tests |
| `B/ui/about/ReleaseHistory.kt` resources `strings_history.xml`, `icm/docs/features/book-import.md`, `icm/docs/features/browser-and-reader-mode.md`, `.github/workflows/release.yml` | edit | what is new |

**Edit instructions**

1. The folder button in the drawer header (`common`/`reader` text "Add to library" / "إضافة إلى المكتبة") opens `AddToLibraryDialog` with three rows, each with icon, title and one line:
   "Book" / "كتاب" (PDF, EPUB, Word, text and more), "ZIP or GZ archive" / "أرشيف ZIP أو GZ" (books or folders of chapters), "Folder" / "مجلد" (every subfolder becomes a novel). The folder row calls today's
   `folderPickerLauncher`. Remove the "Open a book" button of the library tab and the separate book icon in the header (five icons remain, at their old size). `EmptyState`: one primary button "Add to library" that opens
   the same dialog, instead of "Open a book" and "Set root folder"; adapt its description. Browser and sample buttons stay.
2. Archives open with `OpenMultipleDocuments`: `application/zip`, `application/x-zip-compressed`, `application/gzip`, `application/x-gzip`, `application/x-tar`, `application/x-compressed-tar`, `application/octet-stream`.
   An archive chosen in the book picker or shared from another app works too. Add the ZIP and GZIP types to the manifest filters (`VIEW`, `SEND`, `SEND_MULTIPLE`).
3. `detect`: a zip that is none of the book formats, gzip (`1F 8B`) and tar (`ustar` at 257) are `ARCHIVE`. A `.gz` of one file is that file (name from the gzip header or without `.gz`), and is detected again; of a tar it is an archive.
4. `ArchiveReader`: entries starting with `.` or in `__MACOSX` are ignored. PDF, EPUB, MOBI, FB2, DOCX, ODT and RTF files are books, one novel each. Chapter files (html, htm, xhtml, txt, md) are grouped by their folder: two or
   more in one folder are one novel, titled by the folder, or by the archive's name at the top level; every file is one chapter in `NaturalOrderComparator` order. One alone in its folder is a book of its own through its reader.
   HTML chapter files keep their HTML as it is (they may be files BookReader made, also frozen pages) and their name; text and Markdown are written in the clean format. No archive inside an archive.
5. Names: UTF-8, and when that is invalid or the zip has no UTF-8 flag and the bytes are not valid UTF-8, windows-1256 if it gives Arabic letters, else CP437. Entry names are used only through `sanitizeFileName`, never as paths.
6. Limits: 20,000 entries, 500 MB per entry, 2 GB in total, and stop when more comes out than the free space less 100 MB; copy one book at a time to the cache and delete it after. More is `TOO_LARGE`.
   Encrypted entries: `LOCKED`. Nothing to read: `NO_TEXT` with a message for archives. One bad file does not stop the others; its message comes at the end.
7. Titles, uniqueness, writing and clean-up are those of `BookImporter`. The dialog shows which of how many novels is being added. `Done` opens the first novel. Cancel keeps novels already complete and removes the unfinished one.
8. A novel exported by BookReader as ZIP (`FileFusionManager`) must come back with the same chapters and order: test it.
9a. `B/ui/browser/BrowserReorderButtonsScreen.kt`: use the same translated name for the built-in script's buttons as `BrowserTopBar.kt` does since slice 13.
9b. `release.yml` and docs must no longer mention an "Open a book" button in the library: it is the folder button now. Check `icm/docs/features/onboarding-and-sharing.md`, `reader-view.md` and
   the onboarding texts for the old entry points.
9. What is new, in both languages: the folder button also opens books and ZIP or GZ files; pages such as shamela.ws are read. The same in the release notes of `release.yml`.

**Do not touch**: `RootDirectoryScanner.kt`, the folder import itself, Room schema.

**Verification**

```bash
cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleRelease && cd ..
python3 -I icm/_tools/links.py && python3 -I icm/_tools/check_caps.py --skip assets --skip source && python3 -I icm/_tools/check_icm.py
```

Pass when: all exit 0; tests cover zip with two books and two chapter folders, tar.gz, gz of one text, Arabic names in windows-1256, a path like `../../x.html`, password, limits, and the round trip of step 8.

**Line cap and boundaries**: each file under 500; new logic in the new files. **Rollback**: revert.

## Final gated step (irreversible — fresh explicit approval required)

- [ ] Push to `origin/main`, which publishes BookReader 5.3.0 and Phonon Voices 1.1.0 — approved by the user on 2026-12-24 ("publish it again")

## Risks

- PDF text order differs between files; fixtures cover two producers at most. Real books may still show odd paragraph breaks.
- About 1,300 texts move to resources: a wrong placeholder crashes at run time, so `UiTextTest` compares them.
- R8 can remove what PDFBox and jump3r reach by name; both are checked in release builds.
