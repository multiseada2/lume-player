package com.joao.lume.data.repository

import com.joao.lume.data.local.FavoriteTrackEntity
import com.joao.lume.data.local.LocalPlaylistEntity
import com.joao.lume.data.local.LumeDao
import com.joao.lume.data.local.PlaybackHistoryEntity
import com.joao.lume.data.local.PlaylistTrackCrossRef
import com.joao.lume.data.local.TrackMetadataOverrideEntity
import com.joao.lume.data.local.TrackPlayStatsEntity
import com.joao.lume.data.mediastore.MediaStoreMusicScanner
import com.joao.lume.domain.model.AlbumSummary
import com.joao.lume.domain.model.ArtistSummary
import com.joao.lume.domain.model.LocalPlaylist
import com.joao.lume.domain.model.SortOption
import com.joao.lume.domain.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine

enum class LibraryLoadState {
    IDLE,
    SCANNING,
    PERMISSION_REQUIRED,
    READY,
    ERROR
}

class MusicRepository(
    private val scanner: MediaStoreMusicScanner,
    private val dao: LumeDao
) {
    private val rawTracks = MutableStateFlow<List<Track>>(emptyList())

    private val _loadState = MutableStateFlow(LibraryLoadState.IDLE)
    val loadState: StateFlow<LibraryLoadState> = _loadState.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val tracks: Flow<List<Track>> = combine(
        rawTracks,
        dao.observeMetadataOverrides(),
        dao.observeFavoriteIds(),
        dao.observePlayStats()
    ) { scanned, overrides, favoriteIds, stats ->
        val overrideMap = overrides.associateBy { it.trackId }
        val favoriteSet = favoriteIds.toHashSet()
        val statsMap = stats.associateBy { it.trackId }

        scanned.map { track ->
            val ov = overrideMap[track.id]
            val st = statsMap[track.id]
            track.copy(
                enrichedCoverPath = ov?.coverFilePath,
                enrichedArtist = ov?.artist,
                enrichedAlbum = ov?.album,
                enrichedTitle = ov?.title,
                isFavorite = track.id in favoriteSet,
                playCount = st?.playCount ?: 0,
                lastPlayedAt = st?.lastPlayedAt ?: 0L
            )
        }
    }

    val recentTracks: Flow<List<Track>> = combine(
        tracks,
        dao.observeRecentTrackIds(limit = 30)
    ) { allTracks, recentIds ->
        val byId = allTracks.associateBy { it.id }
        recentIds.mapNotNull { byId[it] }
    }

    val playlists: Flow<List<LocalPlaylist>> = combine(
        tracks,
        dao.observePlaylists(),
        dao.observeAllPlaylistEntries()
    ) { allTracks, playlistEntities, refs ->
        val trackMap = allTracks.associateBy { it.id }
        val refsByPlaylist = refs.groupBy { it.playlistId }
        playlistEntities.map { entity ->
            val items = refsByPlaylist[entity.id]
                .orEmpty()
                .sortedBy { it.position }
                .mapNotNull { trackMap[it.trackId] }
            LocalPlaylist(
                id = entity.id,
                name = entity.name,
                createdAt = entity.createdAt,
                tracks = items
            )
        }
    }

    fun hasAudioPermission(): Boolean = scanner.hasAudioPermission()

    fun requiredAudioPermission(): String = scanner.requiredAudioPermission()

    fun observeMediaStoreChanges(): Flow<Unit> = scanner.observeMediaStoreChanges()

    suspend fun refreshLibrary() {
        if (!scanner.hasAudioPermission()) {
            rawTracks.value = emptyList()
            _loadState.value = LibraryLoadState.PERMISSION_REQUIRED
            _errorMessage.value = null
            return
        }

        _loadState.value = LibraryLoadState.SCANNING
        _errorMessage.value = null

        when (val result = scanner.scanTracks()) {
            MediaStoreMusicScanner.ScanResult.PermissionRequired -> {
                rawTracks.value = emptyList()
                _loadState.value = LibraryLoadState.PERMISSION_REQUIRED
            }
            is MediaStoreMusicScanner.ScanResult.Success -> {
                rawTracks.value = result.tracks
                _loadState.value = LibraryLoadState.READY
            }
            is MediaStoreMusicScanner.ScanResult.Error -> {
                _errorMessage.value = result.message
                _loadState.value = LibraryLoadState.ERROR
            }
        }
    }

    suspend fun toggleFavorite(trackId: String): Boolean {
        val currentlyFav = dao.isFavorite(trackId)
        return if (currentlyFav) {
            dao.removeFavorite(trackId)
            false
        } else {
            dao.addFavorite(FavoriteTrackEntity(trackId = trackId, addedAt = System.currentTimeMillis()))
            true
        }
    }

    suspend fun recordPlayback(trackId: String) {
        val now = System.currentTimeMillis()
        val existing = dao.getPlayStats(trackId)
        dao.upsertPlayStats(
            TrackPlayStatsEntity(
                trackId = trackId,
                playCount = (existing?.playCount ?: 0) + 1,
                lastPlayedAt = now
            )
        )
        dao.insertHistory(PlaybackHistoryEntity(trackId = trackId, playedAt = now))
        dao.trimHistory()
    }

    suspend fun saveMetadataOverrides(overrides: List<TrackMetadataOverrideEntity>) {
        if (overrides.isNotEmpty()) {
            dao.upsertMetadataOverrides(overrides)
        }
    }

    suspend fun createPlaylist(name: String, initialTrackId: String? = null): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty())
        val now = System.currentTimeMillis()
        val playlistId = dao.insertPlaylist(LocalPlaylistEntity(name = cleanName, createdAt = now))
        if (initialTrackId != null) {
            dao.addTrackToPlaylist(
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    trackId = initialTrackId,
                    position = 0,
                    addedAt = now
                )
            )
        }
        return playlistId
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: String) {
        val nextPos = dao.getMaxPlaylistPosition(playlistId) + 1
        dao.addTrackToPlaylist(
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackId = trackId,
                position = nextPos,
                addedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        dao.removeTrackFromPlaylist(playlistId, trackId)
    }

    companion object {
        fun sortTracks(tracks: List<Track>, sortOption: SortOption): List<Track> {
            return when (sortOption) {
                SortOption.TITLE -> tracks.sortedBy { it.displayTitle.lowercase() }
                SortOption.ARTIST -> tracks.sortedWith(
                    compareBy<Track> { it.displayArtist.lowercase() }
                        .thenBy { it.displayAlbum.lowercase() }
                        .thenBy { it.trackNumber }
                )
                SortOption.DATE_ADDED -> tracks.sortedByDescending { it.dateAddedSec }
                SortOption.MOST_PLAYED -> tracks.sortedWith(
                    compareByDescending<Track> { it.playCount }
                        .thenByDescending { it.lastPlayedAt }
                        .thenBy { it.displayTitle.lowercase() }
                )
            }
        }

        fun groupAlbums(tracks: List<Track>): List<AlbumSummary> {
            return tracks
                .groupBy { "${it.displayAlbum.lowercase()}::${it.displayArtist.lowercase()}" }
                .map { (key, list) ->
                    val ordered = list.sortedWith(compareBy<Track> { it.trackNumber }.thenBy { it.displayTitle.lowercase() })
                    val first = ordered.first()
                    AlbumSummary(
                        key = key,
                        name = first.displayAlbum,
                        artist = first.displayArtist,
                        artworkModel = ordered.firstOrNull { it.effectiveArtworkModel != null }?.effectiveArtworkModel,
                        trackCount = ordered.size,
                        year = ordered.maxOfOrNull { it.year } ?: 0,
                        tracks = ordered
                    )
                }
                .sortedBy { it.name.lowercase() }
        }

        fun groupArtists(tracks: List<Track>): List<ArtistSummary> {
            return tracks
                .groupBy { it.displayArtist.lowercase() }
                .map { (key, list) ->
                    val ordered = list.sortedBy { it.displayTitle.lowercase() }
                    val albumCount = ordered.map { it.displayAlbum.lowercase() }.distinct().size
                    ArtistSummary(
                        key = key,
                        name = ordered.first().displayArtist,
                        artworkModel = ordered.firstOrNull { it.effectiveArtworkModel != null }?.effectiveArtworkModel,
                        albumCount = albumCount,
                        trackCount = ordered.size,
                        tracks = ordered
                    )
                }
                .sortedBy { it.name.lowercase() }
        }
    }
}
