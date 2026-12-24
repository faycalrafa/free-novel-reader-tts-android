# Reader view

## What it does

Shows the current chapter, highlights the paragraph that is being read and keeps it in view. A tap on
a paragraph reads from there. A long press selects paragraphs to copy or to turn into audio.

## How it works

- `ReaderViewModel` holds one `ReaderUiState` and forwards calls to delegates: content, playback,
  settings, novels, chapters, backup and updates. It does not own playback state.
- **Opening a novel.** `ReaderContentLoader.selectNovel` shows the player's chapter when the player is on
  that novel, else the stored current chapter. The stored last active novel opens by itself at start.
- **Loading a chapter.** `loadChapterContent` gets the parsed text from `ChapterPreloader`. Each load has
  a number, and a load that finishes after a newer one changes nothing.
- **Following the player.** `ReaderViewModel.onPlaybackProgress` listens to
  `AudioPlaybackCoordinator.playbackProgressState`. When the player moves to another chapter of the open
  novel, the reader loads it. A paused player never pulls the reader back.
- **Telling the player.** After a chapter is shown, `onReaderChapterOpened` makes it the paused session
  if nothing plays, so play continues what is on screen.
- **Drawing.** `ReaderContentView` is a `LazyColumn`. Highlight colour and marker bar animate in the draw
  phase only. Every row reserves the same 14 dp gutter, so the text never moves.
- Arabic text is shown right to left whatever the interface language is, see
  [`arabic-and-languages.md`](arabic-and-languages.md).
- `AmbientBackground` draws the scene behind the text while this novel plays.
- `TtsDock` has the controls, the paragraph slider and the button for active filters. The same dock
  serves browser pages and audio files when those are playing.

## Key files

| File | Job |
|---|---|
| `ui/reader/ReaderScreen.kt` | Layout: top bar, content, dock, dialogs |
| `ui/reader/ReaderViewModel.kt`, `ui/reader/ReaderUiState.kt` | State and the functions screens call |
| `ui/reader/ReaderContentView.kt` | Paragraph list, highlight, selection |
| `ui/reader/TtsDock.kt` | Playback dock |
| `ui/reader/ReaderEmptyState.kt` | Start screen with "Add to library" and "continue reading" |
| `ui/reader/delegate/ReaderContentLoader.kt` | Chapter loading, progress in the UI state |
| `ui/reader/delegate/ReaderPlaybackDelegate.kt` | Play, seek and chapter buttons |
| `ui/reader/delegate/ReaderChapterOperationsDelegate.kt` | Edit, delete, move and mark chapters |
| `ui/reader/components/ReaderDrawerContent.kt` | Drawer with novels, chapters and browser tabs |

## Settings and stored data

`ReaderSettings`: `fontSizeSp`, `autoScroll`, `autoNextChapter`, `theme`, `readerAmbientEnabled`.
Position is stored per chapter, see [`library-and-progress.md`](library-and-progress.md). The filters of
[`chapter-parsing-and-filters.md`](chapter-parsing-and-filters.md) decide what is shown: the list shows
`spokenText`, not the original text.

## Invariants

- While a novel plays, only the player moves the highlight. Stored progress arrives late and is one paragraph old.
- While the open novel plays, only the player stores its position.
- `isPlaying` in the UI state is true only when the *open* novel plays.
- Buttons act on the player if it plays the open novel, else on the opened chapter.
- The raw editor saves to `rawEditorChapter`, the chapter that was opened, even if playback moved on.
- No `TtsManager` in the ViewModel, no `Activity` or `View` in it either.

## Tests

`playback/PlaybackPositionTest.kt`, `ui/reader/ReaderStartupAutoRestoreTest.kt`,
`ui/reader/ReaderStartupAndResumePerfTest.kt`, `playback/ReaderPlaybackAndTtsToggleTest.kt`.

## How to extend

- **A new action** goes into the delegate that owns the area, with one line in `ReaderViewModel`.
- **A new per-row effect** must read its animated values while drawing, as `paragraphHighlight` does.
  Reading them in composition redraws the whole list.
- **A new display setting** needs a field in `ReaderSettings`, a setter in
  `data/repository/SettingsRepository.kt` and a control in `ui/reader/components/ReaderDialogs.kt`.
