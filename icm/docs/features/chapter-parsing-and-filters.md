# Chapter parsing and filters

## What it does

Turns a chapter file or a web page into the list of paragraphs that is shown and spoken. On the way
it finds the story text, cuts what the user does not want to hear, and rewrites words for speech.

## How it works

`ChapterParser.parseWithDiagnostics` runs these steps in order:

1. **HTML or text.** A file is HTML by its extension or when it contains `<html` or `<p>`.
2. **Find the container** (`HtmlContentExtractor`): the user's content selectors in order, if they are
   in scope and match enough text; then the old single selector; then a list of usual class names;
   then the whole body.
3. **Remove inside the container only:** scripts, hidden elements, the user's ignored selectors, then
   the built-in list in `ContentFilterRules` (navigation, ads, comments, links, buttons).
4. **Drop lines that are not story**, such as "Next chapter" (`ContentFilterRules.isNonContentText`).
5. **Header and footer skips** (`HeaderFooterTrimmer`). Reading starts at the first header match and
   ends before the first footer match. The matched header text itself stays.
6. **Split** paragraphs over 240 characters into sentences (`SentenceSplitter`, also for CJK and Arabic:
   `؟` and `۔` end a sentence).
7. **Words for speech** (`PronunciationFilterEngine`): replacements first, then skip words.
   `Paragraph.rawText` keeps the original, `Paragraph.spokenText` holds the result.
8. **Merge** paragraphs of ten words or fewer into the next one (`mergeShortParagraphs`), because
   engines stumble over very short requests. `sourceIndices` remembers where the parts came from.

Step 8 is a separate call. `playback/ChapterPreloader.kt` runs all of it once per chapter and settings
state and gives the same result to the player and the reader. Web pages enter through
`parseWebParagraphsWithDiagnostics`, because `browser/engine/WebContentExtractor.kt` already did
steps 2 and 3 with JavaScript in the page.

Every filter that removed something returns a `RuleImpact`. The dock lists them and can switch one off.

Chapters of imported books are clean HTML made by [`book-import.md`](book-import.md) and go through the same steps.

## Key files

| File | Job |
|---|---|
| `data/parser/ChapterParser.kt` | The pipeline and the public functions |
| `data/parser/HtmlContentExtractor.kt` | Container choice and element filter (Jsoup) |
| `data/parser/ContentFilterRules.kt` | Built-in ignore list and line patterns |
| `data/parser/HeaderFooterTrimmer.kt` | Header and footer skips |
| `data/parser/PronunciationFilterEngine.kt` | Scopes, replacements, skip words |
| `data/parser/SentenceSplitter.kt` | Sentence split |
| `ui/reader/components/ReaderActiveFiltersDialog.kt` | List of filters that did something |
| `ui/settings/ContentSelectorScreen.kt`, `ui/settings/HeaderFooterSkipsScreen.kt`, `ui/settings/SkipWordsScreen.kt`, `ui/settings/PronunciationRulesScreen.kt`, `ui/settings/BrowserIgnoredSelectorsScreen.kt` | One settings screen per filter |

## Settings and stored data

The rules are fields of `ReaderSettings` and are shared with the browser through `SharedTtsSettings`
(see [`settings-and-themes.md`](settings-and-themes.md)). Each rule has an `id` and an `enabled` flag;
most kinds also have a master switch. Pronunciation rules and content selectors have a scope: global,
folder path or web address. `contentSelector`, `headerSkipString` and `footerSkipString` are older
single-value fields that still work when no rule list exists.

## Invariants

- Player and reader must use the same paragraph list, or indexes and highlights drift apart. Load
  chapters through `ChapterPreloader`, not with an own `ChapterParser` call.
- A selector or rule that throws is logged and skipped. It never fails the chapter.
- User text is quoted (`Regex.escape`, `Matcher.quoteReplacement`), so `$` and `\` are plain characters.
- A setting that changes the result must be a field of `ParseKey`, or stale chapters stay in the cache.

## Tests

`data/parser/ChapterParserTest.kt`, `data/parser/ChapterParserWordRulesTest.kt`,
`data/parser/ChapterParserContentTest.kt`, `data/parser/ChapterParserNestedDivTest.kt`.

## How to extend

1. Add the setting to `ReaderSettings`, and to `SharedTtsSettings` if the browser should use it too.
2. Apply it in the class that owns the step, and report a `RuleImpact` with a new `RuleType`.
3. Add it to `ParseKey` and to the call in `ChapterPreloader.load`.
4. Handle the new `RuleType` in `toggleActiveRule` of both the reader and the browser delegate.
5. The audio export parses on its own in `data/export/SpeechFileSynthesizer.kt`; pass the setting there too.
