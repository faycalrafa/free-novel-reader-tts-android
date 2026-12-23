# Voices and speech engines

## What it does

Lets the user choose an installed speech engine, one favourite voice each for English, Arabic and French,
and speed and pitch. The language of each paragraph is detected, so mixed text gets fitting voices.

## How it works

1. `TtsManager` wraps Android's `TextToSpeech`. `setEngine` shuts the old engine down and starts the chosen
   package; `null` means the system default.
2. After start, `VoiceCatalog` asks for the voice list once and keeps it, because engines answer slowly.
   An empty answer is not kept: the engine may still be starting.
3. For each paragraph `CoordinatorSpeechQueue.speak` calls `LanguageDetectionEngine` and chooses:

   | Text | Voice |
   |---|---|
   | Arabic | Favourite Arabic voice, else the current voice |
   | French | Favourite French voice, else the current voice |
   | English and everything else | Current voice, else the favourite English voice |

4. `setVoiceByName` skips the engine when the voice is already set. Without a chosen voice,
   `configureLanguageSafely` sets a language the engine supports.
5. Text over 3,500 characters is split at the end of a sentence. Only the first part reports the start and
   only the last part reports the end.
6. A new speed or voice speaks the current paragraph again, since the queued one has the old values.

**Detection** is simple on purpose: Arabic letters, then a count of common English and French words and
accents. It costs almost nothing per paragraph.

**Preview** pauses playback, speaks a sample in the language of the voice, and restores the real voice when
it ends. Its utterance id starts with `preview_`, so the reading queue ignores it.

**System voice.** "Use the phone's default voice" (`ReaderSettings.followSystemVoice`) reads with the engine
and voice set in Android's text-to-speech settings. `TtsManager` then ignores voice names and uses
`TextToSpeech.defaultVoice`. `SystemVoice` watches Android's settings; the voice is also asked for again at
every start of playback, because some engines keep that choice to themselves. Only text in another script
(Arabic or not) is read with another voice. The chosen engine and voices stay stored, and picking a voice or
an engine in the app turns the option off.

## Key files

| File | Job |
|---|---|
| `playback/TtsManager.kt` | Engine life, voice, language, speaking |
| `playback/CoordinatorVoiceEngine.kt` | Current values, saving, preview, engine switch |
| `playback/VoiceCatalog.kt` | Voice list and sample sentences |
| `playback/VoiceGroupingHelper.kt` | Filter and labels for the voice list |
| `playback/LanguageDetectionEngine.kt` | `SupportedLanguage` and detection |
| `ui/settings/VoiceEngineScreen.kt`, `ui/settings/VoiceSelectionContent.kt`, `ui/settings/VoiceItemRow.kt` | Settings screen |
| `ui/common/UnifiedAudioSettingsDialog.kt` | Quick speed, pitch and voice dialog |
| `playback/SystemVoice.kt`, `ui/settings/SystemVoiceCard.kt` | Following Android's default voice, its switch |

## Settings and stored data

Stored in `SharedTtsSettings`, so reader and browser always sound the same: `speechRate` (0.5 to 3.0 with the
step function), `speechPitch`, `voiceName`, `favoriteVoiceEnglish`, `favoriteVoiceArabic`,
`favoriteVoiceFrench` and `selectedTtsEnginePackage`. `updateVoice` also stores the voice as the English
favourite. `selectedEngineType` is left from older versions and has no effect.

## Invariants

- The manifest's `<queries>` must list `android.intent.action.TTS_SERVICE`. Without it Android 11 and later hide other
  engines, and `TextToSpeech` silently uses Google's although another one is the default.
- Set the language before the voice. `setLanguage` resets the voice in many engines.
- After anything that touches the engine's voice, set `isVoiceApplied = false`, or the next paragraph may keep
  the wrong one.
- Reset the voice catalogue when the engine changes.
- A missing voice falls back to the engine's default and is logged. Playback goes on.
- The audio export uses the system default engine and voice, not these settings, see
  [`audio-studio-export.md`](audio-studio-export.md).

## Tests

`playback/VoiceGroupingTest.kt`, `playback/LanguageDetectionEngineTest.kt`,
`playback/TtsEngineSwitchingTest.kt`, `playback/Milestone2Challenger1Test.kt` (utterance ids, voice lists),
`playback/Milestone2Challenger2Test.kt` (previews).

## How to extend

**A new language with its own voice:** add it to `SupportedLanguage` and to `detectLanguage`; add its code to
`SUPPORTED_LANG_CODES`; add a favourite field to `ReaderSettings`, `SharedTtsSettings` and both directions of
`data/repository/SharedTtsManager.kt`; handle it in `setFavoriteVoice` and in the voice choice of
`CoordinatorSpeechQueue`; add a tab state in `VoiceEngineScreen` and a sample sentence in `VoiceCatalog`.
