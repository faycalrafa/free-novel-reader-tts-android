# Specification — car reader and browser for AutoDroid

- Run slug: `android-auto-reader-and-browser`
- Status: approved 2026-12-23 by the user (chat: "Approve the spec")

## Goal

Give BookReader its own screen in AutoDroid, the open source Android Auto host inside BaiDroid Auto: a
scrolling reader like the one on the phone, and the last opened browser tabs with player controls
underneath. The player view in the car no longer animates.

## How AutoDroid works (read from its source)

- It hosts Car App Library apps. BookReader is only a media app today, so it needs a `CarAppService`.
- A map-type template gives the app a full-screen surface to draw on. Scrolls and flings are forwarded only
  if the app offers a "pan" action; taps with coordinates need Car API level 5. Knob tilts also scroll.
- List screens show 6 rows while driving, so chapter text must be drawn on the surface, not in a list.
- An app declared as a navigation app would take the car's map slot. BookReader must not declare that.
- Its car preview runs on the phone, so everything can be tested without a car.

## Requirements

### A. Still player

1. While a car is connected, the media card shows a still scene: a new picture only when the paragraph,
   speed or theme changes. The phone and the car share one picture, so the phone's card is still too during
   that time. Without a car, the phone card animates as today.

### B. Car app

2. Corrected 2026-12-23: AutoDroid lists an app once, so the car screen replaces the old media entry there.
   It must offer everything that entry had: continue, library, chapters, Audio Studio, speed and paragraph
   buttons. Voice search through AutoDroid is still to be checked. Google's Android Auto keeps the media entry.
3. The app opens on the reader with the current novel. A menu leads to Continue, Library, Browser tabs and
   Audio Studio. The player controls are under every page.
4. The screen is the same whether driving or parked.

### C. Reader page

5. Shows the chapter as large text with the current paragraph highlighted. The page follows the voice and
   keeps the current paragraph in the upper middle, with text before and after always visible.
6. The user can scroll by touch or knob at any time. Scrolling pauses following. A "Back to voice" button
   returns to it, and following resumes by itself after 15 s without touch while playing.
7. Tapping a paragraph starts reading there.
8. Controls stay at the bottom: previous chapter, previous paragraph, play or pause, next paragraph, next
   chapter, speed, text size. Touch targets are at least 76 dp high.
9. A chapter list opens at the current chapter and can jump by hundreds, so any of 1000+ chapters is at
   most four taps away. A progress bar jumps within the chapter.
10. Phone, car and notification always show the same chapter and paragraph, whichever was used last.
11. Colours follow AutoDroid's day or night mode, using the app's Light and Dark themes. No ambient scenes.

### D. Browser page

12. Lists the open browser tabs by title and site, the last used one first. There is no address bar.
13. Opening a tab shows the real page and starts live reading by itself, from the saved paragraph if there
    is one. The spoken paragraph is highlighted and kept in view, and the page can be scrolled.
14. The same controls sit underneath. Next and previous chapter use the page's own links and the user's
    selectors, as on the phone. Tapping a paragraph reads from there.
15. The user's filters, selectors and userscripts apply as on the phone.
16. A page that cannot be read (login, captcha, no text, offline) says so in plain words and offers Retry
    and the offline copy if one exists. The app never tries to pass a captcha.
17. Works with the phone locked and BookReader closed. Phone and car never load the same tab twice at once.

### E. Quality

18. The surface redraws only when something changes. Scrolling reaches at least 30 frames per second on a
    Pixel 5; a still page uses under 5 % of one core.
19. A lost connection, a resized screen or AutoDroid closing causes no crash and no lost progress. Audio
    continues when the car screen is left.

## Edge cases

- No novel, no tabs, empty chapter, deleted file, library still loading: a clear message with one action.
- Right-to-left and CJK text, very long paragraphs, very wide or very small car screens.
- Playback started on the phone while the car shows another chapter: the car follows the player.
- A car host below API level 5: taps on text do not work; controls are then offered as host buttons.

## Out of scope

- Google's own Android Auto: if it hides or blocks the new pages, that stays. The media player there
  must keep working.
- Changes to BaiDroid Auto or AutoDroid. Typing in the car. New tabs, downloads or settings in the car.

## Main risk, tested first

A web page drawn on another app's surface: Android officially supports a WebView in a `Presentation` on a
virtual display, but not every phone draws it with the screen locked. The first slice is a prototype of
that on the Pixel 5 in AutoDroid's preview. If it fails, requirement 13 falls back to the page's text in the
reader design, and the user decides before work continues.

## Affected layers

`playback` (still card, shared control entry points), a new `car` package, `ui.browser` (reading logic
usable without an activity), manifest, build config (`androidx.car.app`), docs. No database change.

## Acceptance

- `./gradlew testDebugUnitTest assembleRelease` exits 0, with tests for following, scrolling, tap to
  paragraph, chapter jumps, tab order, and loss of the surface.
- In AutoDroid's preview on the Pixel 5: every requirement in A to D by hand, with the screen locked too.
- In the user's car through BaiDroid Auto: reader and browser each for one full chapter change.
- The release APK grows by at most 1 MB.
