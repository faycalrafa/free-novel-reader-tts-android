# Ambient animations

## What it does

Five moving scenes: rain and thunder, snowfall, fireflies, starlight and embers. They appear on the media
card, behind the text in the reader while it plays, and in the picker under Settings. `NONE` turns them off.

## How it works

- `AmbientScene` is a pure function of time: the same seconds, size and style give the same picture. So a
  scene needs no state between frames, may skip frames, and never jumps when it is redrawn.
- Randomness comes from fixed seeds (`Seeds`, `hash01`). Rare events such as lightning use `EventClock`.
- Soft shapes are bitmaps built once (`GlowSprites`) and drawn tinted, which is cheaper than blur or gradients.
- `AmbientStyle` adapts one scene to its place: dark or light, density, strength, speed, pixels per unit.

| Place | Driver | Rate | Style |
|---|---|---|---|
| Media card | `CardAnimationController` | 4 frames a second | `SCENE_STYLE` in the card renderer |
| Reader | `AmbientBackground` and `AmbientClock` | Every display frame | `readerAmbientStyle()` |
| Picker | `AmbientBackground` | Every display frame | Constants in `AmbientAnimationScreen` |

In the reader the clock and opacity are read only in the draw phase, so frames cause no recomposition. The
scene fades in with playback and out on pause, then the frame loop ends.

**When it stands still.** Reader and picker show one still frame when battery saver or the system setting
"Remove animations" is on. The card stops when paused, with the screen off or in battery saver, and keeps
its last frame.

## Key files

| File | Job |
|---|---|
| `ambient/AmbientScene.kt` | Interface, `AmbientStyle`, `AmbientScenes.of()` |
| `ambient/AmbientMath.kt`, `ambient/GlowSprites.kt` | Noise, waves, event timing, sprites |
| `ambient/RainThunderScene.kt`, `ambient/SnowfallScene.kt`, `ambient/FirefliesScene.kt`, `ambient/StarlightScene.kt`, `ambient/EmbersScene.kt` | The scenes |
| `ui/ambient/AmbientBackground.kt`, `ui/ambient/AmbientMotionPolicy.kt` | Compose host and motion rule |
| `ui/settings/AmbientAnimationScreen.kt` | Picker with previews |
| `playback/CardAnimationController.kt`, `playback/AutoParagraphArtworkRenderer.kt`, `playback/MediaCardPalettes.kt` | Card frames and colours |

## Settings and stored data

- `ReaderSettings.mediaCardAnimationTheme`: one choice for card and reader.
- `ReaderSettings.readerAmbientEnabled`: "Show in reader". It does not change the card.

## Invariants

- The `ambient` package draws on a plain `android.graphics.Canvas` and knows nothing about Compose,
  playback or settings storage. The only model it uses is the `MediaCardAnimationTheme` enum.
- One scene instance stays on one thread at a time, because it reuses its paints.
- Call `AmbientScenes.of()` off the main thread the first time: it builds the sprites.
- Keep `t` in seconds and never store it in a scene. No allocation per frame where it can be avoided.
- Text must stay readable. `AmbientSceneTest` and `AmbientAnimationSettingsTest` measure contrast on frames.
- Lightning never flashes more than two times a second.

## Tests

`ambient/AmbientSceneTest.kt`, `ui/settings/AmbientAnimationSettingsTest.kt`,
`playback/AutoParagraphArtworkRendererTest.kt`. The first two also write pictures to
`android-app/app/build/ambient-preview/`; look at them after a visual change.

## How to extend

1. Add a value with a plain label to `MediaCardAnimationTheme` in `data/model/Models.kt`. Its name is
   stored, so do not rename it later.
2. Write the scene in `ambient/`: almost everything in `drawBackground`, a few soft near particles in
   `drawForeground`.
3. Add it to `AmbientScenes.of()` and give it a palette in `MediaCardPalettes`.
4. Run the tests. The contrast tests loop over all themes and include the new one.
