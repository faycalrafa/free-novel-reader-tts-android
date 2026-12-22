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
