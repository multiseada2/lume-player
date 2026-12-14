package com.joao.lume.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LumeDao {
    // Metadata overrides (manual edits & enriched covers/tags)
    @Query("SELECT * FROM track_metadata_overrides")
    fun observeMetadataOverrides(): Flow<List<TrackMetadataOverrideEntity>>

    @Query("SELECT * FROM track_metadata_overrides")
    suspend fun getAllMetadataOverrides(): List<TrackMetadataOverrideEntity>

    @Query("SELECT * FROM track_metadata_overrides WHERE trackId = :trackId")
    suspend fun getMetadataOverride(trackId: String): TrackMetadataOverrideEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetadataOverride(entity: TrackMetadataOverrideEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetadataOverrides(entities: List<TrackMetadataOverrideEntity>)

    @Query("DELETE FROM track_metadata_overrides WHERE trackId = :trackId")
    suspend fun deleteMetadataOverride(trackId: String)

    @Query("DELETE FROM track_metadata_overrides")
    suspend fun clearAllMetadataOverrides()

    // Artist images
    @Query("SELECT * FROM artist_image_overrides")
    fun observeArtistImageOverrides(): Flow<List<ArtistImageOverrideEntity>>

    @Query("SELECT * FROM artist_image_overrides")
    suspend fun getAllArtistImageOverrides(): List<ArtistImageOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtistImageOverride(entity: ArtistImageOverrideEntity)

    @Query("DELETE FROM artist_image_overrides WHERE artistKey = :artistKey")
    suspend fun deleteArtistImageOverride(artistKey: String)

    @Query("DELETE FROM artist_image_overrides")
    suspend fun clearAllArtistImageOverrides()

    // Hidden tracks (excluded from library without deleting file)
    @Query("SELECT trackId FROM hidden_tracks")
    fun observeHiddenTrackIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun hideTrack(entity: HiddenTrackEntity)

    @Query("DELETE FROM hidden_tracks WHERE trackId = :trackId")
    suspend fun unhideTrack(trackId: String)

    @Query("DELETE FROM hidden_tracks")
    suspend fun clearHiddenTracks()

    // YouTube Music saved links & local-to-YTM associations
    @Query("SELECT * FROM youtube_music_links ORDER BY addedAt DESC")
    fun observeYouTubeMusicLinks(): Flow<List<YouTubeMusicLinkEntity>>

    @Query("SELECT * FROM youtube_music_links ORDER BY addedAt DESC")
    suspend fun getAllYouTubeMusicLinks(): List<YouTubeMusicLinkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertYouTubeMusicLink(entity: YouTubeMusicLinkEntity)

    @Query("DELETE FROM youtube_music_links WHERE id = :id")
    suspend fun deleteYouTubeMusicLink(id: String)

    @Query("DELETE FROM youtube_music_links WHERE linkedLocalTrackId = :trackId")
    suspend fun unlinkYouTubeMusicForTrack(trackId: String)

    // Recent searches
    @Query("SELECT * FROM recent_searches ORDER BY searchedAt DESC LIMIT :limit")
    fun observeRecentSearches(limit: Int = 20): Flow<List<RecentSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentSearch(entity: RecentSearchEntity)

    @Query("DELETE FROM recent_searches WHERE query = :query")
    suspend fun deleteRecentSearch(query: String)

    @Query("DELETE FROM recent_searches")
    suspend fun clearRecentSearches()

    // Cached local tracks for instant cold-start load
    @Query("SELECT * FROM cached_local_tracks ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAllCachedLocalTracks(): List<CachedLocalTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedLocalTracks(tracks: List<CachedLocalTrackEntity>)

    @Query("DELETE FROM cached_local_tracks")
    suspend fun clearCachedLocalTracks()

    @Transaction
    suspend fun replaceCachedLocalTracks(tracks: List<CachedLocalTrackEntity>) {
        clearCachedLocalTracks()
        if (tracks.isNotEmpty()) {
            upsertCachedLocalTracks(tracks)
        }
    }

    // Favorites
    @Query("SELECT trackId FROM favorite_tracks ORDER BY addedAt DESC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Query("SELECT * FROM favorite_tracks ORDER BY addedAt DESC")
    suspend fun getAllFavorites(): List<FavoriteTrackEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_tracks WHERE trackId = :trackId)")
    suspend fun isFavorite(trackId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entity: FavoriteTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorites(entities: List<FavoriteTrackEntity>)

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

    @Query("SELECT * FROM playback_history ORDER BY playedAt DESC LIMIT :limit")
    suspend fun getRecentHistoryEntries(limit: Int = 200): List<PlaybackHistoryEntity>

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

    @Query("DELETE FROM playback_history")
    suspend fun clearHistory()

    @Transaction
    suspend fun recordPlaybackTransaction(trackId: String, now: Long) {
        val existing = getPlayStats(trackId)
        upsertPlayStats(
            TrackPlayStatsEntity(
                trackId = trackId,
                playCount = (existing?.playCount ?: 0) + 1,
                lastPlayedAt = now
            )
        )
        insertHistory(PlaybackHistoryEntity(trackId = trackId, playedAt = now))
        trimHistory()
    }

    // Local playlists
    @Query("SELECT * FROM local_playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<LocalPlaylistEntity>>

    @Query("SELECT * FROM local_playlists ORDER BY createdAt DESC")
    suspend fun getAllPlaylists(): List<LocalPlaylistEntity>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId, position ASC")
    fun observeAllPlaylistEntries(): Flow<List<PlaylistTrackCrossRef>>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId, position ASC")
    suspend fun getAllPlaylistEntries(): List<PlaylistTrackCrossRef>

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
