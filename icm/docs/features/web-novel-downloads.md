# Web novel downloads

## What it does

Saves web chapters as clean HTML files that appear in the library at once. It can save one page, or a range
of chapters by going from page to page. Other downloads from web pages go to the normal Downloads folder.

## How it works

**One chapter.** `WebNovelDownloader.detectNovelInfo` guesses title and number from address and page title.
`BrowserChapterExtractor` runs the extraction script, builds a small HTML file and calls
`LibraryRepository.addDownloadedChapter`.

**Range, built-in loop** (`BrowserDownloadDelegate`)

1. The dialog sets title, first chapter, count and delay.
2. A chapter that already exists is skipped. Otherwise the loop waits for the delay and saves.
3. It goes to the next page and waits until the content is really new. Many sites change the page without a
   new address, so `DomContentVerifier` compares heading and a fingerprint of the paragraphs.
4. No change for 20 seconds: it tries "next" again, at most twice, then stops with a message.

**Range, userscript.** The built-in script "Novel Multi-Chapter Downloader Pro" does the same inside the page
and calls `saveDownloadedChapter` and `syncFolder` on the bridge. The same content sent twice is ignored by hash.

**Where files go.** `NovelReader/<title>/<title> Chapter 0001.html` in the app's external Downloads folder.
On Android 10 and later a copy goes to the public Downloads through MediaStore, and one more copy to the app's
internal storage.

**Library.** A download joins an existing novel with the same title; chapters from other places stay. At the end
of a range `commitBatch` rebuilds the order from the folder.

**Other files.** `BrowserGenericDownloadHandler` uses Android's download manager for web addresses, decodes
`data:` addresses itself, and reads `blob:` addresses with a script in the page.

## Key files

| File | Job |
|---|---|
| `data/browser/WebNovelDownloader.kt` | Title and number, file names, HTML, writing |
| `data/browser/DomContentVerifier.kt` | Is this page new or the same? |
| `ui/browser/delegate/BrowserDownloadDelegate.kt` | Range loop and next page |
| `ui/browser/delegate/BrowserChapterExtractor.kt` | Extract and save one chapter |
| `ui/browser/delegate/BrowserGenericDownloadHandler.kt` | All other downloads |
| `data/repository/WebNovelDownloadHandler.kt` | Adds files to the library |
| `data/repository/DownloadHistoryRepository.kt`, `ui/browser/DownloadsHistoryScreen.kt` | History |

## Settings and stored data

- `loopCount` and `countdownDelayMs` in `WebBrowserSettings`; the delay is at least 200 ms.
- Each tab remembers its last title and next chapter number (`BrowserTab`).
- `download_history_v1.json`: the last 1,000 downloads.
- The content selectors and ignored elements of the reader decide what is saved.

## Invariants

- A download never starts speech. `onPageFinished` checks the download loop first.
- Never save a page before it is known to be new, or every file holds the same chapter.
- The file name format is part of duplicate detection. Changing it makes old chapters download again.
- Chapters belong to the stored novel's id, which may be a folder novel and not `web_novel_<title>`.
- Always end a range with `commitBatch`, also when the user stops it.

## Tests

`data/browser/WebNovelDownloaderTest.kt`, `data/browser/DomContentVerificationTest.kt`,
`data/browser/Milestone4Challenger1Test.kt`, `data/browser/Milestone4Challenger1UnicodeTest.kt`,
`data/browser/Milestone4Challenger2Test.kt`, `data/repository/DownloadVisibilityTest.kt`,
`data/repository/SharedTitleNovelTest.kt`, `data/repository/DownloadHistoryRepositoryTest.kt`.

## How to extend

- **A site whose title or number is wrong:** add its address pattern in `detectNovelInfo` with a test.
- **A site whose text is not found:** no code needed, add a content selector in Settings.
- **A site whose next link is not found:** add a next-chapter rule in Settings, or a pattern in
  `WebScriptInjector.buildNextChapterScript`.
- **Another file format:** write it in `WebNovelDownloader` and check that `FileSchemeUtils` supports it.
