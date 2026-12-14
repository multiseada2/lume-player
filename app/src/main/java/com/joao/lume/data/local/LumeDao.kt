package com.joao.lume.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LumeDao {
    // Metadata overrides (enriched covers & tags)
    @Query("SELECT * FROM track_metadata_overrides")
    fun observeMetadataOverrides(): Flow<List<TrackMetadataOverrideEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetadataOverride(entity: TrackMetadataOverrideEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetadataOverrides(entities: List<TrackMetadataOverrideEntity>)

    // Favorites
    @Query("SELECT trackId FROM favorite_tracks ORDER BY addedAt DESC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_tracks WHERE trackId = :trackId)")
    suspend fun isFavorite(trackId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entity: FavoriteTrackEntity)

    @Query("DELETE FROM favorite_tracks WHERE trackId = :trackId")
    suspend fun removeFavorite(trackId: String)

    // Play stats & history
    @Query("SELECT * FROM track_play_stats")
    fun observePlayStats(): Flow<List<TrackPlayStatsEntity>>

    @Query("SELECT * FROM track_play_stats WHERE trackId = :trackId")
    suspend fun getPlayStats(trackId: String): TrackPlayStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlayStats(stats: TrackPlayStatsEntity)

    @Insert
    suspend fun insertHistory(entry: PlaybackHistoryEntity)

    @Query(
        """
        SELECT trackId FROM playback_history
        GROUP BY trackId
        ORDER BY MAX(playedAt) DESC
        LIMIT :limit
        """
    )
    fun observeRecentTrackIds(limit: Int = 30): Flow<List<String>>

    @Query("DELETE FROM playback_history WHERE id NOT IN (SELECT id FROM playback_history ORDER BY playedAt DESC LIMIT 200)")
    suspend fun trimHistory()

    // Local playlists
    @Query("SELECT * FROM local_playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<LocalPlaylistEntity>>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId, position ASC")
    fun observeAllPlaylistEntries(): Flow<List<PlaylistTrackCrossRef>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: LocalPlaylistEntity): Long

    @Query("DELETE FROM local_playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getMaxPlaylistPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTrackToPlaylist(ref: PlaylistTrackCrossRef)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String)
}
