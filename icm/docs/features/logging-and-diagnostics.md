# Logging and diagnostics

## What it does

Records what the app does, keeps errors and crashes for 48 hours, and lets the user read, filter, copy and share
them on the Developer Logs screen. After a crash the next start shows what happened.

## How it works

- `AppLogger.d/i/w/e` writes to Logcat and to a list in memory. The list holds at most 1,000 entries: errors of the
  last 48 hours, everything else of the last 60 minutes.
- Errors are also appended to a file by `PersistentErrorLogStore`, one JSON object per line. At start the file is
  read, cleaned of old lines and merged into the list.
- **Crash.** `ReaderApplication` installs a handler. It writes the crash to that file and to `latest_crash.txt`
  before the process ends, then calls Android's own handler. On the next start the text is shown once.
- **Error dialog.** `AppErrorBus.postError` logs an error and shows a dialog with the stack trace.
- **Screen.** `DevLogsScreen` filters by level and text. Its refresh button adds the last 300 Logcat lines of the
  app. Sharing sends a text with app version and phone model.

**Stack traces of the release build.** The release is shrunk, so class and method names are short, but line numbers
stay. `mapping.txt` of the same build translates them:

```bash
retrace android-app/app/build/outputs/mapping/release/mapping.txt trace.txt
```

`retrace` is part of the Android command-line tools. The mapping file is not stored in git or attached to a
release. To get it later, check out the release's commit and run the release build again.

## Key files

| File | Job |
|---|---|
| `util/AppLogger.kt` | Log functions, limits, export text |
| `util/PersistentErrorLogStore.kt` | Error file |
| `util/AppErrorBus.kt` | Errors the user should see |
| `ReaderApplication.kt` | Crash handler |
| `ui/about/DevLogsScreen.kt` | Screen |
| `GlobalAppDialogs.kt` | Error dialog |

## Settings and stored data

- `filesDir/error_crash_logs_48h.jsonl`, at most 500 entries.
- `filesDir/latest_crash.txt`, removed after it was read.
- Nothing is sent anywhere. Logs leave the phone only when the user shares them. They contain titles, file paths
  and web addresses, so the user should look at them first.

## Invariants

- No empty `catch`. Log with context: novel, chapter, path or address, and the exception itself.
- Warning: the app went on. Error: something the user wanted did not happen. Only errors are kept on disk.
- Never log cookies, passwords, tokens or whole chapter texts.
- `PersistentErrorLogStore` uses Android's `Log` for its own problems. `AppLogger` would call it again.
- The crash handler writes without coroutines, because the process is about to end.
- Do not log in code that runs per frame or per page scroll event.

## Tests

`util/PersistentErrorLogStoreTest.kt`: age limits, broken lines, clearing.

## How to extend

- **Log something:** `private const val TAG` with the class name and one `AppLogger` call where it happens.
- **Tell the user:** a toast through the screen's state for small things, `AppErrorBus` only for problems that need
  a report.
- **Keep warnings longer:** `purgeAndCap` for memory and the `level` check in `record` for disk. Raise
  `MAX_PERSISTED_ERRORS` with care, the file is rewritten at start.
- **Code reached only by name** (reflection, page scripts): add a keep rule with its reason to
  `android-app/app/proguard-rules.pro` and test the release build.
