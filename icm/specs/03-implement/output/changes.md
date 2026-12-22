# Changes

## Slice 1 — Protect stored library and progress

- Files changed (`data/db/`): `NovelDao.kt`, `ChapterDao.kt`.
- Files changed (`data/repository/`): `LibraryRoomDelegate.kt`, `ChapterMutationHandler.kt`, `LibraryRepository.kt`, `RootDirectoryScanner.kt`, `LibraryRefreshScanner.kt`, `WebNovelDownloadHandler.kt`; created `ScanCommitMerger.kt`.
- Tests added: `ProgressSafetyTest.kt` (7 tests: the six in the plan, plus progress by chapter id). No existing test changed.
- Deviations: none.
- Found, not fixed (outside the slice): `WebNovelDownloadHandler` gives chapters `novelId = web_novel_<title>` even when the title matches an existing novel with another id. The foreign key then has no parent, so by code reading the save fails and is only logged.
