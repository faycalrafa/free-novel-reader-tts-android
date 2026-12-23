# Code editor

## What it does

A full-screen native editor for chapter files and userscripts, and a viewer for the source of a web page. It
has line numbers, colours, search and replace, undo, formatting, line wrap and clipboard buttons.

## How it works

`CodeEditorDialog` takes a text, a language and an optional `onSave`. Without `onSave` it is a viewer.

- **One text.** `CodeEditorState.buffer` is the only copy. View, search, copy and save read it, so what is
  saved is what is shown. Line endings stay as they came.
- **View mode** shows a `LazyColumn` of rows (`CodeRows`). Lines over 2,000 characters are cut into several rows,
  because one very long line, as in a minified page, would freeze the screen.
- **Edit mode** is one text field. It opens at the line that was on screen.
- **Background work.** Splitting, colouring, searching and formatting run off the main thread. A result is used
  only for the exact text it was made from.
- **Colours** come from `CodeHighlighter`, a small scanner for HTML, XML, JavaScript, JSON and Markdown. While
  editing, only the text around the screen is coloured, because Android's text layout gets much slower with the
  number of colours.
- **Formatting** (`CodeFormatter`) works for HTML and JSON. If text could get lost, for example when a file ends
  inside a tag, it returns the input unchanged. A viewer formats on opening. A file that can be saved opens
  exactly as it is on disk and is formatted only by the button.

| Opened from | Language | Save |
|---|---|---|
| Reader, "raw" button | By file type (`detectEditorLanguage`) | Chapter file, then the chapter is parsed again |
| Browser, page source | HTML | None, viewer |
| Userscript manager | JavaScript | Script file, title can be renamed |

## Key files

| File | Job |
|---|---|
| `ui/common/code/CodeEditorDialog.kt` | Dialog, view and edit mode |
| `ui/common/code/CodeEditorState.kt` | Text, search, replace, undo, rename |
| `ui/common/code/CodeHighlighter.kt` | Colours |
| `ui/common/code/CodeFormatter.kt` | Indentation of HTML and JSON |
| `ui/common/code/CodeToolbar.kt`, `ui/common/code/CodeSearchPanel.kt` | Buttons and search row |
| `ui/reader/ReaderDialogs.kt`, `ui/browser/BrowserDialogs.kt` | Callers |
| `ui/reader/delegate/ReaderChapterOperationsDelegate.kt` | Saves the chapter |

## Settings and stored data

None. Unsaved text survives rotation (`retain`) but not the end of the process. Chapters are read and written as
UTF-8, so a file in another encoding loses its special characters when it is saved.

## Invariants

- Closing with unsaved changes asks first. The caller closes the editor after a successful save, so a failed
  save loses nothing.
- Never format a file on opening if it can be saved.
- Never replace at a position found in an older text; `replaceCurrent` searches again instead.
- "Replace all" is one undo step.
- After saving a chapter call `ChapterPreloader.invalidate`.
- Known limit: typing in a very large file is slow, since the field lays out all lines after each change.
  Viewing and searching are not affected.

## Tests

`ui/common/code/CodeEditorStateTest.kt`, `ui/common/code/CodeFormatterTest.kt` (also colours),
`playback/ChapterPreloadAndQueueTest.kt` (a saved chapter is parsed again).

## How to extend

- **New language:** a branch in `CodeHighlighter.scan`, and in `Chapter.detectEditorLanguage()` if chapters can
  have it. Unknown languages show as plain text.
- **New formatter:** add the language to `canFormat` and `format`, and test that no token gets lost.
- **New button:** a function in `CodeEditorState` that makes one edit, and a button in `CodeToolbar`.
- **Another place that shows code:** call `CodeEditorDialog`. Do not build a second editor.
