# Arabic and languages

## What it does

Both apps are available in English and Arabic. In Arabic the layout is mirrored and the font is Noto Kufi Arabic.
Arabic book text is shown right to left and read sentence by sentence, whatever the interface language is.

## How it works

**Choice.** BookReader's Settings has Language: phone's language, English, العربية (`UiLanguage`). `AppLanguage`
builds the context for it, with Latin digits. `set` renames the notification channels, posts the notifications
again and counts up `changes`, which the car window watches. The activity is recreated.

**Texts.** They are in `res/values/strings_<area>.xml` and the same files in `res/values-ar/`. Composables use
`stringResource`; code without a composition uses `AppText.get` and `AppText.plural`. The userscript guide is
`res/raw/api_docs.md` and `res/raw-ar/api_docs.md`.

**Layout and font.** `BookReaderTheme` picks `ArabicTypography`. Media controls, code, addresses and selectors stay
left to right (`TextStyle.ltr`, `CodeTextStyle`).

**Content.** `isRtl` sets the direction of a text, `mostlyArabic` decides language rules. Sentences also end at `؟`
and `۔`, and `؛` is a pause. Exported files keep Arabic names. Arabic text files in Windows-1256 are read.

**Phonon Voices** has its own `engine/AppLanguage.kt` and `strings.xml` in both languages.

## Key files

| File | Job |
|---|---|
| `util/AppLanguage.kt`, `util/AppText.kt` | Chosen language, texts outside compositions |
| `util/TextDirection.kt` | Direction and language of content |
| `theme/Type.kt`, `theme/ArabicFont.kt` | Arabic typography and font |
| `data/parser/SentenceSplitter.kt`, `playback/SpeechTextChunker.kt` | Arabic sentences |

## Settings and stored data

`novel_reader_prefs`: `ui_language`.

## Invariants

- Every new text goes to both languages, with the same placeholders. `UiTextTest` checks it and finds texts written
  in code.
- Read a text when it is needed, not into a `val` of an `object`: it would keep the old language.
- In Arabic, put `\u2068…\u2069` around titles and words of the user, `\u2066…\u2069` around addresses and versions.
- Names, addresses, code, log lines and content are not translated. Stored names and file names stay English.

## Tests

`util/UiTextTest.kt`, `util/AppLanguageTest.kt`, `util/TextDirectionTest.kt`, `data/parser/SentenceSplitterTest.kt`,
`playback/SpeechTextChunkerTest.kt`. In Phonon: `StringsTest.kt`, `AppLanguageTest.kt`.

## How to extend

- **New text:** the same name in `values/` and `values-ar/`; escape `'` and `"`. Look in `strings_common.xml` first.
- **New screen:** take sizes from `MaterialTheme.typography`; a bare `TextStyle` misses the Arabic font.
- **New language:** a `UiLanguage` value, its `values-xx/` files in both apps and its case in `UiTextTest`.
