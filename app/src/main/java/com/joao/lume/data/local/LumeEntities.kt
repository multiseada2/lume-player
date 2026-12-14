package com.joao.lume.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "track_metadata_overrides")
data class TrackMetadataOverrideEntity(
    @PrimaryKey val trackId: String,
    val coverFilePath: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val title: String? = null,
    val albumArtist: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val composer: String? = null,
    val musicBrainzId: String? = null,
    val source: String = "manual",
    val writtenToFile: Boolean = false,
    val backupFilePath: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "artist_image_overrides")
data class ArtistImageOverrideEntity(
    @PrimaryKey val artistKey: String,
    val artistName: String,
    val imageFilePath: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "hidden_tracks")
data class HiddenTrackEntity(
    @PrimaryKey val trackId: String,
    val hiddenAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "youtube_music_links",
    indices = [Index("linkedLocalTrackId")]
)
data class YouTubeMusicLinkEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val url: String,
    val thumbnailUrl: String? = null,
    val isPlaylist: Boolean = false,
    val linkedLocalTrackId: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recent_searches")
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_local_tracks")
data class CachedLocalTrackEntity(
    @PrimaryKey val trackId: String,
    val mediaStoreId: Long,
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String = "",
    val genre: String = "",
    val composer: String = "",
    val albumId: Long,
    val durationMs: Long,
    val trackNumber: Int,
    val discNumber: Int = 0,
    val year: Int,
    val dateAddedSec: Long,
    val albumArtUri: String? = null,
    val artworkWidth: Int = 0,
    val artworkHeight: Int = 0,
    val hasValidArt: Boolean = false,
    val filePath: String? = null,
    val mimeType: String? = null
)

@Entity(tableName = "favorite_tracks")
data class FavoriteTrackEntity(
    @PrimaryKey val trackId: String,
    val addedAt: Long
)

@Entity(tableName = "track_play_stats")
data class TrackPlayStatsEntity(
    @PrimaryKey val trackId: String,
    val playCount: Int,
    val lastPlayedAt: Long
)

@Entity(
    tableName = "playback_history",
    indices = [Index("trackId"), Index("playedAt")]
)
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackId: String,
    val playedAt: Long
)

@Entity(tableName = "local_playlists")
data class LocalPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = LocalPlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("playlistId"), Index("trackId")]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: String,
    val position: Int,
    val addedAt: Long
)
