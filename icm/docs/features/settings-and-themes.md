# Settings and themes

## What it does

Stores all choices of the user, keeps speech settings and text filters equal in reader and browser, and draws
the whole app in one of two themes: Dark, which is the default, or Light.

## How it works

**Storage.** `SettingsRepository` can be created anywhere. All instances share the same state flows, so a change
is seen everywhere at once. There are three files:

| File | Class | Holds |
|---|---|---|
| `novel_settings_v1.json` | `ReaderSettings` | Reader, theme, animation, toolbar, volume keys |
| `novel_browser_settings_v1.json` | `WebBrowserSettings` | Tabs, next selectors, browser switches |
| `novel_shared_tts_settings_v1.json` | `SharedTtsSettings` | Speech, sleep timer, word rules, skips, selectors |

`SharedTtsManager` copies shared values into the other two when they are loaded or changed, so readers of
`settingsFlow` and `browserSettingsFlow` need not know about the third file. On start the shared file wins.
Every save also updates the backup, see [`backup-and-restore.md`](backup-and-restore.md).

**Theme.** `BookReaderTheme` maps `ThemeMode` to a complete Material colour scheme and to `AppTokens` for colours
Material has no role for: hairlines, code, status, reader highlight. The look is neutral grey with one-pixel lines
instead of shadows; colour is used only for status and code. The phone's own dark mode and wallpaper colours are
not used. The window background is dark from the first moment (`res/values/themes.xml`).

The older third theme, Sepia, is gone. A stored `SEPIA` loads as `DARK` through `@JsonNames`.

**Language.** Settings has Language (phone's language, English, العربية). It is stored in the shared preferences,
not in the three files, see [`arabic-and-languages.md`](arabic-and-languages.md).

**Screens.** `AppScreen` lists all screens and `AppNavHost` shows them. Screens in `SUB_SCREENS` go back to the
screen they were opened from.

## Key files

| File | Job |
|---|---|
| `data/model/Models.kt` | All settings classes and enums |
| `data/repository/SettingsRepository.kt` | Flows and setters |
| `data/repository/SettingsPersistenceManager.kt` | Safe file writes |
| `data/repository/SharedTtsManager.kt` | Shared speech settings and rule lists |
| `theme/Color.kt`, `theme/Theme.kt`, `theme/AppTokens.kt`, `theme/Shape.kt`, `theme/Type.kt` | Look |
| `ui/settings/GlobalSettingsScreen.kt` | Settings menu, `ThemeModeSelector` |
| `AppScreen.kt`, `AppNavHost.kt` | Screens |

## Settings and stored data

As in the table above. The interface language (`ui_language`) and small flags such as "onboarding done" are in the shared preferences
`novel_reader_prefs`. DataStore is a dependency but is not used for settings.

## Invariants

- Give every new field a default value. Old files do not have it, and one missing field would reset everything.
- Never rename or remove a stored enum value or field name. Use `@JsonNames` for the old name.
- Write through `SettingsPersistenceManager`, which replaces the file only when it is complete.
- A shared value is changed with `updateSharedTts`, not with `updateSettings`, or it returns to the old value at
  the next start.
- Known gaps in `SharedTtsManager`, by reading the code: `mergeIntoBrowser` does not copy the footer skips, so
  live reading ignores them; `mergeIntoReader` keeps the old list when a new one is empty, so the last header
  skip, footer skip or content selector cannot be deleted.
- No fixed colours in screens. Use the scheme, `LocalAppTokens`, `hairlineBorder()` and `panelEdge()`.
- Body text keeps a contrast of 4.5:1 in both themes.

## Tests

`data/model/ThemeModeMigrationTest.kt`, `data/repository/Milestone1Challenger2Test.kt` (parallel writes),
`data/repository/LibraryProgressAndSortTest.kt` (defaults), `ui/settings/AmbientAnimationSettingsTest.kt`.

## How to extend

- **New reader setting:** field with default, setter in `SettingsRepository`, delegate function, control.
- **New shared setting:** also add it to `SharedTtsSettings` and to all three copy functions in
  `SharedTtsManager`; `buildCurrentSharedTts` is the one that is easily forgotten and feeds the backup.
- **New screen:** a value in `AppScreen`, a branch in `AppNavHost`, and `SUB_SCREENS` when "back" should return
  to its source.
- **New colour:** first look for a role that fits. If there is none, add it to both `DarkAppTokens` and
  `LightAppTokens`.
