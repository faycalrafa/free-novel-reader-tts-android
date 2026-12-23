# Userscripts

## What it does

Runs the user's own JavaScript on matching web pages, in the style of Greasemonkey. Scripts are plain files
the user can copy in and out. Two come with the app: a page cleaner and a multi-chapter downloader.

## How it works

1. Scripts are `.user.js` files in `Downloads/BookReader_Scripts`. If that folder cannot be used, the app's own
   external folder is used. An old `NovelArrow_Scripts` folder is renamed.
2. `UserscriptRepository` keeps a list with name, patterns, state and file path. At start it reads the folder,
   so files copied in by the user appear, and it adds the two built-in scripts when they are missing.
3. `UserscriptMetadataParser` reads the header block: `@name`, `@version`, `@match` or `@include`, `@run-at`,
   `@description`, `@author`, `@grant`. Without a header a script runs on every page at document end.
4. On page events `BrowserViewModel.injectFileUserscripts` picks enabled scripts whose pattern matches
   (`WebScriptInjector.matchesPattern`), wraps each in a function with `try/catch` and sends it to the page.
   `document-idle` scripts run right after `document-end` ones.
5. The helper script gives pages these functions:

   | Function | Effect |
   |---|---|
   | `GM_notification` | Short message on the phone |
   | `GM_registerToolbarButton`, `GM_addButton` | Button in the browser toolbar |
   | `GM_openDownloadDialog` | Presses the downloader's button |
   | `window.BrowserBridge`, `window.AndroidBridge` | Direct calls, see `BrowserBridge` |

The editor is the shared one, see [`code-editor.md`](code-editor.md). The help text for script authors is
`res/raw/api_docs.md`, shown by `ui/browser/DocumentationScreen.kt`.

## Key files

| File | Job |
|---|---|
| `data/userscript/UserscriptRepository.kt` | List, save, rename, delete, sync with the folder |
| `data/userscript/UserscriptFileManager.kt` | Folder and file access |
| `data/userscript/UserscriptMetadataParser.kt` | Header block and new-script template |
| `data/userscript/DefaultUserscriptTemplates.kt` | The two built-in scripts |
| `browser/engine/WebScriptInjector.kt` | Matching, helper script |
| `browser/engine/BrowserBridge.kt` | Functions the page can call |
| `ui/browser/UserscriptManagerDialog.kt`, `ui/browser/UserscriptBottomSheet.kt` | Manager and quick sheet |
| `ui/browser/delegate/BrowserUserscriptDelegate.kt` | Actions, page element inspector |

## Settings and stored data

- `userscripts_db_v1.json` holds the list (`UserscriptEntity`); the code is only in the `.user.js` files.
- Buttons made by scripts exist while the page is open. Their place in the toolbar order is stored in
  `WebBrowserSettings.toolbarButtonOrder`.

## Invariants

- One broken script must not stop the others: keep one wrapper per script.
- Escape `*/` in a script name before it goes into the comment of the wrapper.
- Scripts can call the bridge on any page they match. Never expose anything there that reads private files or
  settings. `@grant` is shown but not enforced.
- The file name follows the script name. A rename also rewrites the `@name` line.
- The built-in downloader is replaced when its version changes. `UserscriptRepository.seedScriptFile` looks for
  the version text, so change it there together with the script.

## Tests

`data/userscript/UserscriptMetadataParserTest.kt`, `browser/engine/WebScriptInjectorTest.kt`,
`ui/common/code/CodeEditorStateTest.kt` (rename).

## How to extend

- **New `GM_` function:** define it in `buildHelperScript()`, only if the page has none. If it needs Android,
  add a bridge method. Describe it in `res/raw/api_docs.md`.
- **New header key:** `ParsedMetadata`, `UserscriptEntity` with a default value, and the parser test.
- **New built-in script:** a template constant and a `seedScriptFile` call. Scripts are seeded switched on.
