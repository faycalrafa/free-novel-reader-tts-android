# Specification — Book import, Arabic interface and Phonon studio

- Status: auto-approved 2026-12-23 (the user set the whole request as a goal to complete; publishing stays gated)

## Goal

BookReader opens PDFs and the common book formats as library novels, and works fully in Arabic: interface, layout,
font, reading and speech. The companion app Phonon Voices always offers the way to BookReader and gets a Studio
that turns pasted text into audio files.

## Requirements

### Phonon Voices (1.1.0)

1. The top bar shows a BookReader button on every tab. Installed: it opens BookReader. Not installed: it asks, then
   downloads BookReader from its latest GitHub release with progress and cancel, and opens Android's installer.
   A file that is damaged or not signed with this app's own certificate is refused.
2. A Studio tab: paste or type text, choose voice and speed (0.5x to 3x), listen and stop, choose WAV or MP3, then
   share the file or save it to Downloads. Making a file shows progress and can be cancelled.
3. Arabic text without an installed Arabic voice leads to the Languages tab instead of failing.
4. The whole app is available in Arabic (requirement 11 to 13 apply).

### BookReader (5.3.0): books

5. "Open a book" in the library drawer, on the empty reader and from other apps ("Open with", "Share") accepts
   PDF, EPUB, FB2 (also zipped), MOBI, AZW, AZW3, DOCX, ODT, RTF, TXT, Markdown and HTML.
6. A PDF with an outline becomes one chapter per top-level entry with its title. Without a usable outline every 10 pages
   become a chapter. Other formats use their own chapters or headings; plain text uses chapter headings (also Arabic
   and French), else parts of about 10 pages.
7. The book becomes a novel folder like a downloaded one: one file per chapter in the basic clean HTML format, never
   the frozen page format. It keeps progress, resumes, exports and survives a rescan.
8. Import shows progress, can be cancelled, and leaves nothing behind when cancelled or failed. Locked, copy-protected,
   empty and scanned (image only) files give a clear message.

8a. (added 2026-12-24, replaces the entry points inside the app named in 5) The folder button at the top of the library opens a choice: a book, a ZIP or GZ archive, or a folder
   as before. There is no separate "Open a book" button in the library any more; the empty reader has one button with the same choice.
8b. An archive (ZIP, GZ, TAR.GZ) can hold books, each becoming a novel, and folders of chapter files, each folder becoming a novel. Arabic file names from Windows archives are readable.
   Archives with a password, without anything readable, or unreasonably large give a clear message.
8c. Reading a web page finds its text also when an invisible part of the page has a name like `#content`, as on shamela.ws, and the next page is found from Arabic links.

### BookReader: Arabic

9. Arabic text is shown right to left in reader, browser reader mode and car, whatever the interface language is.
   Sentences also end at `؟`, `۔` and `؛` is a pause. Arabic names keep their letters in exported files, and Arabic
   chapters with names of equal length never share an id. Arabic text files in Windows-1256 are read correctly.
10. Settings has Language: phone's language, English, العربية. A change applies at once and is kept.
11. In Arabic every visible word is translated: screens, dialogs, messages, notifications, tile, toolbar, car, onboarding,
    release history and userscript guide. Exceptions: names, addresses, code, log lines, and content.
12. In Arabic the layout is mirrored, except media controls, code, addresses and selectors. Digits are 0-9.
13. Arabic uses a bundled thick font (Noto Kufi Arabic, OFL); headings and labels are bold. Nothing is cut off.

### Both

14. README with current features, formats, Arabic mode, the companion, and real screenshots in English and Arabic.

## Edge cases

- Same title already in the library: the new book is called "Title (2)".
- Outline with one root entry: its children are the chapters. Pages before the first entry become a first chapter.
  Entries on the same page are merged; entries without a page are skipped.
- Repeated page headers, footers and page numbers are left out; words split at a line end are joined.
- Zip based formats: limits on size and number of entries, nothing is unpacked to disk.
- Rotation, language change or leaving the screen during an import or export does not stop it.
- No network, no space, or no permission: a message, no crash. Android 8 to 9 asks for storage before saving.
- Old settings and libraries keep working; stored chapter ids do not change.

## Out of scope

- Text recognition for scanned books, DRM removal, comics (CBZ), DjVu, showing a PDF's original pages.
- Interface languages other than English and Arabic.
- Making audio files in Phonon after its screen is closed for good; the screen stays on while it works.

## Acceptance

- All unit tests, release builds and ICM checks pass, including tests that every text has an Arabic translation with
  the same placeholders and that no screen contains text written in code.
- On the emulator with release builds: an Arabic and an English PDF (with and without outline) and an EPUB open from the
  picker and by "Open with", are read aloud and survive a restart; every main screen is checked in Arabic; the studio
  exports WAV and MP3; BookReader is offered when missing.
