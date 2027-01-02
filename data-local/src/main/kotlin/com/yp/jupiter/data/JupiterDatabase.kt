package com.yp.jupiter.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.yp.jupiter.core.MissingArtwork
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.core.Collections
import com.yp.jupiter.core.Indexer
import com.yp.jupiter.core.PlaybackStore
import com.yp.jupiter.core.Preferences
import com.yp.jupiter.core.SourceResolver
import com.yp.jupiter.core.LibraryBackup
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [
        TrackRow::class, ScanRootRow::class, SourceRow::class,
        FavoriteRow::class, PlaylistRow::class, PlaylistItemRow::class, SettingsRow::class,
        SessionRow::class, QueueRow::class, PlayRow::class,
    ],
    version = 7,
    exportSchema = true,
)
internal abstract class JupiterDatabase : RoomDatabase() {
    internal val catalogWriter = kotlinx.coroutines.sync.Mutex()
    abstract fun catalog(): CatalogDao
    abstract fun library(): LibraryDao
    abstract fun playback(): PlaybackDao
    abstract fun backup(): BackupDao
}

internal val migration1To2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tracks ADD COLUMN fileName TEXT NOT NULL DEFAULT ''")
        // V1 storage locators are volume:relative/path. Opaque provider IDs need a manual scan.
        db.compileStatement("UPDATE tracks SET fileName = ? WHERE trackId = ?").use { update ->
            db.query("""
                SELECT s.trackId, s.locator FROM sources s
                JOIN scan_roots r ON s.rootId = r.rootId
                WHERE s.trackId IS NOT NULL AND (r.treeUri IS NULL OR
                    r.treeUri LIKE 'content://com.android.externalstorage.documents/%')
                ORDER BY s.available, r.treeUri IS NULL
            """).use { rows ->
                while (rows.moveToNext()) {
                    val name = rows.getString(1).substringAfter(':').substringAfterLast('/')
                    update.bindString(1, name)
                    update.bindLong(2, rows.getLong(0))
                    update.executeUpdateDelete()
                }
            }
        }
    }
}

internal val migration2To3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE settings ADD COLUMN visualizationEnabled INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE settings ADD COLUMN visualizationType TEXT NOT NULL DEFAULT 'Aurora'")
    }
}

internal val migration3To4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE session ADD COLUMN repeatOne INTEGER NOT NULL DEFAULT 0")
    }
}

internal val migration4To5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tracks ADD COLUMN year INTEGER NOT NULL DEFAULT -1")
    }
}

internal val migration5To6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tracks ADD COLUMN titleMissing INTEGER")
    }
}

internal val migration6To7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Historical rows cannot establish uninterrupted playback.
        db.execSQL("ALTER TABLE play_events ADD COLUMN finished INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE play_events ADD COLUMN shuffled INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE play_events ADD COLUMN interrupted INTEGER NOT NULL DEFAULT 1")
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal object StorageModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): JupiterDatabase =
        Room.databaseBuilder(context, JupiterDatabase::class.java, "jupiter.db")
            .addMigrations(migration1To2, migration2To3, migration3To4, migration4To5, migration5To6, migration6To7).build()

    @Provides
    @Singleton
    fun playbackStore(database: JupiterDatabase): PlaybackStore = RoomPlaybackStore(database)

    @Provides
    @Singleton
    fun preferences(database: JupiterDatabase): Preferences = RoomPreferences(database.library())

    @Provides
    @Singleton
    fun collections(database: JupiterDatabase, challenges: LocalChallenges): Collections =
        RoomCollections(database, challenges)

    @Provides
    @Singleton
    fun backup(database: JupiterDatabase): LibraryBackup = RoomBackup(database)

    @Provides
    @Singleton
    fun audioFiles(@ApplicationContext context: Context): AudioFiles = AndroidAudioFiles(context.contentResolver)

    @Provides
    @Singleton
    fun indexer(database: JupiterDatabase, audio: AudioFiles, @ApplicationContext context: Context): Indexer =
        ManualIndexer(database, AndroidScanProvider(context), audio)

    @Provides
    @Singleton
    fun roomCatalog(database: JupiterDatabase, audio: AudioFiles, fallback: MissingArtwork,
                    @ApplicationContext context: Context): RoomCatalog =
        RoomCatalog(database.catalog(), audio, LocalLyrics(context), TagEditor(context, database, audio), fallback)

    @Provides
    fun catalog(catalog: RoomCatalog): Catalog = catalog

    @Provides
    fun sourceResolver(catalog: RoomCatalog): SourceResolver = catalog
}
