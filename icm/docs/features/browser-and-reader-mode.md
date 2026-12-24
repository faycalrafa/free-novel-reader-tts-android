# Browser and reader mode

## What it does

A built-in web browser with tabs, history and a toolbar the user can arrange. It can read a page aloud in
place (live reading), show it as clean text (reading mode), and go on to the next chapter by itself.

## How it works

- `BrowserViewModel` holds one `BrowserUiState` and splits the work over delegates: navigation, reading,
  downloads, userscripts, settings. It never touches the `WebView`. It sends `BrowserAction` values through a
  channel, and `BrowserScreen` runs them.
- Once visited, the browser stays in the composition behind other screens (`AppNavHost`), so pages and
  timers survive a trip to the reader. `BackgroundAwareWebView` keeps scripts running in the background while
  live reading or a batch download is active.
- **Page events.** On start, document-start scripts run. On finish, the helper script and the other scripts
  run, the visit is stored, then either the download loop or the reading logic continues.
- **Live reading.** A script from `WebContentExtractor` returns title, paragraphs and the address of the next
  chapter as JSON. `ChapterParser` applies the same filters as for files. The coordinator speaks them as
  source `BROWSER`, and a script highlights the paragraph in the page. A tap on a paragraph seeks.
- **Hidden parts.** A part of the page that is not visible is never taken as the text, even if its name fits a selector
  such as `#content` (shamela.ws has one). Next links are also found by their Arabic text.
- **Reading mode** shows the same paragraphs in `BrowserReaderView` instead of the page.
- **Next page.** At the end of a page `clickNextChapter` loads the address found earlier, or runs a script
  that tries the user's selectors and then usual "next" links. After the page has settled for 500 ms,
  reading starts again.
- **Resume.** Address, title and paragraph are stored while reading, plus the page itself as HTML.
  `resumeSavedSession` loads that copy, so it works offline.
- **Redirect guard.** Per tab. Jumps to another site without a tap are blocked, except while a download runs.

- **One browser.** `BrowserSession` holds the view model and the web view for phone and car, and closes them when
  neither uses them. See [`car-reader-and-browser.md`](car-reader-and-browser.md).

## Key files

| File | Job |
|---|---|
| `ui/browser/BrowserScreen.kt`, `ui/browser/BrowserTopBar.kt` | Screen and toolbar |
| `ui/browser/BrowserViewModel.kt`, `ui/browser/BrowserUiState.kt` | State, actions, delegates |
| `ui/browser/BackgroundAwareWebView.kt` | WebView setup, redirect guard |
| `ui/browser/delegate/BrowserNavigationDelegate.kt` | Tabs, history, page events |
| `ui/browser/delegate/BrowserReadingPlaybackDelegate.kt` | Live reading, reading mode |
| `browser/engine/WebContentExtractor.kt`, `browser/engine/WebScriptInjector.kt` | All JavaScript the app injects |
| `browser/engine/BrowserBridge.kt` | Calls from the page into the app |
| `ui/browser/BrowserReaderView.kt` | Clean text view |
| `data/repository/BrowserPlaybackSessionManager.kt`, `data/repository/BrowserHistoryRepository.kt` | Last session, history |

## Settings and stored data

- `WebBrowserSettings` in `novel_browser_settings_v1.json`: tabs, current tab, next selectors, toolbar order,
  shortcuts, and the switches `autoNextOnFinishedPage`, `autoReadNextChapter`, `ttsAutoStart`,
  `ttsAutoScroll`, `autoClickOnScroll`.
- `browser_history_v1.json`: last 500 visits, shown per tab.
- `browser_last_session.json` and `browser_offline_session.html`: the last page that was read.
- Speech settings and text filters are shared with the reader.

## Invariants

- JavaScript lives in `browser/engine/` only. No multi-line scripts in ViewModels or composables; the few in
  the download delegates are older code, do not add more.
- `BrowserBridge` methods run on a WebView thread. Keep them short and post to the main thread.
- Text from a page is untrusted. Pass it to scripts as JSON, never by joining strings.
- Starting live reading stops library playback after saving its progress. A page that finishes loading must
  not interrupt a playing library chapter.
- When a new page starts, old paragraphs are dropped, so an index never points into the wrong page.

## Tests

`browser/engine/WebScriptInjectorTest.kt`, `browser/engine/NextChapterSelectorTest.kt`,
`ui/browser/BrowserAutoAdvanceDebounceTest.kt`, `ui/browser/BrowserToolbarReorderTest.kt`,
`data/repository/BrowserPlaybackSessionManagerTest.kt`, `data/repository/BrowserHistoryTabFilterTest.kt`.

## How to extend

- **New page action:** a script function in `WebScriptInjector`, a delegate function that sends it, one line in
  the ViewModel.
- **New call from the page:** a method with `@JavascriptInterface` in `BrowserBridge` and a callback in
  `createConfiguredWebView`. The release build keeps annotated methods by rule.
- **New toolbar button:** an id in `DEFAULT_TOOLBAR_BUTTON_ORDER` in `ui/browser/BrowserReorderButtonsScreen.kt`,
  which makes it sortable, and an item in `BrowserTopBar`.
