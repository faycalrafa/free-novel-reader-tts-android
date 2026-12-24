# Onboarding and sharing

## What it does

- **Onboarding:** three pages at the first start: welcome, notifications, storage.
- **Sharing in:** the app appears in Android's share menu for links, text, book files and archives, and in
  "Open with" for books and archives.
- **Sharing out:** a novel, a chapter or selected paragraphs as file, joined document, zip or audio.

## How it works

**Onboarding.** `MainActivity` shows `OnboardingSlideshow` until `has_completed_onboarding` is set. Permissions are
optional; the status is read again when the user returns from system settings. From Android 11 on, storage means
"All files access", because novels can be in any folder. When it is finished, the app imports an existing
`NovelReader` folder and looks for backups. "Replay onboarding" is on the About screen.

**Sharing in.** `MainActivity.handleIncomingShareIntent` receives `ACTION_SEND` with plain text and decides whether
it is a link:

| Shared | Choices |
|---|---|
| Link | Open in the browser; open it to save the page; turn it into audio |
| Text | Turn it into audio with a chosen speed |

Book files and archives (`ACTION_VIEW`, or `ACTION_SEND` with a file) go to [`book-import.md`](book-import.md).

For audio from a link, the page is loaded without a browser, parsed with `ChapterParser` and given to
`AudioExportService`. Pages that need JavaScript or a login give no text there; the browser can read them.
"Save Frozen HTML Snapshot" only opens the page. The user then saves it from the browser.

**Sharing out.** `NovelFolderShareDialog` offers joined document, zip or audio for a chapter range, and
`ChapterShareDialog` the file itself or audio. Paragraph selection in the reader makes a WAV file. Work runs in
`AudioExportService`. With `directShare` the service emits `directShareEvent`, and `MainActivity` opens the share
menu; the notification has the file as well.

## Key files

| File | Job |
|---|---|
| `ui/onboarding/OnboardingSlideshow.kt`, `ui/onboarding/OnboardingSlides.kt` | Pages |
| `util/PermissionUtils.kt` | Permission checks and system screens |
| `MainActivity.kt` | First-start logic, share intent, share menu |
| `IncomingShareDialogs.kt`, `ui/common/IncomingShareDialog.kt` | Sharing in |
| `ui/common/NovelShareDialog.kt` | Sharing out |
| `data/export/FileFusionManager.kt` | Joined file, zip, share intent |
| `res/xml/file_paths.xml` | Folders other apps may read from |

## Settings and stored data

`novel_reader_prefs`: `has_completed_onboarding`, `has_handled_existing_configs`,
`has_checked_default_novelreader_folder`. Shared text is not stored.

## Invariants

- The app must work without either permission: import through the folder picker, reading and downloads still work.
- Files are given to other apps only through the `FileProvider`, never as `file://`.
- Shared text comes from other apps. Treat it as data: show it, never run or open it without a tap.
- Loading a shared link happens off the main thread and has a time limit of 15 seconds.
- `MainActivity` handles a share both in `onCreate` and in `onNewIntent`, since the app may already be open.
- `file_paths.xml` allows whole folders. Give out single files only, with a temporary read right.

## Tests

`data/export/FileFusionManagerTest.kt`, `data/export/AudioExportEngineTest.kt`,
`data/backup/BackupRestoreManagerTest.kt`. Dialogs and onboarding have no automatic tests.

## How to extend

- **New onboarding page:** a composable in `OnboardingSlides.kt`, a branch in the pager, and the page count, which is
  written twice in `OnboardingSlideshow.kt` (`pageCount` and the dots).
- **Accept another file type:** see "How to extend" in [`book-import.md`](book-import.md).
- **New way to share a novel:** a button in `NovelFolderShareDialog` and a job in
  [`audio-studio-export.md`](audio-studio-export.md)'s service.
