package com.joao.lume.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrackMetadataOverrideEntity::class,
        FavoriteTrackEntity::class,
        TrackPlayStatsEntity::class,
        PlaybackHistoryEntity::class,
        LocalPlaylistEntity::class,
        PlaylistTrackCrossRef::class
    ],
    version = 1,
    exportSchema = true
)
abstract class LumeDatabase : RoomDatabase() {
    abstract fun lumeDao(): LumeDao

    companion object {
        fun create(context: Context): LumeDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                LumeDatabase::class.java,
                "lume_music.db"
            ).fallbackToDestructiveMigration(dropAllTables = true).build()
        }
    }
}
