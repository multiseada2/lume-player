package com.joao.lume.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrackMetadataOverrideEntity::class,
        ArtistImageOverrideEntity::class,
        HiddenTrackEntity::class,
        YouTubeMusicLinkEntity::class,
        RecentSearchEntity::class,
        CachedLocalTrackEntity::class,
        FavoriteTrackEntity::class,
        TrackPlayStatsEntity::class,
        PlaybackHistoryEntity::class,
        LocalPlaylistEntity::class,
        PlaylistTrackCrossRef::class
    ],
    version = 2,
    exportSchema = true
)
abstract class LumeDatabase : RoomDatabase() {
    abstract fun lumeDao(): LumeDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE track_metadata_overrides ADD COLUMN albumArtist TEXT")
                db.execSQL("ALTER TABLE track_metadata_overrides ADD COLUMN genre TEXT")
                db.execSQL("ALTER TABLE track_metadata_overrides ADD COLUMN year INTEGER")
                db.execSQL("ALTER TABLE track_metadata_overrides ADD COLUMN trackNumber INTEGER")
                db.execSQL("ALTER TABLE track_metadata_overrides ADD COLUMN discNumber INTEGER")
                db.execSQL("ALTER TABLE track_metadata_overrides ADD COLUMN composer TEXT")
                db.execSQL("ALTER TABLE track_metadata_overrides ADD COLUMN writtenToFile INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE track_metadata_overrides ADD COLUMN backupFilePath TEXT")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS artist_image_overrides (
                        artistKey TEXT NOT NULL PRIMARY KEY,
                        artistName TEXT NOT NULL,
                        imageFilePath TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS hidden_tracks (
                        trackId TEXT NOT NULL PRIMARY KEY,
                        hiddenAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS youtube_music_links (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        url TEXT NOT NULL,
                        thumbnailUrl TEXT,
                        isPlaylist INTEGER NOT NULL DEFAULT 0,
                        linkedLocalTrackId TEXT,
                        addedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_youtube_music_links_linkedLocalTrackId ON youtube_music_links(linkedLocalTrackId)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS recent_searches (
                        query TEXT NOT NULL PRIMARY KEY,
                        searchedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_local_tracks (
                        trackId TEXT NOT NULL PRIMARY KEY,
                        mediaStoreId INTEGER NOT NULL,
                        contentUri TEXT NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        album TEXT NOT NULL,
                        albumArtist TEXT NOT NULL DEFAULT '',
                        genre TEXT NOT NULL DEFAULT '',
                        composer TEXT NOT NULL DEFAULT '',
                        albumId INTEGER NOT NULL,
                        durationMs INTEGER NOT NULL,
                        trackNumber INTEGER NOT NULL,
                        discNumber INTEGER NOT NULL DEFAULT 0,
                        year INTEGER NOT NULL,
                        dateAddedSec INTEGER NOT NULL,
                        albumArtUri TEXT,
                        artworkWidth INTEGER NOT NULL DEFAULT 0,
                        artworkHeight INTEGER NOT NULL DEFAULT 0,
                        hasValidArt INTEGER NOT NULL DEFAULT 0,
                        filePath TEXT,
                        mimeType TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_history_trackId ON playback_history(trackId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_history_playedAt ON playback_history(playedAt)")
            }
        }

        fun create(context: Context): LumeDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                LumeDatabase::class.java,
                "lume_music.db"
            )
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
