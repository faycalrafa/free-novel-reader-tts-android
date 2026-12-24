<div align="center">

  <!-- Animated Banner: Replace "./assets/banner.webp" with your repo file path or drag-and-drop your animated WebP/GIF here in the GitHub editor -->
  <a href="https://faycalrafa.github.io/projects/bookreader">
    <img src="./App_loading_screen_animation_loop_20261016161404.gif" alt="BookReader — Offline Novel Reader & Multi-Engine TTS Banner" width="100%" style="max-width: 720px; border-radius: 16px;" />
  </a>

  <br /><br />

  <h1>📖 BookReader — Offline Novel Reader & TTS Engine</h1>
  <p>
    <strong>An Android app that reads novels and books aloud, also offline. Open your own files or read from the web, in English or Arabic.</strong>
  </p>
  <p><a href="#العربية">العربية</a></p>

  <!-- Badges -->
  <p>
    <a href="https://faycalrafa.github.io/projects/bookreader">
      <img src="https://img.shields.io/badge/🌐_Interactive_Showcase_&_Case_Study-faycalrafa.github.io-2563eb?style=for-the-badge" alt="Interactive Portfolio Showcase" />
    </a>
    <a href="https://github.com/faycalrafa/free-novel-reader-tts-android/releases">
      <img src="https://img.shields.io/badge/🤖_Download_APK-GitHub_Releases-16a34a?style=for-the-badge" alt="Download APK" />
    </a>
  </p>

  <p>
    <img src="https://img.shields.io/badge/Kotlin-Coroutines_&_StateFlow-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
    <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
    <img src="https://img.shields.io/badge/AndroidX_Media3-ExoPlayer_&_MediaSession-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Media3" />
    <img src="https://img.shields.io/badge/Target_SDK-36-0f172a?style=flat-square" alt="Target SDK 36" />
    <img src="https://img.shields.io/badge/Architecture-Offline--First_•_Clean_MVVM-f59e0b?style=flat-square" alt="Architecture" />
  </p>

  <p>
    <a href="https://faycalrafa.github.io/projects/bookreader"><strong>✨ Try the In-Browser TTS Simulator & Read the Architectural Deep-Dive →</strong></a>
  </p>

</div>

---

## Screenshots

<p align="center">
  <img src="./assets/screenshots/en-reader.webp" alt="Reader with the spoken paragraph highlighted" width="24%" />
  <img src="./assets/screenshots/en-add.webp" alt="Add a book, an archive or a folder" width="24%" />
  <img src="./assets/screenshots/ar-reader.webp" alt="Reader in Arabic, right to left" width="24%" />
  <img src="./assets/screenshots/ar-library.webp" alt="Library in Arabic" width="24%" />
</p>
<p align="center">
  <img src="./assets/screenshots/ar-settings.webp" alt="Settings in Arabic" width="24%" />
  <img src="./assets/screenshots/ar-voices.webp" alt="Voices in Arabic" width="24%" />
  <img src="./assets/screenshots/en-studio.webp" alt="Studio of the companion app Phonon Voices" width="24%" />
</p>

## What it does

**Opens your books.** Press the folder button in the library and choose:

| Choice | What you can open |
|---|---|
| Book | PDF, EPUB, MOBI, AZW, AZW3, FB2, Word (DOCX), OpenDocument (ODT), RTF, TXT, Markdown, HTML |
| ZIP or GZ archive | Books, or folders of chapter files, also TAR.GZ. Each book or folder becomes a novel |
| Folder | Every subfolder becomes a novel |

"Open with" and "Share" in other apps work too. A PDF is split by its table of contents, or into 10 pages per chapter when it has none.
Scanned pages without text and copy-protected books cannot be read.

**Reads aloud.** Speech goes on with the screen off, with controls on the lock screen, in the notification, on a headset and in the car
(Android Auto and AutoDroid). The spoken paragraph is highlighted, the next chapter follows by itself, and a sleep timer stops it.

**Reads the web.** The built-in browser finds the text of a page, reads it aloud, goes to the next chapter, and saves one chapter or a
range of chapters for offline reading. Userscripts can adapt a site.

**Makes audio files.** Audio Studio turns chapters or a whole novel into MP3 or WAV.

**Speaks Arabic.** The whole app is available in Arabic, laid out from right to left with its own font (Settings → Language). Arabic books
are shown right to left whatever the language of the app, and old Arabic text files (Windows-1256) are read correctly.

**Fits you.** Dark and light theme, text size, a voice for each language, pronunciation rules, words to skip, volume keys as controls, and
backup of settings and progress.

## Phonon Voices, the companion app

Natural voices that run on the phone, also offline. English, French, German, Spanish and Portuguese are included; Arabic and other languages
are downloads inside the app. BookReader and any other Android app can use them.

- **Studio:** paste a text, choose voice and speed, then share it or save it to Downloads as WAV or MP3.
- **BookReader button:** opens BookReader, or installs it when it is missing.

Get it in BookReader under **Voice Engine & Voices**, or install `phonon-engine.apk` from the release. The models are for non-commercial use
(CC BY-NC 4.0).

## Install

1. Download `app-release.apk` from the [latest release](https://github.com/faycalrafa/free-novel-reader-tts-android/releases/latest).
2. Open it and allow the installation. Android 8 or newer is needed (64-bit).

The app tells you about new versions and can update itself.

## Build

JDK 17 and the Android SDK (API 36) are needed.

```bash
cd android-app
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

Phonon Voices also needs its models and native libraries, which one script prepares (Rust and the Android NDK needed):

```bash
android-app/phonon/tools/prepare.sh
cd android-app && ./gradlew :phonon:assembleRelease
```

## Key Architectural Highlights

- **Zero-Thread-Collision Background Audio (AndroidX Media3):** one coordinator owns playback, so screen, notification, tile, headset and car
  always control the same session.
- **Sentence splitting for many scripts:** quotes, Arabic marks such as `؟`, and Chinese and Japanese punctuation end sentences where a reader would pause.
- **Crash-safe storage:** settings are written with `AtomicFile`, the library lives in Room, and reading progress is also kept beside the chapters.
- **Clean chapters:** web pages and books all become the same simple HTML, without ads, menus or scripts.
- **Interface in Jetpack Compose (Material 3),** in English and Arabic, dark and light.

## System Architecture & Audio Pipeline

```mermaid
flowchart LR
    A["Web pages"] --> C["Clean chapters<br/>(HTML files)"]
    B["Books, archives, folders"] --> C
    C --> D["Library<br/>(Room)"]
    D --> E["Paragraphs and sentences"]
    E --> F["Speech engine<br/>(Phonon, Google, others)"]
    F --> G["Media session<br/>lock screen, headset, car"]
    E --> H["Reader<br/>highlights what is spoken"]
    F --> H
```

Books are read with PdfBox-Android and Jsoup. More in
[`android-app/CONTEXT.md`](android-app/CONTEXT.md) and [`icm/docs/features/CONTEXT.md`](icm/docs/features/CONTEXT.md).

## العربية

<div dir="rtl">

**BookReader** تطبيق أندرويد مجاني يقرأ لك الروايات والكتب بصوت مسموع، حتى دون اتصال بالإنترنت.

- **افتح كتبك:** ‏PDF وEPUB وWord وMOBI وFB2 والنصوص وغيرها، أو أرشيف ZIP أو GZ، أو مجلدًا كاملًا. اضغط زر المجلد في المكتبة واختر ما تريد.
- **واجهة عربية كاملة** من اليمين إلى اليسار بخط واضح: الإعدادات ← اللغة ← العربية.
- **متصفح مدمج** يقرأ صفحات الويب وينتقل إلى الصفحة التالية ويحفظ الفصول للقراءة دون اتصال.
- **أصوات طبيعية** مع التطبيق المرافق Phonon Voices، وفيه استوديو يحوّل نصك إلى ملف WAV أو MP3. الصوت العربي متاح للتنزيل من داخله.

نزّل `app-release.apk` من [آخر إصدار](https://github.com/faycalrafa/free-novel-reader-tts-android/releases/latest).

</div>
