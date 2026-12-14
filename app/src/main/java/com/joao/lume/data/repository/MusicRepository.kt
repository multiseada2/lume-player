package com.joao.lume.data.repository

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.joao.lume.data.local.ArtistImageOverrideEntity
import com.joao.lume.data.local.CachedLocalTrackEntity
import com.joao.lume.data.local.FavoriteTrackEntity
import com.joao.lume.data.local.HiddenTrackEntity
import com.joao.lume.data.local.LocalPlaylistEntity
import com.joao.lume.data.local.LumeDao
import com.joao.lume.data.local.PlaylistTrackCrossRef
import com.joao.lume.data.local.RecentSearchEntity
import com.joao.lume.data.local.TrackMetadataOverrideEntity
import com.joao.lume.data.mediastore.MediaStoreMusicScanner
import com.joao.lume.data.settings.LumePreferencesRepository
import com.joao.lume.domain.model.AlbumSummary
import com.joao.lume.domain.model.ArtistSummary
import com.joao.lume.domain.model.LocalPlaylist
import com.joao.lume.domain.model.MetadataEditOrigin
import com.joao.lume.domain.model.SortOption
import com.joao.lume.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext
import java.io.File

enum class LibraryLoadState {
    IDLE,
    SCANNING,
    PERMISSION_REQUIRED,
    READY,
    ERROR
}

sealed interface DeleteFileResult {
    data object Deleted : DeleteFileResult
    data class PermissionRequired(val intentSender: IntentSender) : DeleteFileResult
    data class Error(val message: String) : DeleteFileResult
}

/**
 * Optimized V2 MusicRepository:
 * - Instant cold-start from Room [CachedLocalTrackEntity] before MediaStore scan finishes.
 * - Single shared [tracks] Flow computed on [Dispatchers.Default] (zero duplicate merges on Main).
 * - Pre-validates enriched cover files off-thread so Compose UI never runs File.exists() on Main.
 * - Incremental single-track & batch metadata edits without rescanning MediaStore.
 */
class MusicRepository(
    private val context: Context,
    private val scanner: MediaStoreMusicScanner,
    private val dao: LumeDao,
    private val preferencesRepository: LumePreferencesRepository
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val rawTracks = MutableStateFlow<List<Track>>(emptyList())

    private val _loadState = MutableStateFlow(LibraryLoadState.IDLE)
    val loadState: StateFlow<LibraryLoadState> = _loadState.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val artistImageOverrides: Flow<Map<String, String>> = dao.observeArtistImageOverrides()
        .map { list ->
            list.mapNotNull { entity ->
                val f = File(entity.imageFilePath)
                if (f.exists() && f.length() > 0L) entity.artistKey to entity.imageFilePath else null
            }.toMap()
        }
        .flowOn(Dispatchers.IO)

    val recentSearches: Flow<List<String>> = dao.observeRecentSearches(limit = 15)
        .map { list -> list.map { it.query } }

    private val roomOverlayFlow = combine(
        dao.observeMetadataOverrides(),
        dao.observeFavoriteIds(),
        dao.observePlayStats(),
        dao.observeHiddenTrackIds(),
        dao.observeYouTubeMusicLinks()
    ) { overrides, favoriteIds, stats, hiddenIds, ytLinks ->
        RoomOverlays(
            overrideMap = overrides.associateBy { it.trackId },
            favoriteSet = favoriteIds.toHashSet(),
            statsMap = stats.associateBy { it.trackId },
            hiddenSet = hiddenIds.toHashSet(),
            ytUrlByTrackId = ytLinks
                .filter { !it.linkedLocalTrackId.isNullOrBlank() }
                .associate { it.linkedLocalTrackId!! to it.url }
        )
    }.flowOn(Dispatchers.Default)

    val tracks: Flow<List<Track>> = combine(
        rawTracks,
        roomOverlayFlow,
        preferencesRepository.settings
    ) { scanned, overlays, settings ->
        val coverValidCache = HashMap<String, Boolean>()
        val merged = scanned.mapNotNull { track ->
            if (track.id in overlays.hiddenSet) return@mapNotNull null

            val ov = overlays.overrideMap[track.id]
            val st = overlays.statsMap[track.id]
            val coverPath = ov?.coverFilePath
            val hasValidEnrichedCover = if (!coverPath.isNullOrBlank()) {
                coverValidCache.getOrPut(coverPath) {
                    val file = File(coverPath)
                    file.exists() && file.length() > 0L
                }
            } else {
                false
            }
            val origin = when {
                ov == null -> MetadataEditOrigin.ORIGINAL
                ov.writtenToFile -> MetadataEditOrigin.FILE_WRITTEN
                else -> MetadataEditOrigin.APP_DB_ONLY
            }
            val issues = Track.computeMetadataIssues(
                hasEnrichedCover = hasValidEnrichedCover,
                hasValidArt = track.hasValidArt,
                artworkWidth = track.artworkWidth,
                artworkHeight = track.artworkHeight,
                enrichedArtist = ov?.artist,
                artist = track.artist,
                enrichedAlbum = ov?.album,
                album = track.album
            )

            track.copy(
                enrichedCoverPath = coverPath,
                hasValidEnrichedCover = hasValidEnrichedCover,
                enrichedArtist = ov?.artist,
                enrichedAlbum = ov?.album,
                enrichedTitle = ov?.title,
                enrichedAlbumArtist = ov?.albumArtist,
                enrichedGenre = ov?.genre,
                enrichedYear = ov?.year,
                enrichedTrackNumber = ov?.trackNumber,
                enrichedDiscNumber = ov?.discNumber,
                enrichedComposer = ov?.composer,
                metadataOrigin = origin,
                backupFilePath = ov?.backupFilePath,
                isFavorite = track.id in overlays.favoriteSet,
                playCount = st?.playCount ?: 0,
                lastPlayedAt = st?.lastPlayedAt ?: 0L,
                youtubeMusicUrl = overlays.ytUrlByTrackId[track.id],
                precomputedMetadataIssues = issues
            )
        }

        if (settings.showDuplicateTracks) {
            merged
        } else {
            merged.distinctBy {
                "${it.displayTitle.lowercase()}::${it.displayArtist.lowercase()}::${it.durationMs / 2000L}"
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .shareIn(repoScope, SharingStarted.WhileSubscribed(5000L), replay = 1)

    val recentTracks: Flow<List<Track>> = combine(
        tracks,
        dao.observeRecentTrackIds(limit = 30)
    ) { allTracks, recentIds ->
        val byId = allTracks.associateBy { it.id }
        recentIds.mapNotNull { byId[it] }
    }.flowOn(Dispatchers.Default)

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
    }.flowOn(Dispatchers.Default)

    fun hasAudioPermission(): Boolean = scanner.hasAudioPermission()

    fun requiredAudioPermission(): String = scanner.requiredAudioPermission()

    fun observeMediaStoreChanges(): Flow<Unit> = scanner.observeMediaStoreChanges()

    suspend fun loadCachedLibraryIfEmpty() = withContext(Dispatchers.IO) {
        if (rawTracks.value.isNotEmpty() || !scanner.hasAudioPermission()) return@withContext
        val cached = dao.getAllCachedLocalTracks()
        if (cached.isNotEmpty()) {
            rawTracks.value = cached.map { it.toDomainTrack() }
            _loadState.value = LibraryLoadState.READY
        }
    }

    suspend fun refreshLibrary() {
        if (!scanner.hasAudioPermission()) {
            rawTracks.value = emptyList()
            _loadState.value = LibraryLoadState.PERMISSION_REQUIRED
            _errorMessage.value = null
            return
        }

        // Load cached snapshot first so UI shows music immediately on cold start
        loadCachedLibraryIfEmpty()
        if (rawTracks.value.isEmpty()) {
            _loadState.value = LibraryLoadState.SCANNING
        }
        _errorMessage.value = null

        val settings = preferencesRepository.settings.value
        when (val result = scanner.scanTracks(settings)) {
            MediaStoreMusicScanner.ScanResult.PermissionRequired -> {
                rawTracks.value = emptyList()
                _loadState.value = LibraryLoadState.PERMISSION_REQUIRED
            }
            is MediaStoreMusicScanner.ScanResult.Success -> {
                rawTracks.value = result.tracks
                _loadState.value = LibraryLoadState.READY
                withContext(Dispatchers.IO) {
                    dao.replaceCachedLocalTracks(result.tracks.map { it.toCachedEntity() })
                }
            }
            is MediaStoreMusicScanner.ScanResult.Error -> {
                _errorMessage.value = result.message
                if (rawTracks.value.isEmpty()) {
                    _loadState.value = LibraryLoadState.ERROR
                }
            }
        }
    }

    /**
     * Incremental single-track metadata update: updates Room directly without rescanning MediaStore!
     */
    suspend fun saveSingleMetadataOverride(entity: TrackMetadataOverrideEntity) = withContext(Dispatchers.IO) {
        dao.upsertMetadataOverride(entity)
    }

    suspend fun saveMetadataOverrides(overrides: List<TrackMetadataOverrideEntity>) = withContext(Dispatchers.IO) {
        if (overrides.isNotEmpty()) {
            dao.upsertMetadataOverrides(overrides)
        }
    }

    suspend fun getMetadataOverride(trackId: String): TrackMetadataOverrideEntity? = withContext(Dispatchers.IO) {
        dao.getMetadataOverride(trackId)
    }

    suspend fun restoreTrackMetadata(trackId: String) = withContext(Dispatchers.IO) {
        dao.deleteMetadataOverride(trackId)
    }

    suspend fun restoreAllMetadataOverrides() = withContext(Dispatchers.IO) {
        dao.clearAllMetadataOverrides()
        dao.clearAllArtistImageOverrides()
    }

    suspend fun saveArtistImage(artistKey: String, artistName: String, imageFilePath: String) = withContext(Dispatchers.IO) {
        dao.upsertArtistImageOverride(
            ArtistImageOverrideEntity(
                artistKey = artistKey,
                artistName = artistName,
                imageFilePath = imageFilePath,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun restoreArtistImage(artistKey: String) = withContext(Dispatchers.IO) {
        dao.deleteArtistImageOverride(artistKey)
    }

    suspend fun hideTrackFromLibrary(trackId: String) = withContext(Dispatchers.IO) {
        dao.hideTrack(HiddenTrackEntity(trackId = trackId))
    }

    suspend fun restoreHiddenTracks() = withContext(Dispatchers.IO) {
        dao.clearHiddenTracks()
    }

    suspend fun deleteOriginalAudioFile(track: Track): DeleteFileResult = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pendingIntent = MediaStore.createDeleteRequest(
                    context.contentResolver,
                    listOf(track.contentUri)
                )
                DeleteFileResult.PermissionRequired(pendingIntent.intentSender)
            } else {
                val deleted = context.contentResolver.delete(track.contentUri, null, null)
                if (deleted > 0) {
                    rawTracks.value = rawTracks.value.filterNot { it.id == track.id }
                    DeleteFileResult.Deleted
                } else {
                    DeleteFileResult.Error("Não foi possível excluir o arquivo no sistema.")
                }
            }
        } catch (t: Throwable) {
            DeleteFileResult.Error(t.message ?: "Erro ao solicitar exclusão do arquivo.")
        }
    }

    fun removeTrackFromInMemoryList(trackId: String) {
        rawTracks.value = rawTracks.value.filterNot { it.id == trackId }
    }

    suspend fun toggleFavorite(trackId: String): Boolean = withContext(Dispatchers.IO) {
        val currentlyFav = dao.isFavorite(trackId)
        if (currentlyFav) {
            dao.removeFavorite(trackId)
            false
        } else {
            dao.addFavorite(FavoriteTrackEntity(trackId = trackId, addedAt = System.currentTimeMillis()))
            true
        }
    }

    suspend fun recordPlayback(trackId: String) = withContext(Dispatchers.IO) {
        if (!preferencesRepository.settings.value.savePlaybackHistory) return@withContext
        dao.recordPlaybackTransaction(trackId, System.currentTimeMillis())
    }

    suspend fun clearPlaybackHistory() = withContext(Dispatchers.IO) {
        dao.clearHistory()
    }

    suspend fun recordRecentSearch(query: String) = withContext(Dispatchers.IO) {
        if (!preferencesRepository.settings.value.saveRecentSearches) return@withContext
        val clean = query.trim()
        if (clean.length >= 2) {
            dao.upsertRecentSearch(RecentSearchEntity(query = clean, searchedAt = System.currentTimeMillis()))
        }
    }

    suspend fun clearRecentSearches() = withContext(Dispatchers.IO) {
        dao.clearRecentSearches()
    }

    suspend fun createPlaylist(name: String, initialTrackId: String? = null): Long = withContext(Dispatchers.IO) {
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
        playlistId
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: String) = withContext(Dispatchers.IO) {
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

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) = withContext(Dispatchers.IO) {
        dao.removeTrackFromPlaylist(playlistId, trackId)
    }

    private data class RoomOverlays(
        val overrideMap: Map<String, TrackMetadataOverrideEntity>,
        val favoriteSet: Set<String>,
        val statsMap: Map<String, com.joao.lume.data.local.TrackPlayStatsEntity>,
        val hiddenSet: Set<String>,
        val ytUrlByTrackId: Map<String, String>
    )

    companion object {
        fun sortTracks(tracks: List<Track>, sortOption: SortOption): List<Track> {
            return when (sortOption) {
                SortOption.TITLE -> tracks.sortedBy { it.displayTitle.lowercase() }
                SortOption.ARTIST -> tracks.sortedWith(
                    compareBy<Track> { it.displayArtist.lowercase() }
                        .thenBy { it.displayAlbum.lowercase() }
                        .thenBy { it.displayDiscNumber }
                        .thenBy { it.displayTrackNumber }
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
                .groupBy { "${it.displayAlbum.lowercase()}::${it.displayAlbumArtist.lowercase()}" }
                .map { (key, list) ->
                    val ordered = list.sortedWith(
                        compareBy<Track> { it.displayDiscNumber }
                            .thenBy { it.displayTrackNumber }
                            .thenBy { it.displayTitle.lowercase() }
                    )
                    val first = ordered.first()
                    AlbumSummary(
                        key = key,
                        name = first.displayAlbum,
                        artist = first.displayAlbumArtist,
                        artworkModel = ordered.firstOrNull { it.effectiveArtworkModel != null }?.effectiveArtworkModel,
                        trackCount = ordered.size,
                        year = ordered.maxOfOrNull { it.displayYear } ?: 0,
                        tracks = ordered
                    )
                }
                .sortedBy { it.name.lowercase() }
        }

        fun groupArtists(
            tracks: List<Track>,
            artistImages: Map<String, String> = emptyMap()
        ): List<ArtistSummary> {
            return tracks
                .groupBy { it.displayArtist.lowercase() }
                .map { (key, list) ->
                    val ordered = list.sortedBy { it.displayTitle.lowercase() }
                    val albumCount = ordered.map { it.displayAlbum.lowercase() }.distinct().size
                    ArtistSummary(
                        key = key,
                        name = ordered.first().displayArtist,
                        artworkModel = ordered.firstOrNull { it.effectiveArtworkModel != null }?.effectiveArtworkModel,
                        customImagePath = artistImages[key],
                        albumCount = albumCount,
                        trackCount = ordered.size,
                        tracks = ordered
                    )
                }
                .sortedBy { it.name.lowercase() }
        }

        private fun Track.toCachedEntity(): CachedLocalTrackEntity = CachedLocalTrackEntity(
            trackId = id,
            mediaStoreId = mediaStoreId,
            contentUri = contentUri.toString(),
            title = title,
            artist = artist,
            album = album,
            albumArtist = albumArtist,
            genre = genre,
            composer = composer,
            albumId = albumId,
            durationMs = durationMs,
            trackNumber = trackNumber,
            discNumber = discNumber,
            year = year,
            dateAddedSec = dateAddedSec,
            albumArtUri = albumArtUri?.toString(),
            artworkWidth = artworkWidth,
            artworkHeight = artworkHeight,
            hasValidArt = hasValidArt,
            filePath = filePath,
            mimeType = mimeType
        )

        private fun CachedLocalTrackEntity.toDomainTrack(): Track = Track(
            id = trackId,
            mediaStoreId = mediaStoreId,
            contentUri = Uri.parse(contentUri),
            title = title,
            artist = artist,
            album = album,
            albumArtist = albumArtist,
            genre = genre,
            composer = composer,
            albumId = albumId,
            durationMs = durationMs,
            trackNumber = trackNumber,
            discNumber = discNumber,
            year = year,
            dateAddedSec = dateAddedSec,
            albumArtUri = albumArtUri?.let(Uri::parse),
            artworkWidth = artworkWidth,
            artworkHeight = artworkHeight,
            hasValidArt = hasValidArt,
            filePath = filePath,
            mimeType = mimeType
        )
    }
}
