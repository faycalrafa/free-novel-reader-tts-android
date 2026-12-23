# Audio Studio and export

## What it does

- Turns chapters, selected paragraphs or shared text into MP3 or WAV files.
- Joins all chapters of a novel into one document, or packs them into a zip.
- Lists and plays the exported MP3 files.

## How it works

`AudioExportService` is a foreground service with one job at a time. Screens start it with its `start…`
functions and watch `exportProgressState`.

1. `AudioExportJobs` loads novel and chapters and reports progress to the state and the notification.
2. `AudioExportEngine` creates its own `TextToSpeech`, so an export does not disturb playback state.
3. `SpeechFileSynthesizer` parses each chapter with the user's filters and speaks it into WAV pieces of at most
   3,500 characters.
4. `WavFiles` joins the pieces and corrects the header.
5. `Mp3Encoder` runs the Jump3r library (LAME in Java) at 128 kbit/s. WAV output skips this slow step.
6. The result is copied to `Downloads/BookReader/<novel>/`.

| Split mode | Result |
|---|---|
| By chapter | One file per chapter and an `.m3u` playlist |
| By minutes | Files up to the chosen length, split only between chapters, and a playlist |
| Single file | One file for all chapters |

`FileFusionManager` joins chapters: HTML, text or Markdown when all files are of that type, HTML when mixed.
`AudioLibraryScanner` lists MP3 files in `BookReader` folders. The coordinator plays them as `AUDIO_FILE`; files
of the same folder form a playlist.

## Key files

| File | Job |
|---|---|
| `playback/AudioExportService.kt` | Intents, state, running job |
| `playback/AudioExportJobs.kt`, `playback/AudioExportNotifications.kt` | Work and notifications |
| `data/export/AudioExportEngine.kt` | Split modes and output files |
| `data/export/SpeechFileSynthesizer.kt`, `data/export/WavFiles.kt`, `data/export/Mp3Encoder.kt` | Speech, WAV, MP3 |
| `data/export/FileFusionManager.kt` | Joined document, zip, share intent |
| `data/export/AudioLibraryScanner.kt` | Finds exported files |
| `ui/studio/AudioStudioScreen.kt`, `ui/studio/AudioStudioGeneratorTab.kt`, `ui/studio/AudioStudioLibraryTab.kt` | Screen |

## Settings and stored data

No settings of its own; choices are made per export. Temporary files are in `cacheDir/audio_export_<id>` and are
deleted at the end. Joined files under 1 MB stay in `cacheDir/exports`, larger ones go to `Downloads/BookReader`.

## Invariants

- Always shut down the export's `TextToSpeech` and delete the temporary folder, also after an error.
- `isCancelled` is checked between pieces. The engine cannot be interrupted inside one.
- WAV pieces must have the plain 44-byte header; `WavFiles` relies on it.
- Progress never goes backwards. `calculateGranularProgress` is tested for that.
- Jump3r contains a class for desktop Java sound, which Android lacks. The app uses only `Main`, and
  `android-app/app/proguard-rules.pro` silences the warning.

Current limits, by reading the code:

- An export uses the system default engine, voice and pitch. Only the speed is passed on.
- It does not apply the content selector list or the ignored elements, only the older single selector,
  the skips and the word rules.
- The library lists MP3 only, so WAV exports do not appear there.

## Tests

`data/export/AudioExportEngineTest.kt`, `data/export/AudioExportGranularProgressTest.kt`,
`data/export/AudioExportStressTest.kt`, `data/export/FileFusionManagerTest.kt`,
`data/export/AudioLibraryScannerTest.kt`, `playback/AudioExportAndStabilityTest.kt`. None of them runs a real
speech engine or the MP3 encoder: try one export on a phone after a change there.

## How to extend

- **Use the chosen voice:** `ExportRequest` already has `voiceName` and `speechPitch`. Fill them in
  `AudioExportJobs.exportNovel`. The engine package would have to be passed to `TextToSpeech` as well.
- **New format:** a value in `AudioExportFormat`, an encoder beside `Mp3Encoder`, a branch per split mode, the
  MIME type in `AudioExportJobs` and the extension in `AudioLibraryScanner`.
- **New job:** an action and `start…` function in the service and a function in `AudioExportJobs`, which must
  call `stopSelf()` on every path.
