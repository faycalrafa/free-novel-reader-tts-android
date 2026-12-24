# Book import

## What it does

Turns a book file into a novel of the library, with one file per chapter. Accepted: PDF, EPUB, FB2 (also zipped),
MOBI, AZW, AZW3, DOCX, ODT, RTF, TXT, Markdown and HTML, and ZIP, GZ and TAR.GZ archives of them. It starts from the
folder button of the library drawer or "Add to library" in the empty reader, which ask for a book, an archive or a
folder, or from another app with "Open with" or "Share". Scanned, locked and copy-protected files are refused.
Adding a folder is the older scan, see [`library-and-progress.md`](library-and-progress.md).

## How it works

**Queue.** `BookImports` opens every address at once, because the read right may end with the calling activity, then
imports one book after the other in its own scope. Leaving the screen does not stop it. `BookImportHost` shows the
progress and the results, and opens the first imported book.

**Reading.** `BookImporter` copies the file into the cache (500 MB at most). `BookFormats` tells the format from the
first bytes, then the name, then the MIME type. The reader of that format returns a `Book` of titled paragraphs.

**Archives.** `ArchiveReader` lists a zip or tar; a GZ of one file is that file. Each book in it becomes a novel, and
so does each folder with two or more HTML, text or Markdown files, one chapter per file in natural order. Files on the
top level are named after the archive. HTML chapters are stored as they are, so a novel exported as ZIP comes back
unchanged. One entry at a time is unpacked to the cache. A bad file does not stop the others; the messages come at the
end, one for each reason. Archives inside archives are ignored.

**Chapters.** A PDF with an outline gives one chapter per top-level entry; without a usable one, 10 pages make a
chapter. Repeated page headers and footers are left out. Other formats use their own chapters or headings. Text
without headings (English, French, Arabic and Chinese ones are known) is cut into parts of about 10 pages.

**Storing.** Chapters are written as clean HTML, like downloaded novels, never as frozen pages. A taken title gets a
number: "Title (2)". `LibraryRepository.withoutScans` keeps library scans away from a half-written book. A cancelled
or failed import removes what it wrote.

## Key files

| File | Job |
|---|---|
| `data/importer/BookImports.kt` | Queue, state and results |
| `data/importer/BookImporter.kt` | Copy, read, store, clean up; `BookNames` |
| `data/importer/BookFormats.kt`, `data/importer/Book.kt` | Format detection, result and failure types |
| `data/importer/ArchiveReader.kt`, `data/importer/TarReader.kt` | Contents, names and limits of archives |
| `data/importer/ChapterSplitter.kt` | Headings and parts |
| `data/importer/PdfReader.kt` and the other `Pdf*` files | PDF text, paragraphs, outline |
| `data/importer/*Reader.kt`, `data/importer/ZipBook.kt` | The other formats |
| `ui/importer/AddToLibraryDialog.kt` | Choice of book, archive or folder |
| `ui/importer/BookImportHost.kt` | Pickers, progress and messages |

## Settings and stored data

No settings. The novel is stored like a downloaded one, see [`library-and-progress.md`](library-and-progress.md):
in the app's `NovelReader` folder with a copy in `Download/NovelReader/`. The cache copy is deleted after reading.

## Invariants

- Only `content://` addresses of other apps are opened. Another app must not get BookReader to copy its own files.
- Zip based book formats have limits on size and number of entries, and nothing is unpacked to disk.
- Archives: 20,000 entries, 500 MB per entry, 2 GB in total, and 100 MB of storage stay free (`ArchiveLimits`). The real
  bytes are counted, not only the sizes the archive names.
- Paths in an archive are only keys. File names go through `sanitizeFileName` and never leave the novel's folder.
- Chapter names that the library would mix up or sort in another way get a number in front (`archiveChapterFiles`).
- Only `BookException` and cancellation leave a reader; every reason has its own message.
- File and parsing work never runs on the main thread. Only opening the address does, to keep the read right.
- PDFBox is partly reached by name: keep its rules in `android-app/app/proguard-rules.pro`.
- Chapters start at whole pages. Drop capitals and poetry in two columns can come out in the wrong order.

## Tests

`data/importer/`: one test per reader, `BookImporterTest.kt`, `ArchiveReaderTest.kt`, `BookFormatsTest.kt`, `ChapterSplitterTest.kt`.
PDF fixtures are in `android-app/app/src/test/resources/books/`.

## How to extend

- **New format:** a value in `BookFormat`, its extension and MIME type in `BookFormats`, a reader, a branch in
  `BookImporter.read`, the type in `BOOK_TYPES` and in the intent filters of the manifest, and a test.
- **New failure reason:** a value in `BookException.Reason` and its message in both languages.
