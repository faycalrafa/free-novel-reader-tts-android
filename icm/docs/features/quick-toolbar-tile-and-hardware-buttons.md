# Quick toolbar, tile and hardware buttons

## What it does

Three ways to control playback without opening the app:

- **Quick toolbar:** a second, permanent notification with speed, sleep timer, chapter, site-next and play buttons.
- **Tile:** a Quick Settings tile that resumes the last session or pauses.
- **Hardware buttons:** volume keys that run chosen actions on single, double and long press.

## How it works

**Quick toolbar.** `QuickToolbarNotificationManager.updateToolbar` starts or stops
`QuickToolbarForegroundService` by the setting. The service listens to settings, playing state, progress,
speed and timer, and renders two `RemoteViews` layouts. It compares a state text and skips equal updates.
Buttons send broadcasts to `QuickToolbarReceiver`, which calls the coordinator. Android 14 lets the user
swipe the notification away; its delete intent (`ACTION_RESTORE_TOOLBAR`) puts it back while the setting is on.

**Tile.** `BookReaderTileService` initializes the coordinator and calls `pause()` or
`restoreLastHearingSession(autoPlay = true)`. No screen opens.

**Hardware buttons.** `HardwareButtonCoordinator` gets keys from two places:

- With the app open, `MainActivity.dispatchKeyEvent` passes key events. Double press is two presses within
  320 ms, long press is 450 ms.
- In the background, `AutoForwardingPlayer` reports a remote volume, so the system sends volume changes to
  the app. There are no key-up events there: repeated events closer than 180 ms count as a long press.

Media button events that carry a volume key go the same way through `MediaSessionPlayerDelegate`.
A single press waits 320 ms when a double action is set, because a second press may follow.

## Key files

| File | Job |
|---|---|
| `playback/QuickToolbarForegroundService.kt` | Notification, layouts, formatting |
| `playback/QuickToolbarNotificationManager.kt`, `playback/QuickToolbarReceiver.kt` | Start and stop, button actions |
| `res/layout/notification_quick_toolbar.xml`, `res/layout/notification_quick_toolbar_expanded.xml` | Layouts |
| `playback/BookReaderTileService.kt` | Tile |
| `playback/HardwareButtonCoordinator.kt` | Press detection |
| `ui/settings/ToolbarSettingsScreen.kt`, `ui/settings/HardwareButtonsScreen.kt` | Settings |

## Settings and stored data

- `QuickToolbarSettings`: master switch (on by default) and one switch per button.
- `HardwareButtonSettings`: master switch (off by default), screen condition (always, screen on, screen off),
  vibration and six actions. Actions are the `HardwareButtonAction` enum.
- Channel `novel_quick_toolbar_channel_v4`, notification id 2001.

## Invariants

- `RemoteViews` accept only a few view classes. The layouts are checked by a test and inflated once in our
  own process before SystemUI gets them.
- Start the toolbar service only when `isForegroundRunning` is false, or every progress update starts it again.
- Android may refuse to start it from the background. That is a warning, not an error dialog.
- Unhandled volume keys must still change the volume (`adjustSystemStreamVolume`).
- A connected car keeps the normal volume control.

## Tests

`playback/HardwareButtonCoordinatorTest.kt`, `playback/QuickToolbarFormattingTest.kt`,
`playback/RemoteViewsValidationTest.kt`.

## How to extend

- **New hardware action:** add a value with a label to `HardwareButtonAction` and a case in
  `AudioPlaybackCoordinator.executeHardwareAction`. The picker lists all values.
- **New toolbar button:** a switch in `QuickToolbarSettings`, a view in both layouts, an action in the
  receiver, a `PendingIntent` with a free request code, and the state in `stateKey`.
- **Changed channel importance:** Android ignores it for an existing channel. Use a new channel id and delete
  the old one, as the service does.
