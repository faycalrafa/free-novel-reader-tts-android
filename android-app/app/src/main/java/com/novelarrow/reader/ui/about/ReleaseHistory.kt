package com.novelarrow.reader.ui.about

data class ReleaseItem(
    val version: String,
    val date: String,
    val title: String,
    val changes: List<String>
)

val FullReleaseHistory = listOf(
    ReleaseItem(
        version = "v5.2.0", date = "2026-12-23",
        title = "Phonon Voices",
        changes = listOf(
            "New companion app Phonon Voices: natural voices that run on your phone, also offline, with English and French included and Arabic as a download",
            "Get it, update it and use it from Voice Engine & Voices",
            "The option to use the phone's default voice is removed; choose the engine directly",
            "Audio Studio uses the speech engine you chose, and your own voice for each language"
        )
    ),
    ReleaseItem(
        version = "v5.1.0", date = "2026-12-23",
        title = "Car Screen for AutoDroid",
        changes = listOf(
            "In AutoDroid the app now has its own screen: the text follows the voice, scrolls freely, and a tap reads from there",
            "Library, chapters with quick jumps, Audio Studio and your open browser tabs, with the player controls always underneath",
            "Phone and car share one browser, so a page is never loaded twice",
            "The media card stands still while a car is connected"
        )
    ),
    ReleaseItem(
        version = "v5.0.1", date = "2026-12-23",
        title = "Highlight Fix & All Speech Engines",
        changes = listOf(
            "The highlighted paragraph follows the voice again instead of staying one behind",
            "Speech engines other than Google's can be used, and the phone's default engine is respected",
            "New option to read with the phone's default voice"
        )
    ),
    ReleaseItem(
        version = "v5.0.0", date = "2026-12-23",
        title = "Reliable Playback, New Dark Theme & Living Backgrounds",
        changes = listOf(
            "Listening resumes at the right chapter and paragraph, and library scans no longer lose your progress",
            "The next chapter is prepared in advance, so the pause between chapters is shorter",
            "New dark theme with quiet colours; it replaces Dark and Sepia, and Light stays",
            "Five redrawn animations for the media card, now also behind the text in the reader",
            "A new screen to choose and preview animations; they stand still in battery saver mode",
            "A new built-in editor for chapters and scripts, with undo, search and formatting",
            "The app download is much smaller"
        )
    ),
    ReleaseItem(
        version = "v3.10.1", date = "2026-10-18",
        title = "Voice Engine Screen Composable Compilation Hotfix",
        changes = listOf(
            "Fixed @Composable invocation context error in VoiceEngineScreen by importing full Material 3 components (AlertDialog & TextButton)",
            "Seamless switching between installed Android TTS engines directly from the active engine banner",
            "Preserved ultra-lean APK size footprint (<18MB) with native TTS architecture"
        )
    ),
    ReleaseItem(
        version = "v3.10.0", date = "2026-10-18",
        title = "Massive App Streamlining, Native TTS Focus & Navigation Polish",
        changes = listOf(
            "Eliminated embedded Sherpa-ONNX binaries and offline voice models, slashing APK size by over 65MB",
            "Direct Built-in Android TTS engine view as the primary voice selection experience",
            "Complete return-to-source back navigation across Reader, Browser, Audio Studio, and Settings",
            "Streamlined hardware button controls to native in-app volume key gestures with haptic feedback",
            "Redesigned Monaco Code Editor header with clean two-tier layout",
            "Connected Unified Audio Settings navigation callbacks within the Audio Studio MP3 view"
        )
    ),
    ReleaseItem(
        version = "v3.5.4", date = "2026-10-17",
        title = "BookReader Rebranding & Adaptive Launcher Icon Fix",
        changes = listOf(
            "Unified app-wide branding under BookReader across UI headers, settings, notifications, toasts, and logs",
            "Fixed adaptive icon on Android 8.0 through Android 16 with rich terracotta lighting gradient background",
            "Bound roundIcon to dedicated circular terracotta assets, resolving the double-border rounded-inside-square issue",
            "Upgraded userscripts directory to Downloads/BookReader_Scripts with backward-compatible migration",
            "Renamed accessibility service to BookReaderAccessibilityService with full backward compatibility"
        )
    ),
    ReleaseItem(
        version = "v3.3.0", date = "2026-10-17",
        title = "Loading Animation Overhaul & Squircle Launcher App Icon",
        changes = listOf(
            "Integrated high-definition animated WebP loading indicator (turning pages & pulsating sound wave) replacing circular progress indicators app-wide",
            "Set 3D terracotta squircle cushion icon as default launcher app icon across all Android launchers and stores",
            "Preserved dedicated circular 3D icon for in-app screens (About, Reader Home empty state, Onboarding)",
            "Implemented responsive AppLoadingIndicator composable with hardware-accelerated AnimatedImageDrawable and safe fallback"
        )
    ),
    ReleaseItem(
        version = "v3.2.2", date = "2026-10-16",
        title = "Starting Home Screen & Onboarding 3D Icon Suite",
        changes = listOf(
            "Integrated circular 3D app icon (ic_app_icon_round.webp) on starting home screen empty state",
            "Integrated circular 3D app icon (ic_app_icon_round.webp) on onboarding welcome slide",
            "Harmonized visual branding and claymorphic aesthetic throughout entire app launch workflow"
        )
    ),
    ReleaseItem(
        version = "v3.2.1", date = "2026-10-16",
        title = "About Screen Icon Crash Fix & Terracotta 3D Squircle Update",
        changes = listOf(
            "Fixed Compose painterResource crash in AboutScreen caused by adaptive-icon XML",
            "Rendered dedicated circular 3D icon (ic_app_icon_round.webp) in About screen hero card",
            "Upgraded standard squircle launcher icon (ic_launcher.webp) with rich terracotta 3D claymorphic cushion",
            "Multi-density WebP mipmap suite compiled across mdpi, hdpi, xhdpi, xxhdpi, and xxxhdpi"
        )
    ),
    ReleaseItem(
        version = "v3.0.1", date = "2026-10-16",
        title = "3D Claymorphic Launcher & Adaptive Icon Asset Suite",
        changes = listOf(
            "Upgraded application launcher and adaptive icons with high-fidelity 3D claymorphic artwork",
            "Added full density WebP mipmap coverage (mdpi, hdpi, xhdpi, xxhdpi, xxxhdpi)",
            "Configured multi-launcher adaptive viewport masking for Google Pixel, Samsung One UI, and Xiaomi",
            "Added high-resolution 512x512 Play Store master asset"
        )
    ),
    ReleaseItem(
        version = "v3.0.0", date = "2026-10-16",
        title = "BookReader Evolution, Text-to-MP3 Studio & Quick Settings Tile",
        changes = listOf(
            "Renamed application to BookReader and introduced the Sepia 'Resonant Codex' adaptive icon",
            "Added Quick Settings Tile drawer button to resume playback where last left off",
            "Dedicated Text-to-MP3 Studio page next to Archive button with range picker and minute/chapter splits",
            "Paragraph multi-selection in Reader mode to copy text or share as MP3 using current voice settings",
            "Folder sharing in Library drawer: fuse into single HTML/TXT/MD, zip folder, or audify to MP3",
            "Chapter sharing: send raw file directly or audify to MP3",
            "System Share target: share web links (open in browser, save frozen HTML, or save as MP3) and raw text",
            "Background conversion and zipping service (AudioExportService) with live progress notification and hide capability",
            "Automatic saving of export files > 1MB into the Downloads/BookReader folder",
            "Full chronological version history changelog screen"
        )
    ),
    ReleaseItem(
        version = "v2.9.0", date = "2026-10-16",
        title = "Screen-Off & System-Wide Hardware Volume Shortcuts",
        changes = listOf(
            "Added system-wide and screen-off hardware volume button mapping via BookReaderAccessibilityService",
            "Integrated MediaSession key interception for locked device controls",
            "Configurable hardware button actions for single and double clicks"
        )
    ),
    ReleaseItem(
        version = "v2.8.0", date = "2026-10-16",
        title = "Library Archive Screen & Action Reveals",
        changes = listOf(
            "Added long-press action reveal buttons for novels in the Library drawer",
            "Introduced dedicated ArchiveScreen to manage archived novels away from the main library",
            "One-tap archive and restore workflows for completed books"
        )
    ),
    ReleaseItem(
        version = "v2.7.0", date = "2026-10-16",
        title = "Hardware Volume Key Mapping Hub",
        changes = listOf(
            "Configurable hardware volume button mapping for playback, chapter skip, and speech speed",
            "Added screen-on and screen-off condition filters for button actions"
        )
    ),
    ReleaseItem(
        version = "v2.6.0", date = "2026-10-16",
        title = "Monaco Editor & Navigation Harmonization",
        changes = listOf(
            "Bundled fully offline Monaco Editor for Userscript creation and editing",
            "Streamlined notification toolbar layout displaying chapter fractions",
            "Unified burger drawer navigation consistently across Reader, Browser, and Settings"
        )
    ),
    ReleaseItem(
        version = "v2.5.0", date = "2026-10-15",
        title = "Notification Quick Toolbar Redesign & Live Sleep Timer",
        changes = listOf(
            "Redesigned notification toolbar UI with dark slate pills and Material 3 vector icons",
            "Live real-time sleep timer countdown (mm:ss) synchronized via coroutines",
            "Fixed speech rate display formatting bug (1.75xx -> 1.75x)",
            "Harmonized ToolbarSettingsScreen preview mockup"
        )
    ),
    ReleaseItem(
        version = "v2.4.4", date = "2026-10-15",
        title = "Notification Channel Hardening & Layout Optimization",
        changes = listOf(
            "Migrated to novel_quick_toolbar_channel_v4 with IMPORTANCE_DEFAULT and no sound/vibration",
            "Pruned obsolete notification channels from system settings",
            "Resolved notification visibility issues on OnePlus OxygenOS and Android 16"
        )
    ),
    ReleaseItem(
        version = "v2.4.3", date = "2026-10-15",
        title = "RemoteViews Crash Hardening & Layout Validation",
        changes = listOf(
            "Replaced unsupported View tags with @RemoteView-annotated FrameLayout",
            "Added defensive in-process pre-inflation test and safe fallback in QuickToolbarForegroundService",
            "Introduced automated RemoteViewsValidationTest suite"
        )
    ),
    ReleaseItem(
        version = "v2.4.2", date = "2026-10-14",
        title = "Foreground Service Toolbar & Dev Diagnostics",
        changes = listOf(
            "Migrated quick toolbar to QuickToolbarForegroundService (specialUse) with dismiss rebound",
            "Added AppLogger 60-minute rolling ring buffer and PID logcat dumper",
            "Created DevLogsScreen in About section with search, filtering, and export",
            "Integrated AppErrorBus and crash notification dialogs"
        )
    ),
    ReleaseItem(
        version = "v2.4.1", date = "2026-10-14",
        title = "Toolbar Visibility, Sleep Timer & Dialog Polish",
        changes = listOf(
            "Resolved quick toolbar visibility bugs across OEM Android skins",
            "Enhanced sleep timer controls with 15, 30, 45, 60-minute quick presets",
            "Redesigned dialog styling with edge-to-edge support"
        )
    ),
    ReleaseItem(
        version = "v2.4.0", date = "2026-10-14",
        title = "Global Settings Hub & In-Browser Reading Mode",
        changes = listOf(
            "Introduced unified GlobalSettingsScreen for TTS voice, speech rate, and pitch",
            "Added in-browser reading mode with customized font size and background themes",
            "Implemented persistent notification toolbar toggle"
        )
    ),
    ReleaseItem(
        version = "v2.3.0", date = "2026-10-14",
        title = "Userscript Manager & Documentation Center",
        changes = listOf(
            "Comprehensive Userscript manager supporting Tampermonkey and Violentmonkey headers",
            "Local script storage and execution inside sandboxed IIFEs",
            "Integrated Markwon documentation center for Userscript APIs and tutorials"
        )
    ),
    ReleaseItem(
        version = "v2.2.0", date = "2026-10-14",
        title = "Reinstall Backup Restore & Setup Guide",
        changes = listOf(
            "Added automated backup and restore for library state and novel progress",
            "Interactive 3-view onboarding slideshow explaining storage and battery permissions",
            "Cleaned up legacy configuration files"
        )
    ),
    ReleaseItem(
        version = "v2.1.0", date = "2026-10-14",
        title = "Drag-and-Drop Reordering & Reactive Notifications",
        changes = listOf(
            "Drag-and-drop chapter reordering with animated feedback",
            "Unified media control bar with sleep timer and speed adjustments",
            "Reactive lockscreen and notification updates via Media3 session"
        )
    ),
    ReleaseItem(
        version = "v2.0.1", date = "2026-10-13",
        title = "Library Indexing & Chapter Management",
        changes = listOf(
            "Chapter deletion and reordering safeguards",
            "Duplicate chapter prevention during downloads",
            "Fast directory indexing with natural order sorting"
        )
    ),
    ReleaseItem(
        version = "v2.0.0", date = "2026-10-13",
        title = "Embedded Web Browser & Full Page Captures",
        changes = listOf(
            "Built-in multi-tab web browser accessible from the library drawer",
            "Offline snapshot capture with floating next-chapter button",
            "Automated batch downloading for full-page novel scraping",
            "Interactive live reading directly inside the browser"
        )
    ),
    ReleaseItem(
        version = "v1.0.0", date = "2026-10-13",
        title = "Initial Release",
        changes = listOf(
            "Native Android Text-To-Speech playback with sentence chunking",
            "Offline novel reading with custom CSS content selectors",
            "System media notification controls and lockscreen seekbar sync",
            "GitHub in-app auto-updater and Quantum Mechanics sample novel"
        )
    )
)
