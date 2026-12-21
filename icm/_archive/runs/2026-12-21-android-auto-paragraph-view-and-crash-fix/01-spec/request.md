# User Request

## Initial Request (2026-12-21)

well in the android auto view i would like it when it's reading to show the current paregraph in the ceneter and the old one and the next one , the speed toggle as well directly form the player view , also on a opensource version of android auto this error is occuring and it's crashing the app fix it give it all that it's necessary none blocking actions to work properly 

:=== BookReader Debug Logs ===
App Version: 4.7.0
Device: samsung SM-F946B (Android 17, API 37)
Exported At: 2026-12-21 20:12:11
Total Entries: 217
------------------------------------
[20:12:10.440] D/QuickToolbarFGS: Toolbar notification updated: ID=2001 on channel=novel_quick_toolbar_channel_v4 | enabled=true, importance=3, activeNotifs=[0:novel_tts_channel, 1001:novel_tts_channel, 2001:novel_quick_toolbar_channel_v4]
[20:12:10.433] D/QuickToolbarFGS: onStartCommand received action: com.novelarrow.reader.ACTION_START_OR_UPDATE_TOOLBAR
[20:12:10.421] D/QuickToolbarMgr: Dispatched startForegroundService to QuickToolbarForegroundService
[20:12:10.414] D/QuickToolbarFGS: Toolbar notification updated: ID=2001 on channel=novel_quick_toolbar_channel_v4 | enabled=true, importance=3, activeNotifs=[0:novel_tts_channel, 1001:default_channel_id, 2001:novel_quick_toolbar_channel_v4]
[20:12:10.396] D/TtsManager: Reset voice to system default voice
[20:12:09.991] D/QuickToolbarFGS: Toolbar notification updated: ID=2001 on channel=novel_quick_toolbar_channel_v4 | enabled=true, importance=3, activeNotifs=[0:novel_tts_channel, 1001:default_channel_id, 2001:novel_quick_toolbar_channel_v4]
[20:12:09.984] D/QuickToolbarFGS: onStartCommand received action: com.novelarrow.reader.ACTION_START_OR_UPDATE_TOOLBAR
[20:12:09.947] D/QuickToolbarMgr: Dispatched startForegroundService to QuickToolbarForegroundService
[20:12:09.940] D/QuickToolbarFGS: Toolbar notification updated: ID=2001 on channel=novel_quick_toolbar_channel_v4 | enabled=true, importance=3, activeNotifs=[0:novel_tts_channel, 1001:default_channel_id, 2001:novel_quick_toolbar_channel_v4]
[20:12:09.917] D/TtsManager: Reset voice to system default voice
[20:12:07.840] I/FolderProgressSync: Successfully saved .progress.json to filesystem: /data/user/0/com.novelarrow.reader/files/imported_novels/nine 3
[20:12:07.836] D/FolderProgressSync: Saving .progress.json for 'nine 3' (curIdx=840, chapters=1311)
[20:12:06.402] D/QuickToolbarFGS: Toolbar notification updated: ID=2001 on channel=novel_quick_toolbar_channel_v4 | enabled=true, importance=3, activeNotifs=[0:novel_tts_channel, 1001:novel_tts_channel, 2001:novel_quick_toolbar_channel_v4]
[20:12:06.393] D/QuickToolbarFGS: onStartCommand received action: com.novelarrow.reader.ACTION_START_OR_UPDATE_TOOLBAR
[20:12:06.385] D/QuickToolbarMgr: Dispatched startForegroundService to QuickToolbarForegroundService
[20:12:06.377] D/QuickToolbarFGS: Toolbar notification updated: ID=2001 on channel=novel_quick_toolbar_channel_v4 | enabled=true, importance=3, activeNotifs=[0:novel_tts_channel, 1001:default_channel_id, 2001:novel_quick_toolbar_channel_v4]
[20:12:06.355] D/TtsManager: Reset voice to system default voice
[20:12:05.256] I/FolderProgressSync: Successfully saved .progress.json to filesystem: /data/user/0/com.novelarrow.reader/files/imported_novels/nine 3
[20:12:05.255] D/FolderProgressSync: Saving .progress.json for 'nine 3' (curIdx=840, chapters=1311)
[20:12:03.874] D/QuickToolbarFGS: Toolbar notification updated: ID=2001 on channel=novel_quick_toolbar_channel_v4 | enabled=true, importance=3, activeNotifs=[0:novel_tts_channel, 1001:default_channel_id, 2001:novel_quick_toolbar_channel_v4]
[20:12:03.859] D/QuickToolbarFGS: onStartCommand received action: com.novelarrow.reader.ACTION_START_OR_UPDATE_TOOLBAR
[20:12:03.850] D/QuickToolbarMgr: Dispatched startForegroundService to QuickToolbarForegroundService
[20:12:03.844] D/QuickToolbarFGS: Toolbar notification updated: ID=2001 on channel=novel_quick_toolbar_channel_v4 | enabled=true, importance=3, activeNotifs=[0:novel_tts_channel, 1001:default_channel_id, 2001:novel_quick_toolbar_channel_v4]
[20:12:03.779] D/TtsManager: Reset voice to system default voice
[20:12:01.152] I/FolderProgressSync: Successfully saved .progress.json to filesystem: /data/user/0/com.novelarrow.reader/files/imported_novels/nine 3
[20:12:01.151] D/FolderProgressSync: Saving .progress.json for 'nine 3' (curIdx=840, chapters=1311)
[20:11:59.715] D/QuickToolbarFGS: Toolbar notification updated: ID=2001 on channel=novel_quick_t

### Screenshot Crash Dialog Summary

Title: Application Crashed in Previous Session
Message: A fatal crash occurred before the app closed. You can inspect or copy the log below.
Body:
java.lang.RuntimeException: Thread: main
Timestamp: 1797865328708
Exception:
java.lang.NullPointerException: Attempt to invoke virtual method

## Follow-up Confirmation (2026-12-21)

no make it play/pause , nexet chapter , speed visible , and that's all the logs i have to work with , so auto-proceed
