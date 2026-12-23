# Specification — reliable, faster, lighter playback and new ambient animations

- Run slug: `perf-reliability-and-ambient-animations`
- Status: approved 2026-12-22 by the user (chat: "oky go ahead ... do all you said"), with sections F-H
  added from that message. The same message starts the run, so the plan is auto-approved.

## Goal

Make long novels (1000+ chapters) play without noticeable pauses, always resume the novel and
chapter last read, and shrink the app, while keeping every feature. Replace the media card
animations with better, smoother ones, show the same animation in the reader view, and replace the
emoji chip picker with live visual previews.

## Current state (audit evidence)

Items marked (R) were reproduced by a failing test in a scratch copy; the others come from code.

- (R) `updateChapterProgress` never writes `lastActiveNovelId` to Room, so it is lost on restart.
- (R) A background scan sets the active novel to the first changed folder. Downloads also set it.
- (R) Opening novel B while A plays overwrites the player's chapter: A went from 30 to 4.
- (R) Next/previous uses list position: after two chapters were added, 10 was followed by 9.
- (R) A scan overwrites progress made while it runs: chapter 20 went back to 10.
- (R) Session restore uses unmerged paragraphs with a merged index, so it restarts too early.
- (R) Pausing during a chapter change does not stop the next chapter from starting.
- (R) Deleting one chapter removes every chapter row of the novel (`REPLACE` plus `CASCADE`).
- The next chapter reaches the speech engine only after the last paragraph ends; preloading starts
  only after the first automatic advance.
- Each chapter change saves all settings four times and parses the chapter twice. Each paragraph
  fetches the full voice list and rebuilds the progress record of every chapter.
- The card animates at 2 frames per second, moves up to 48 px per frame, and does so with the
  screen off. The reader view has no ambient animation.
- Release builds have code shrinking off. The APK is 21.8 MB, of which 16.8 MB is code.

## Requirements

### A. Correct place, no data loss

1. After an app restart, the app opens the novel, chapter and paragraph last played or opened.
2. Scans, refreshes and downloads never change the active novel or move reading progress backwards.
   An explicit "add folder" import still opens the imported novel.
3. Only the player changes the playing chapter and paragraph. Opening another novel during playback
   changes neither the playing novel nor its saved progress.
4. Next and previous resolve from the playing chapter's ID in the current chapter list.
5. Pause, stop, or selecting another chapter cancels a chapter change in progress. Two quick "next"
   presses advance exactly two chapters.
6. Deleting, renaming, or rescanning keeps all other chapters stored.

### B. Speed

7. The following chapter is read and parsed as soon as a chapter starts, including the first
   chapter of a session and after a manual jump.
8. The first paragraph of the next chapter is queued in the speech engine before the current
   chapter ends, when auto-next is on and the next chapter is loaded.
9. A chapter change writes no settings unless a setting changed, and parses the chapter once.
10. The voice list is fetched once per engine or voice change. Per-paragraph work does not
    rebuild per-chapter objects; the full `.progress.json` is written at most every 15 s, plus on
    pause, stop, chapter change and app background.
11. A changed folder writes only the chapter rows that changed.
12. Debug logs record, for each automatic advance, the time from the last paragraph's end to the
    next chapter's first audio.

### C. Lighter app

13. Release builds use code and resource shrinking. All features keep working, including userscripts,
    the code editor, MP3 export, backup restore, Android Auto and updates.
14. Card animation does no work while the screen is off or battery saver is on.

### D. Animations

15. One scene engine, driven by elapsed time instead of frame count, draws both the card and the
    reader view. The five themes and `Static (Off)` stay, and saved choices keep working.
16. Each theme is redrawn with depth layers, soft glow and eased motion:
    - Rain & Thunder: three rain depths, mist, branching lightning with a soft fading flash.
    - Snowfall: near and far flakes, drifting wind, soft blur on near flakes.
    - Fireflies: wandering curved paths, breathing glow, faint background foliage light.
    - Starlight: slow nebula, layered twinkle, occasional shooting star with a fading tail.
    - Embers: rising curved sparks that cool in colour, flickering base glow.
17. The media card targets 4 updates per second with motion tuned for that rate: slow drift and
    fades, no large jumps. Android limits how often a notification can change, so the card cannot
    reach full screen smoothness.
18. The reader view shows the selected theme behind the text at the display's refresh rate while
    playing. It fades in on play and out on pause, and does no drawing once faded out.
19. Reader text stays readable in Dark and Light: particle colours adapt to each theme and
    body text keeps a contrast ratio of at least 4.5:1.
20. The current-paragraph highlight moves with an eased transition.
21. The reader animation is static when Android's "remove animations" or battery saver is on.

### E. Animation picker

22. The settings menu shows one compact row, "Ambient animation", with the current theme's name. It
    opens a separate screen with a grid of live preview tiles, one per theme, each drawing the real scene
    with its name and a clear selected state. No emoji is used.
23. A larger preview above the grid shows the selected theme as a media card with sample text.
24. A switch "Show in reader", on by default, controls requirement 18 independently of the card.
25. Tiles are at least 48 dp, expose their name and selected state to TalkBack, and only visible
    tiles animate.

### F. Code viewer and editor

26. Monaco and its 13 MB of assets are removed. Page source, raw chapters and userscripts open in a
    native screen: monospace text, line numbers, indented HTML/JSON and light syntax colouring.
27. Chapters and userscripts stay editable and saveable, because removing that would remove a
    feature. Find, replace, copy, paste, select all, word wrap and script rename stay. Saving a file
    never fails because colouring or formatting failed.

### G. Themes

28. One "Dark" theme replaces both the old Dark and Sepia. Light stays. A saved or backed-up `SEPIA`
    value loads as Dark and no other setting is lost.
29. Dark tokens: canvas `#111113`; bars and drawer `#171719`; cards `#1B1B1E` to `#1E1E21`; active
    items and pills `#262629`; borders 1 px white at 8 % (panel dividers 6 %); radii 8 dp buttons,
    12 dp cards, 16-20 dp input bars; primary action `#F4F4F5` with a dark icon; text `#E4E4E7`,
    muted `#8E8E93`; code pills white at 7 % with `#8FB2F2` monospace; success `#4ADE80`/`#5CB874`,
    error `#F87171`/`#E06C75`. No gradients, coloured glows or drop shadows in the interface.
30. The interface is monochrome in both themes; colour is kept for code pills and status. The chosen
    ambient scene is content, so it keeps muted colours.

### H. Code health and docs

31. No source file is over 500 lines except the two embedded-script files, which declare a
    `cap-exception`.
32. Every feature has a page in `icm/docs/features/`: behaviour, key files, settings, data, tests and
    how to extend it.

## Edge cases

- Empty chapter, unreadable file, or revoked folder access: skip preloading, log it, and use the
  current load path and error message.
- Next chapter deleted, reordered or edited after preloading: discard the preload and load again.
- Voice, speed, or text-filter change after the next paragraph was queued: requeue with new values.
- Last chapter of a novel: play the completion sound and pause, as now.
- Playing chapter removed by a scan: continue from the nearest following chapter.
- Existing installs: the database schema and all settings files stay compatible. The new reader
  switch defaults to on when absent from saved settings.
- Novels whose chapter rows were already lost: rebuilt from disk by the next scan, with progress
  from `.progress.json` where present.

## Out of scope

- New themes, a video or live wallpaper card, and browser reader-mode animation.
- Replacing the speech engine or removing its own start-up delay.
- Removing any feature or changing the minimum Android version.
- Merging to `main`, pushing, or publishing a release: this is a beta build on the `beta` branch.
- Splitting the APK per processor type.

## Affected layers

`data.db` and `data.repository` (no schema change), `playback`, `ui.reader`, `ui.settings`,
`data.model` (one new setting), build config, docs.

## Acceptance

- New regression tests cover each (R) item and fail on the current code.
- `cd android-app && ./gradlew testDebugUnitTest` and `./gradlew assembleRelease` exit 0.
- The release APK is at most 6 MB (now 21.8 MB). A trial shrunk build in a scratch copy came to 7.3 MB with Monaco (3 MB);
  it was built only, not run on a device.
- On a phone with a 1000+ chapter novel, over 10 automatic advances: the logged gap is lower than
  the same measurement on v4.9.0, and at most 500 ms in at least 9 of 10.
- Manual pass on the shrunk release APK of every feature named in requirement 13, all themes on the
  phone card, Android Auto and the reader in both colour themes, and the picker with TalkBack.
