# Library and progress

## What it does

- Imports a folder: every subfolder becomes a novel, loose files in the folder become one more novel.
- Picks up downloaded web novels without an import.
- Remembers chapter, paragraph and finished state per novel, and which novel was read last.
- Lets the user rename, archive, restore and delete novels, and reorder, delete and mark chapters.

## How it works

1. `LibraryRepository` is the only entry point. It can be created anywhere: its state lives in the
   `LibraryStateManager` object (caches, `dbMutex`, event flow), so all instances agree.
2. **Import.** `RootDirectoryScanner` handles a folder. A direct path is read in place. A `content://`
   tree is copied into `filesDir/imported_novels/` by `ChapterImportStorageHelper`, so it stays
   readable after the permission is gone.
3. **Downloads.** `WebNovelDownloadHandler.scanDownloadedWebNovelsWithDelta` scans the `NovelReader`
   folders that `BackupRestoreManager.getNovelReaderRoots` lists and skips `archive` and hidden folders.
4. **Skip what did not change.** `DirectoryFingerprint` turns file names, count and dates into a
   signature stored in `novels.dirSignature`. The column has one part per scanner (`ScanSignatures`).
5. **Merge.** `NovelDeduplicator` turns files into chapters with stable ids and natural order.
   `StoredChapterMerger` keeps stored chapters that live outside the scanned place.
   `ScanCommitMerger` then keeps progress that was made while the scan was running.
6. **Progress.** `ChapterMutationHandler.updateChapterProgress` finds the chapter by id first and by
   index second, updates Room and the caches, and queues `.progress.json` for the novel's folder.
   `BackgroundPersistenceQueue` writes that file at most every 15 seconds, and at once on pause, on
   a finished chapter, on another chapter and when the app goes to the background.

Refresh runs at start, on resume (at most every 30 seconds, `ReaderViewModel.onAppResumed`) and from
the drawer, where it ignores the signatures (`forceFullRescan = true`).

## Key files

| File | Job |
|---|---|
| `data/repository/LibraryRepository.kt` | Public functions and `LibraryUpdateEvent` |
| `data/repository/LibraryStateManager.kt` | Shared caches, `dbMutex`, update events |
| `data/repository/LibraryRoomDelegate.kt` | Domain models to and from Room, diffed saves |
| `data/repository/RootDirectoryScanner.kt`, `data/repository/SafTreeScanner.kt` | Folder import |
| `data/repository/LibraryRefreshScanner.kt` | Refresh of everything already linked |
| `data/repository/ScanCommitMerger.kt`, `data/repository/StoredChapterMerger.kt` | Merge rules |
| `data/repository/ChapterMutationHandler.kt`, `data/repository/ChapterFileOperations.kt` | Changes to chapters and files |
| `data/repository/BackgroundPersistenceQueue.kt`, `data/repository/FolderProgressSync.kt` | `.progress.json` |
| `data/db/AppDatabase.kt` | Room database, migrations |
| `ui/reader/components/ReaderDrawerContent.kt`, `ui/archive/ArchiveScreen.kt` | Library drawer and archive |

## Settings and stored data

- Room `bookreader_room.db`: `novels`, `chapters`, and `app_meta` with the key `lastActiveNovelId`.
- `.progress.json` in the novel's folder (`NovelFolderProgress`). It wins over Room only when it is newer.
- `DatabaseMigrator` imports the old `novel_library_v1.json` once and renames it to `.bak`.
- Supported file types are in `data/util/FileSchemeUtils.kt`. `epub` is accepted there, but there is
  no EPUB parser: `isTextBased()` in `data/model/Models.kt` reports it as not text.

## Invariants

- Never hold `dbMutex` while reading folders. Scan without the lock, then merge under it.
- Never replace a novel's chapter list with one scanner's result: go through `StoredChapterMerger`.
- Identify a chapter by id. Its index changes when files are added.
- A novel missing from `LibraryDatabase.chapters` keeps its stored chapters; only an explicit empty list removes them.
- Deleting a novel without "delete files" moves its download folder to `NovelReader/archive`.
- "Clear All" empties the database but leaves files on disk, although its dialog says files are
  deleted. The next scan finds the downloaded novels again.

## Tests

`data/repository/ProgressSafetyTest.kt`, `data/repository/SharedTitleNovelTest.kt`,
`data/repository/LibraryRefreshReconciliationTest.kt`, `data/repository/SubfolderIsolationTest.kt`,
`data/repository/WebNovelDeltaScanDedupTest.kt`, `data/repository/LibraryMutationsTest.kt`,
`data/db/DatabaseMigrationV1ToV2Test.kt`.

## How to extend

- **New column:** add it to the entity and the domain model with a default, raise the version in
  `AppDatabase`, add a `Migration`, and copy the pattern of `data/db/DatabaseMigrationV1ToV2Test.kt`.
- **New file type:** add the extension in `FileSchemeUtils`, teach `isTextBased()` about it, and give
  `ChapterParser` a way to read it.
- **New source of chapters:** give it its own part in `ScanSignatures`, merge through both mergers, and
  add a case to `SharedTitleNovelTest`.
