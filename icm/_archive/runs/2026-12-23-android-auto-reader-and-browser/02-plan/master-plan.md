# Master plan — car reader and browser for AutoDroid

- Run slug: `android-auto-reader-and-browser`
- Spec: `icm/specs/01-spec/output/spec.md`
- Status: auto-approved 2026-12-23 (auto-proceed, requested by the user)
- Branch: `android-auto-reader`. Slices never commit, push or switch branch; the orchestrator commits.

## Goal

Add a Car App Library app to BookReader that shows a following, scrollable reader and the user's browser
tabs in AutoDroid, and keep the media card still while a car is connected.

## Design

- AutoDroid hands BookReader a `Surface`. BookReader backs a private virtual display with it and shows a
  `Presentation` there, so car pages are normal Compose screens and the web page is a normal `WebView`.
- The host sends scroll, fling, scale and click. They are turned into list scrolling or touch events.
- Phone and car share one browser: one `BrowserViewModel` and one `WebView`, moved between the two screens.
  The phone shows "Shown in the car" with a "Show here" button while the car has it.

## Inputs read

- `android-app/CONTEXT.md`, `icm/docs/features/android-auto.md`, `icm/docs/features/browser-and-reader-mode.md`,
  `icm/_rules/02-auto-plan.md`, `icm/_rules/07-file-size-and-boundaries.md`, `icm/_rules/11-stack-adapters.md`
- Every source file named below; AutoDroid's `host/` package and BaiDroid's `CarPresentation.kt` (reference only)

## Conventions for all slices

- `P` = `android-app/app/src/main/java/com/novelarrow/reader`; `T` = `android-app/app/src/test/java/com/novelarrow/reader`.
- Gradle: `export JAVA_HOME=/home/faycal/Android/jdk`. Targeted tests while working, the full suite last.
- "Suite" = `cd android-app && ./gradlew testDebugUnitTest`, exit 0. Log through `AppLogger`; no empty `catch`;
  no disk or database work on Main; new files at most 400 lines.
- `car/` may import `playback`, `data`, `theme` and `ui.browser`; nothing outside `car/` imports it, except the manifest.
- Never copy code from the BaiDroidAuto folder and never write there.

## Slice checklist

- [x] Slice 1 — Prove car screen and WebView
- [x] Slice 2 — Keep card still in car
- [x] Slice 3 — Build car shell and controls
- [x] Slice 4 — Build car reader page
- [x] Slice 5 — Build library and chapter jumps
- [x] Slice 6 — Share one browser session
- [x] Slice 7 — Build car browser page
- [x] Slice 8 — Harden, document, set version

## Slice 1 — Prove car screen and WebView

**Files and symbols**: `android-app/gradle/libs.versions.toml` and `android-app/app/build.gradle.kts` (`androidx.car.app:app` and `app-projected` 1.7.0), `android-app/app/src/main/AndroidManifest.xml`, create `P/car/BookReaderCarAppService.kt`, `P/car/CarSession.kt`, `P/car/CarSurfaceScreen.kt`, `P/car/CarDisplay.kt`, `P/car/CarInput.kt`, `T/car/CarInputTest.kt`.

**Edit instructions**

1. Manifest: exported service `.car.BookReaderCarAppService` with action `androidx.car.app.CarAppService` and category `androidx.car.app.category.POI`; permissions `androidx.car.app.ACCESS_SURFACE`, `androidx.car.app.MAP_TEMPLATES`, `androidx.car.app.NAVIGATION_TEMPLATES`; application meta-data `androidx.car.app.minCarApiLevel` = 1. Never declare the `NAVIGATION` category: AutoDroid would give the app the map slot. Leave `automotive_app_desc.xml` as it is, so the media entry is unchanged.
2. `BookReaderCarAppService.createHostValidator()`: allow `com.google.android.projection.gearhead` with the library's known signatures, and the host packages `com.starfirger.BaiDroidAuto` and `com.starForger.AutoDroid`, by certificate. `com.starfirger.BaiDroidAuto` 4.5.2 as installed on the Pixel 5 has SHA-256 `a24600a612dc44fbaba6cd583cf91199effe7460f6306846d76da912225a0a1a`; accept that same certificate for `com.starForger.AutoDroid`, which is not installed there, so a differently signed standalone AutoDroid stays refused until its certificate is known (log the refused package and digest). No `ALLOW_ALL_HOSTS_VALIDATOR` in release builds.
3. `CarSurfaceScreen.onGetTemplate()`: a `NavigationTemplate` with an action strip (play or pause) and a map action strip holding `Action.PAN`, and no routing card, so the host forwards drags and leaves the surface free.
4. `CarDisplay`: on `onSurfaceAvailable` create a virtual display (`OWN_CONTENT_ONLY or PRESENTATION`) of the surface's size and dpi and show a `Presentation` with its own lifecycle, saved-state and view-model owners; on `onSurfaceDestroyed` dismiss and release. A new surface or size replaces the old one. Pass `visibleArea` and `stableArea` to the content as padding.
5. `CarInput`: `onClick(x, y)` sends DOWN and UP motion events to the presentation's decor view; `onScroll` and `onFling` go to a `CarScrollTarget` interface of the current page; fling decays with `exponentialDecay`.
6. Prototype content: a tab with a Compose list of 200 long paragraphs, and a tab with a plain `WebView` on a public article page.

**Verification**: Suite; `assembleRelease`; then the orchestrator installs it on the Pixel 5 only while nothing is playing, opens it in AutoDroid's preview and records in `changes.md`: both tabs drawn, taps, scrolling, frame rate, and the same with the phone screen off.

**Gate**: if the WebView is not drawn or stops with the screen off, stop and ask the user (spec, "Main risk"). Slices 2 to 5 do not depend on it.

**Rollback**: `git checkout -- android-app`.

## Slice 2 — Keep card still in car

**Files and symbols**: `P/playback/CarConnectionMonitor.kt` (create), `P/playback/CardAnimationController.kt` (`applyConditions`), `P/playback/ServicePlaybackStateCoordinator.kt`, `P/playback/NovelAudioPlaybackService.kt`, `T/playback/CarStillCardTest.kt` (create).

**Edit instructions**

1. `CarConnectionMonitor.isConnected: StateFlow<Boolean>`: true while a connected controller of the media session belongs to a known car host (the three packages of slice 1), or `androidx.car.app.connection.CarConnection` reports projection, or a `CarSession` is alive (`carSessionStarted()` / `carSessionEnded()`).
2. `CardAnimationController` gets `isCarConnected: () -> Boolean`. When true it halts, and the card shows one frame of the scene at the current clock. A new picture is made only for a new paragraph, speed or theme. When the car leaves, motion continues.

**Tests**: connecting stops frames and leaves one still picture; a new paragraph gives exactly one new picture; disconnecting resumes; another phone app connecting as controller does not stop it.

**Do not touch**: `ui/`, `ambient/`. **Verification**: Suite. **Rollback**: `git checkout -- android-app`.

## Slice 3 — Build car shell and controls

**Files and symbols**: create `P/car/ui/CarApp.kt`, `P/car/ui/CarTheme.kt`, `P/car/ui/CarControls.kt`, `P/car/ui/CarHome.kt`, `P/car/CarNavigator.kt`, `P/car/CarPlayback.kt`; edit `P/car/CarSession.kt`, `P/car/CarSurfaceScreen.kt`; delete the prototype content; create `T/car/CarNavigatorTest.kt`, `T/car/CarControlsTest.kt`.

**Edit instructions**

1. `CarNavigator`: a back stack of `Home`, `Reader`, `Library`, `Chapters(novelId)`, `Tabs`, `Web(tabId)`. The host's back goes up one page, and leaves the app from `Home`.
2. `CarHome`: Continue (title, chapter or page, progress), Library, Browser tabs. Continue opens the source in `BrowserPlaybackSessionManager.getLastPlaybackSource`.
3. `CarPlayback`: a thin wrapper over `AudioPlaybackCoordinator` with the state and commands the controls need. It initialises the coordinator, because the car can start the app without the phone screen.
4. `CarControls`: bottom bar with previous chapter, previous paragraph, play or pause, next paragraph, next chapter, speed, text size, and a thin progress line that seeks when tapped. Targets 76 dp high, icons 36 dp, text labels for speed and size. On a narrow screen the paragraph buttons move to a second row.
5. `CarTheme`: `BookReaderTheme` in Dark or Light from `carContext.isDarkMode`, type scaled for reading at arm's length: body 26, 30, 34, 40 or 46 sp. The size is stored as `ReaderSettings.carTextSizeSp: Float = 34f`.
6. Below Car API level 5 the action strip offers play or pause, next paragraph and next chapter instead of surface taps.

**Tests**: back stack; Continue picks reader or browser; each control calls its coordinator command once; settings without `carTextSizeSp` load with 34.

**Do not touch**: `ui/` screens of the phone. **Verification**: Suite. **Rollback**: `git checkout -- android-app`.

## Slice 4 — Build car reader page

**Files and symbols**: create `P/car/ui/CarReaderPage.kt`, `P/car/FollowController.kt`, `T/car/FollowControllerTest.kt`, `T/car/CarReaderPageTest.kt`; edit `P/playback/AudioPlaybackCoordinator.kt` (read-only `currentChapterParagraphs: StateFlow<List<Paragraph>>`), `P/playback/CoordinatorPlaybackNavigator.kt` (publish it wherever `currentParagraphs` is set).

**Edit instructions**

1. The page shows the player's own paragraph list, so it can never differ from what is spoken. With nothing loaded it calls `restoreLastHearingSession(autoPlay = false)`.
2. Following: the current paragraph's top sits at 28 % of the free height, moving with a 450 ms eased scroll. A paragraph taller than 60 % of the page is aligned to the top instead. One paragraph before and as many after as fit stay visible.
3. `FollowController` states: `Following`, `Browsing(since)`. A scroll or fling enters `Browsing`; the "Back to voice" button, a tap on a paragraph, a chapter change, or 15 s without input while playing returns to `Following`. While paused it does not return by itself.
4. A tap on a paragraph seeks there and plays. Current paragraph: `readerHighlight` and marker bar as on the phone; others at 72 % text opacity, never below 4.5:1 contrast.
5. Chapter title on top, "Ch. 457 / 1763 · ¶ 12 / 37" beside it. Prepared chapter changes slide in without a blank frame.
6. Empty chapter, missing file, no novel: one sentence and one button.

**Tests**: every state change above with a fake clock; neighbours stay visible for short and long paragraphs at 800x480, 1280x720 and 1920x720; tap seeks; right-to-left text; PNG previews of the page in both themes in `android-app/app/build/car-preview/`.

**Do not touch**: `CoordinatorSpeechQueue.kt`, phone reader. **Verification**: Suite. **Caps**: coordinator and navigator at most 500. **Rollback**: `git checkout -- android-app`.

## Slice 5 — Build library and chapter jumps

**Files and symbols**: create `P/car/ui/CarLibraryPage.kt`, `P/car/ui/CarChaptersPage.kt`, `P/car/ChapterJump.kt`, `T/car/ChapterJumpTest.kt`; edit `P/car/ui/CarApp.kt`.

**Edit instructions**

1. Library: active novels, the last read first, with chapter progress. A tap continues that novel through `playNovelChapterById`.
2. Chapters: a list opened at the current chapter, rows 72 dp high, completed chapters muted. A side rail jumps by hundreds ("1", "101", up to the last); above 2000 chapters by 500, then by 100. Any chapter takes at most four taps.
3. Scrolling and fling work as in the reader. Lists load through `LibraryRepository.getNovels` and `getChapters` off Main.

**Tests**: rail ranges for 1, 99, 100, 1763 and 5000 chapters; at most four taps for every chapter in those sizes; list opens at the current one.

**Verification**: Suite. **Rollback**: `git checkout -- android-app`.

## Slice 6 — Share one browser session

**Files and symbols**: create `P/ui/browser/BrowserSessionOwner.kt`, `P/ui/browser/BrowserWebViewHost.kt`, `T/ui/browser/BrowserSessionTest.kt`; edit `P/MainActivity.kt` (how `BrowserViewModel` is obtained), `P/ui/browser/BrowserScreen.kt`, `P/ui/browser/BackgroundAwareWebView.kt`.

**Edit instructions**

1. `BrowserSessionOwner` is a process-wide `ViewModelStoreOwner`. `MainActivity` and the car both get `BrowserViewModel` from it. `retain(user)` and `release(user)` count the users "phone" and "car"; after the last release, and when nothing is playing from the browser, it clears the store.
2. `BrowserWebViewHost` owns the single `WebView`, built with a `MutableContextWrapper`, and is the only collector of `browserActions`. `attachTo(container, context)` moves the view; `detachFrom(container)` leaves it alive while the other user or live reading needs it. It destroys the view as `BrowserScreen` does today, only on the last release.
3. `BrowserScreen` shows the host's view. While the car has it, the phone shows "Shown in the car" and a "Show here" button that takes it back; the car then shows "Shown on the phone" with the same button.
4. Phone behaviour is unchanged when no car is connected: tabs, history, downloads, userscripts, long-press actions, page dialogs, back button, and state after leaving and reopening the app.

**Tests**: one WebView for two users; action order kept across a move; page and scroll position survive a move; last release destroys it; activity recreation does not reload the page.

**Do not touch**: extraction scripts, delegates' logic. **Verification**: Suite; orchestrator checks tabs, a download, a userscript and rotation on the phone. **Rollback**: `git checkout -- android-app`.

## Slice 7 — Build car browser page

**Files and symbols**: create `P/car/ui/CarTabsPage.kt`, `P/car/ui/CarWebPage.kt`, `P/car/CarWebController.kt`, `T/car/CarWebControllerTest.kt`; edit `P/car/ui/CarApp.kt`, `P/ui/browser/BrowserViewModel.kt` (one function `openForReading(tabId)`), `P/ui/browser/BrowserUiState.kt` (`pageProblem`), `P/browser/engine/WebScriptInjector.kt` (`buildParagraphAtScript`).

**Edit instructions**

1. Tabs page: title, site and saved progress, last used first. No address bar, no new tab, no close.
2. `openForReading(tabId)` selects the tab only if it is not already current, waits for `onPageFinished`, and calls `startLiveReading` at the saved paragraph. A page that is already being read is only shown.
3. The web page fills the screen above the controls. Taps go to the web view as touch events, so the paragraph tap script works; scroll and fling use `scrollBy`. Following uses the page's highlight script; `FollowController` turns the script's auto-scroll off while the user browses.
4. Controls: next and previous chapter use `clickNextChapter` and `clickPrevChapter`; the others use the coordinator.
5. `pageProblem` values: `OFFLINE`, `NO_TEXT`, `NEEDS_LOGIN_OR_CHECK`, `TIMEOUT` (20 s). The page shows a plain sentence, Retry, and "Open saved copy" when `getOfflineHtml` has one for that address. The app never interacts with a captcha.
6. If the user chose the text fallback at the gate of slice 1, instruction 3 is replaced by `CarReaderPage` fed with the browser's paragraphs.

**Tests**: opening the current tab does not reload; saved paragraph is used; each problem is reported; following stops on scroll and resumes; next chapter keeps reading.

**Verification**: Suite; orchestrator reads one page with a chapter change in the preview, also with the screen off. **Rollback**: `git checkout -- android-app`.

## Slice 8 — Harden, document, set version

**Files and symbols**: `P/car/**` (defects found only), `T/car/CarLifecycleTest.kt` (create), `android-app/app/proguard-rules.pro` (only if needed), the version sources in `icm/_rules/11-stack-adapters.md` (`5.1.0-beta.1`, `versionCode` 65), `P/ui/about/ChangelogScreen.kt`, `icm/docs/features/android-auto.md`, `icm/docs/features/car-reader-and-browser.md` (create), `icm/docs/features/browser-and-reader-mode.md`, `icm/docs/features/CONTEXT.md`, `android-app/CONTEXT.md`, `icm/docs/history.md`.

**Edit instructions**

1. Lifecycle tests: surface lost and back, resize, host dying during a load, two hosts in a row. Audio goes on and progress is saved in each.
2. Measure in the preview: scrolling at least 30 frames per second; a still page under 5 % of one core. Record the numbers in `changes.md`.
3. Docs and release notes in plain words, and the version in all three sources.

**Verification**

```bash
cd android-app && ./gradlew testDebugUnitTest assembleRelease
python3 -I icm/_tools/links.py
python3 -I icm/_tools/check_caps.py --skip assets --skip source
python3 -I icm/_tools/check_icm.py
```

Pass when all exit 0 and the APK is at most 5.4 MB. **Rollback**: `git checkout -- .`

## Final gated step (irreversible — fresh explicit approval required)

- [x] Merge to `main` and push: asked for by the user in chat, 2026-12-23 ("push it we will test it with beta tester user release it as stable")

## Risks

- The host may treat a map-type template from a non-navigation app differently after an update. Slice 1 checks the installed version.
- Sharing one browser changes the phone's browser too; slice 6 has its own regression check on the phone.
- Shown text and pages can distract while driving. The user chose the same screen for driving and parked.
