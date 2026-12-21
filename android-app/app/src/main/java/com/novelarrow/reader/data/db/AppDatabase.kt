package com.novelarrow.reader.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.novelarrow.reader.util.AppLogger

@Database(
    entities = [
        NovelEntity::class,
        ChapterEntity::class,
        AppMetaEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun novelDao(): NovelDao
    abstract fun chapterDao(): ChapterDao
    abstract fun appMetaDao(): AppMetaDao

    companion object {
        private const val TAG = "AppDatabase"
        private const val DB_NAME = "bookreader_room.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE novels ADD COLUMN dirSignature TEXT NOT NULL DEFAULT ''")
                AppLogger.i(TAG, "Migrated Room schema v1 -> v2 (added novels.dirSignature)")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(context.applicationContext).also { instance = it }
            }
        }

        private fun buildDatabase(appContext: Context): AppDatabase {
            AppLogger.i(TAG, "Initializing Room database '$DB_NAME' with WAL journaling")
            return Room.databaseBuilder(
                appContext,
                AppDatabase::class.java,
                DB_NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(MIGRATION_1_2)
                .build()
        }

        fun createInMemoryDatabase(context: Context): AppDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                AppDatabase::class.java
            )
                .allowMainThreadQueries()
                .build()
        }

        fun resetForTesting() {
            synchronized(this) {
                try {
                    instance?.close()
                } catch (_: Throwable) {}
                instance = null
            }
        }
    }
}
