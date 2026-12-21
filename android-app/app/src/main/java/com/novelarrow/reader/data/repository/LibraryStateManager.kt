package com.novelarrow.reader.data.repository

import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.ConcurrentHashMap

internal object LibraryStateManager {

    val dbMutex = Mutex()

    @Volatile
    private var _cachedDb: LibraryDatabase? = null

    var cachedDb: LibraryDatabase?
        get() = _cachedDb
        set(value) {
            val prev = _cachedDb
            _cachedDb = value
            if (value != null) {
                if (prev == null || value.novels !== prev.novels) {
                    novelsCache = value.novels
                    cacheInitialized = true
                }
                if (prev == null || value.chapters !== prev.chapters) {
                    chaptersCache.clear()
                    chaptersCache.putAll(value.chapters)
                }
                if (prev == null || value.lastActiveNovelId != prev.lastActiveNovelId || !lastActiveLoaded) {
                    lastActiveNovelIdCache = value.lastActiveNovelId
                    lastActiveLoaded = true
                }
            }
        }

    @Volatile
    var novelsCache: List<Novel>? = null

    val chaptersCache: ConcurrentHashMap<String, List<Chapter>> = ConcurrentHashMap()

    @Volatile
    var lastActiveNovelIdCache: String? = null

    @Volatile
    var lastActiveLoaded: Boolean = false

    @Volatile
    var cacheInitialized: Boolean = false

    var lastSaveTimeMs = 0L

    @Volatile
    var lastFolderProgressTimeMs = 0L

    private val _libraryUpdateEvents = MutableSharedFlow<LibraryUpdateEvent>(extraBufferCapacity = 64)
    val libraryUpdateEvents: SharedFlow<LibraryUpdateEvent> = _libraryUpdateEvents.asSharedFlow()

    fun notifyUpdate(event: LibraryUpdateEvent) {
        _libraryUpdateEvents.tryEmit(event)
    }

    fun invalidateNovelChapters(novelId: String) {
        chaptersCache.remove(novelId)
    }

    fun clearCache() {
        cachedDb = null
        novelsCache = null
        chaptersCache.clear()
        lastActiveNovelIdCache = null
        lastActiveLoaded = false
        cacheInitialized = false
    }

    fun loadDatabaseLocked(roomDelegate: LibraryRoomDelegate): LibraryDatabase {
        cachedDb?.let { return it }
        val loaded = roomDelegate.loadDatabase()
        cachedDb = loaded
        novelsCache = loaded.novels
        chaptersCache.clear()
        chaptersCache.putAll(loaded.chapters)
        lastActiveNovelIdCache = loaded.lastActiveNovelId
        lastActiveLoaded = true
        cacheInitialized = true
        return loaded
    }

    fun saveDatabaseLocked(roomDelegate: LibraryRoomDelegate, db: LibraryDatabase) {
        cachedDb = db
        novelsCache = db.novels
        chaptersCache.clear()
        chaptersCache.putAll(db.chapters)
        lastActiveNovelIdCache = db.lastActiveNovelId
        lastActiveLoaded = true
        cacheInitialized = true
        roomDelegate.saveDatabase(db)
    }
}
