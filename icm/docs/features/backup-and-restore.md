# Backup and restore

## What it does

Keeps settings, the list of novels and reading progress in small hidden files next to the novels, outside the
app's private storage. After a reinstall the app finds them and offers to restore.

## How it works

**Files**

| File | Content | Written |
|---|---|---|
| `.novelreader_preferences.json`, `.preferences.json` | `UserPreferencesBackup`: all settings | On each settings change |
| `.novelreader_library.json`, `.novelreader_folders.json` | `LibraryBackup`: novels, folders, last active novel | 3 seconds after library changes |
| `.progress.json` | Progress of one novel | While reading, in the novel's own folder |

The two names in a row have the same content; the second is for older versions.

**Places.** `BackupRestoreManager.getNovelReaderRoots` lists `NovelReader` and `novelreader` in public Downloads,
on the shared storage and in the app's own folders, without duplicates. Settings go to all of them, the library
list to the first one that can be written.

**Restore**

1. *Settings, automatic.* When no settings file exists at start, `SettingsRepository` loads the first
   preferences backup it finds.
2. *Everything, with a question.* After onboarding `detectExistingConfigs` looks for all files. The dialog offers
   "Restore Data", "Delete & Start Fresh" and "Skip for Now", and does not ask again.
3. `restoreAllData` applies the settings and imports every listed folder. Progress comes back because the import
   reads `.progress.json`.

"Delete & Start Fresh" removes the hidden files only, never chapters.

## Key files

| File | Job |
|---|---|
| `data/backup/BackupRestoreManager.kt` | Places, library backup, detection, restore, delete |
| `data/repository/SettingsBackupDelegate.kt` | Settings backup |
| `data/repository/BackgroundPersistenceQueue.kt` | Delays and orders the writes |
| `data/repository/FolderProgressSync.kt` | `.progress.json` |
| `ui/reader/delegate/ReaderConfigBackupDelegate.kt` | Question and actions |
| `GlobalAppDialogs.kt` | The dialog |

## Settings and stored data

- Flags in `novel_reader_prefs`: `has_handled_existing_configs`, `has_checked_default_novelreader_folder`,
  `has_completed_onboarding`. "Replay onboarding" clears the first one, so the question returns.
- Folders with a `content://` address are not in `loadedFolders`. Their files were copied into the app's private
  storage at import, which a reinstall removes. The user has to import those again.
- `android:allowBackup` is on without own rules, so Android may also back up private app data. That is separate
  from the files here.

## Invariants

- Public folders need the storage permission. Without it, files still go to the app's folders, which do not
  survive a reinstall.
- Reading a backup must accept unknown and missing fields (`ignoreUnknownKeys`, default values).
- A backup never contains chapter text, and writing one never fails the action that caused it.
- `applyRestoredBackup` replaces all settings; it does not merge.
- Two versions of the app may read the same files. Do not change the meaning of a field.

## Tests

`data/backup/BackupRestoreManagerTest.kt`, `data/model/ThemeModeMigrationTest.kt` (old backup with Sepia),
`data/repository/ProgressSafetyTest.kt`, `data/repository/LibraryProgressAndSortTest.kt`.

## How to extend

- **New setting:** nothing to do if it is in one of the settings classes, except for shared values, see
  [`settings-and-themes.md`](settings-and-themes.md).
- **New kind of data:** add an optional field to `LibraryBackup` or a new hidden file. Then also handle it in
  `detectExistingConfigs`, `restoreAllData` and `deleteAllHiddenConfigs`. Its name must start with `.novelreader`
  to be covered by the final clean-up.
- **New place:** `getNovelReaderRoots`. The download scan uses the same list and will look there too.
