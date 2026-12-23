# Car reader and browser

## What it does

The app's own screen in AutoDroid, the Android Auto host inside BaiDroid Auto: the current novel as scrolling
text that follows the voice, library, chapters, Audio Studio and the open browser tabs, always with the player
controls underneath. The same while driving and parked.

## How it works

- **Host.** `BookReaderCarAppService` is a Car App Library service. `CarSurfaceScreen` returns a
  `NavigationTemplate` without a route, which leaves the whole surface free. Its pan action makes the host send
  drags; taps with coordinates need Car API level 5.
- **Drawing.** The host hands over a surface. `CarDisplay` puts a virtual display on it and shows a
  `Presentation` there, so pages are ordinary Compose screens and a web page is an ordinary `WebView`. No
  activity is needed. A lost or resized surface makes a new window; page and place stay in `CarNavigator`.
- **Size.** `CarApp` lays every page out 520 units high, whatever the screen, so controls keep their share.
- **Input.** `CarInput` turns the host's clicks into touches and its drags and flings into scrolling of the page
  that registered itself with `ScrollTarget`.
- **Data.** `CarServices` uses the same player, library, settings and browser as the phone. The text shown is
  `AudioPlaybackCoordinator.currentParagraphsState`, the player's own list, so it cannot differ from the voice.
- **Following.** `FollowController`: scrolling by hand stops it; a tap on a paragraph, "Back to voice" or 15
  seconds without touch while playing resume it.
- **Chapters.** `ChapterJump` splits a novel into seven parts per tap: at most four taps to any of 2400 chapters.
- **Browser.** `BrowserSession` holds the one `BrowserViewModel` and the one `WebView` of the process and moves
  the page between phone and car. `BrowserPageReader.openForReading` opens a tab and reads it from the saved
  paragraph. The screen without the page offers "Show here". While the car shows another app the page lives on
  without a screen, because it has to find and load the next chapter.
- **Still card.** While `CarConnectionMonitor` sees a car, the media card shows a still picture.

## Key files

| File | Job |
|---|---|
| `car/BookReaderCarAppService.kt`, `car/CarSession.kt`, `car/CarSurfaceScreen.kt` | Host connection, allowed hosts |
| `car/CarDisplay.kt`, `car/CarInput.kt` | Window on the surface, gestures |
| `car/CarServices.kt`, `car/CarNavigator.kt`, `car/FollowController.kt`, `car/ChapterJump.kt` | Data, pages, rules |
| `car/ui/CarApp.kt`, `car/ui/CarControls.kt`, `car/ui/CarReaderPage.kt`, `car/ui/CarLists.kt`, `car/ui/CarWebPage.kt` | Pages |
| `ui/browser/BrowserSession.kt`, `ui/browser/delegate/BrowserPageReader.kt` | Shared browser |
| `playback/CarConnectionMonitor.kt` | Is a car connected |

## Settings and stored data

`ReaderSettings.carTextSizeSp`: 20, 24, 28 or 34. Everything else is shared with the phone.

## Invariants

- AutoDroid lists an app once. With a car service the media entry is no longer shown there, so this screen must
  offer everything the media entry does. Google's Android Auto may not show it; the media player stays there.
- Never declare the `NAVIGATION` category: the app would take the car's map slot.
- Only hosts in `BookReaderCarAppService` may connect, checked by certificate.
- One `WebView` per process. Never create another for the car.
- `car/` may use `playback`, `data`, `theme` and `ui`; nothing outside imports `car/`.

## Tests

`car/CarInputTest.kt`, `car/CarLogicTest.kt`, `car/CarPagesTest.kt` (also writes pictures to
`build/car-preview/`), `playback/CarStillCardTest.kt`, `ui/browser/BrowserSessionTest.kt`. No test covers `BrowserPageReader`.
By hand: BaiDroid Auto, "Car screen", tap the preview, open BookReader.

## How to extend

- **New page:** a `CarPage`, a branch in `Pages` and `barTitle`, a row in `CarMenuPage`. Register scrolling with
  `ScrollTarget`.
- **New host:** package and certificate in `BookReaderCarAppService`, package in `CarConnectionMonitor`.
