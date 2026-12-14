package com.joao.lume.ui

import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.joao.lume.data.artwork.ArtworkSearchClient
import com.joao.lume.data.backup.BackupOptions
import com.joao.lume.data.enrichment.EnrichmentStepState
import com.joao.lume.data.enrichment.LibraryAuditSummary
import com.joao.lume.data.enrichment.LibraryEnrichmentCoordinator
import com.joao.lume.data.local.TrackMetadataOverrideEntity
import com.joao.lume.data.metadata.AudioFormatSupport
import com.joao.lume.data.metadata.EditableMetadata
import com.joao.lume.data.metadata.TagWriteResult
import com.joao.lume.data.repository.DeleteFileResult
import com.joao.lume.data.repository.LibraryLoadState
import com.joao.lume.data.repository.MusicRepository
import com.joao.lume.data.settings.LumeSettings
import com.joao.lume.data.settings.StorageUsageSnapshot
import com.joao.lume.data.youtube.YouTubeMusicEnvironmentStatus
import com.joao.lume.di.AppContainer
import com.joao.lume.domain.model.AlbumSummary
import com.joao.lume.domain.model.ArtistSummary
import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.LocalPlaylist
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.SortOption
import com.joao.lume.domain.model.Track
import com.joao.lume.spotify.SpotifyConnectionStatus
import com.joao.lume.ui.screens.MetadataEditSubmission
import com.joao.lume.ui.theme.DynamicArtworkPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class LibrarySection(val label: String) {
    SONGS("Músicas"),
    ALBUMS("Álbuns"),
    ARTISTS("Artistas"),
    PLAYLISTS("Playlists"),
    FAVORITES("Favoritos"),
    RECENTS("Recentes")
}

data class SearchResults(
    val query: String = "",
    val tracks: List<Track> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList()
) {
    val isEmpty: Boolean get() = tracks.isEmpty() && albums.isEmpty() && artists.isEmpty()
}

data class ArtworkSearchSession(
    val initialQuery: String,
    val suggestions: List<String>,
    val forArtist: Boolean,
    val filePrefix: String,
    val directApplyTracks: List<Track> = emptyList()
)

sealed interface SystemActionEvent {
    data class RequestWriteOrDeletePermission(val intentSender: IntentSender, val reason: String) : SystemActionEvent
    data class LaunchGalleryPicker(val forArtist: Boolean) : SystemActionEvent
    data class LaunchBackupExport(val options: BackupOptions) : SystemActionEvent
    data object LaunchBackupImport : SystemActionEvent
}

class LumeViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val repository = container.musicRepository
    private val playbackController = container.playbackController
    private val paletteExtractor = container.paletteExtractor
    private val spotifyController = container.spotifyController
    private val youtubeMusicProvider = container.youtubeMusicProvider
    private val preferencesRepository = container.preferencesRepository
    private val tokenStore = container.secureTokenStore
    private val storageManager = container.storageManager
    private val backupManager = container.backupManager
    private val audioTagWriter = container.audioTagWriter
    val artworkSearchClient: ArtworkSearchClient = container.artworkSearchClient

    private val enrichmentCoordinator = LibraryEnrichmentCoordinator(
        client = container.enrichmentClient,
        repository = repository,
        scope = viewModelScope
    )

    val settings: StateFlow<LumeSettings> = preferencesRepository.settings
    val libraryLoadState: StateFlow<LibraryLoadState> = repository.loadState
    val libraryErrorMessage: StateFlow<String?> = repository.errorMessage
    val playbackState: StateFlow<PlaybackState> = playbackController.state
    val playbackPositionMs: StateFlow<Long> = playbackController.positionMs
    val sleepTimerRemainingMs: StateFlow<Long?> = playbackController.sleepTimerRemainingMs
    val spotifyStatus: StateFlow<SpotifyConnectionStatus> = spotifyController.status
    val enrichmentState: StateFlow<EnrichmentStepState> = enrichmentCoordinator.state

    private val _youtubeStatus = MutableStateFlow(youtubeMusicProvider.currentStatus())
    val youtubeStatus: StateFlow<YouTubeMusicEnvironmentStatus> = _youtubeStatus.asStateFlow()

    val youtubeSavedLinks: StateFlow<List<ExternalMusicItem>> = youtubeMusicProvider.savedLinks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _youtubeSearchResults = MutableStateFlow<List<ExternalMusicItem>>(emptyList())
    val youtubeSearchResults: StateFlow<List<ExternalMusicItem>> = _youtubeSearchResults.asStateFlow()

    private val _isYoutubeSearching = MutableStateFlow(false)
    val isYoutubeSearching: StateFlow<Boolean> = _isYoutubeSearching.asStateFlow()

    private val _youtubeActivePlaylist = MutableStateFlow<com.joao.lume.domain.provider.ExternalPlaylistPage?>(null)
    val youtubeActivePlaylist: StateFlow<com.joao.lume.domain.provider.ExternalPlaylistPage?> = _youtubeActivePlaylist.asStateFlow()

    private val _isLoadingYoutubePlaylist = MutableStateFlow(false)
    val isLoadingYoutubePlaylist: StateFlow<Boolean> = _isLoadingYoutubePlaylist.asStateFlow()

    private val _storageUsage = MutableStateFlow(StorageUsageSnapshot())
    val storageUsage: StateFlow<StorageUsageSnapshot> = _storageUsage.asStateFlow()

    private val _sortOption = MutableStateFlow(preferencesRepository.settings.value.defaultSortOption)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _selectedLibrarySection = MutableStateFlow(LibrarySection.SONGS)
    val selectedLibrarySection: StateFlow<LibrarySection> = _selectedLibrarySection.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val recentSearches: StateFlow<List<String>> = repository.recentSearches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _dynamicPalette = MutableStateFlow(DynamicArtworkPalette())
    val dynamicPalette: StateFlow<DynamicArtworkPalette> = _dynamicPalette.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isNowPlayingOpen = MutableStateFlow(false)
    val isNowPlayingOpen: StateFlow<Boolean> = _isNowPlayingOpen.asStateFlow()

    private val _isEnrichmentOpen = MutableStateFlow(false)
    val isEnrichmentOpen: StateFlow<Boolean> = _isEnrichmentOpen.asStateFlow()

    private val _isSettingsOpen = MutableStateFlow(false)
    val isSettingsOpen: StateFlow<Boolean> = _isSettingsOpen.asStateFlow()

    // Metadata Editor & Artwork Search states
    private val _editorTracks = MutableStateFlow<List<Track>>(emptyList())
    val editorTracks: StateFlow<List<Track>> = _editorTracks.asStateFlow()

    private val _editorPendingCoverPath = MutableStateFlow<String?>(null)
    val editorPendingCoverPath: StateFlow<String?> = _editorPendingCoverPath.asStateFlow()

    private val _editorPendingArtistImagePath = MutableStateFlow<String?>(null)
    val editorPendingArtistImagePath: StateFlow<String?> = _editorPendingArtistImagePath.asStateFlow()

    private val _isSavingMetadata = MutableStateFlow(false)
    val isSavingMetadata: StateFlow<Boolean> = _isSavingMetadata.asStateFlow()

    private val _artworkSearchSession = MutableStateFlow<ArtworkSearchSession?>(null)
    val artworkSearchSession: StateFlow<ArtworkSearchSession?> = _artworkSearchSession.asStateFlow()

    private val _systemEvents = MutableSharedFlow<SystemActionEvent>(extraBufferCapacity = 4)
    val systemEvents: SharedFlow<SystemActionEvent> = _systemEvents.asSharedFlow()

    private var pendingBackupOptions: BackupOptions = BackupOptions()
    private var pendingDeleteTrackId: String? = null
    private var pendingGalleryForArtist: Boolean = false
    private var pendingGalleryDirectTracks: List<Track> = emptyList()

    // All heavy library transformations explicitly run off the Main Thread (Dispatchers.Default)
    val allTracks: StateFlow<List<Track>> = repository.tracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sortedTracks: StateFlow<List<Track>> = combine(allTracks, _sortOption) { list, sort ->
        MusicRepository.sortTracks(list, sort)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteTracks: StateFlow<List<Track>> = allTracks
        .map { list -> list.filter { it.isFavorite } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTracks: StateFlow<List<Track>> = repository.recentTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albums: StateFlow<List<AlbumSummary>> = allTracks
        .map { MusicRepository.groupAlbums(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artists: StateFlow<List<ArtistSummary>> = combine(allTracks, repository.artistImageOverrides) { list, images ->
        MusicRepository.groupArtists(list, images)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<LocalPlaylist>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditSummary: StateFlow<LibraryAuditSummary> = allTracks
        .map { enrichmentCoordinator.auditTracks(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryAuditSummary())

    val searchResults: StateFlow<SearchResults> = combine(
        _searchQuery.debounce(180L),
        allTracks,
        albums,
        artists
    ) { rawQuery, tracks, albumList, artistList ->
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) {
            SearchResults(query = "")
        } else {
            SearchResults(
                query = rawQuery,
                tracks = tracks.filter {
                    it.displayTitle.lowercase().contains(q) ||
                        it.displayArtist.lowercase().contains(q) ||
                        it.displayAlbum.lowercase().contains(q) ||
                        it.displayGenre.lowercase().contains(q)
                },
                albums = albumList.filter {
                    it.name.lowercase().contains(q) || it.artist.lowercase().contains(q)
                },
                artists = artistList.filter {
                    it.name.lowercase().contains(q)
                }
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SearchResults())

    private var toastJob: Job? = null

    init {
        playbackController.connect()
        refreshLibrary()

        viewModelScope.launch {
            allTracks.collect { tracks ->
                playbackController.updateLibrarySnapshot(tracks)
            }
        }

        viewModelScope.launch {
            playbackState
                .map { state ->
                    val t = state.currentTrack
                    if (t == null) Pair(null, "default") else Pair(t.effectiveArtworkModel, t.artworkKey)
                }
                .distinctUntilChanged { a, b -> a.second == b.second }
                .collect { (model, key) ->
                    _dynamicPalette.value = if (model == null) {
                        DynamicArtworkPalette()
                    } else {
                        paletteExtractor.extract(model, key)
                    }
                }
        }

        viewModelScope.launch {
            repository.observeMediaStoreChanges()
                .debounce(700L)
                .collect {
                    if (repository.hasAudioPermission() && settings.value.autoRefreshLibrary) {
                        repository.refreshLibrary()
                    }
                }
        }
    }

    fun requiredAudioPermission(): String = repository.requiredAudioPermission()
    fun hasAudioPermission(): Boolean = repository.hasAudioPermission()
    fun isKeystoreBacked(): Boolean = tokenStore.isKeystoreHardwareBacked()
    fun isGoogleCseConfigured(): Boolean = artworkSearchClient.isGoogleCseConfigured()

    fun detectAudioFormat(track: Track): AudioFormatSupport =
        audioTagWriter.detectFormat(track.mimeType, track.filePath)

    fun refreshLibrary() {
        viewModelScope.launch {
            repository.refreshLibrary()
        }
    }

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
    }

    fun setLibrarySection(section: LibrarySection) {
        _selectedLibrarySection.value = section
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        if (query.trim().length >= 3) {
            viewModelScope.launch { repository.recordRecentSearch(query) }
        }
    }

    fun openNowPlaying() {
        if (playbackState.value.currentTrack != null) _isNowPlayingOpen.value = true
    }

    fun closeNowPlaying() {
        _isNowPlayingOpen.value = false
    }

    fun openSettings() {
        _youtubeStatus.value = youtubeMusicProvider.currentStatus()
        _isSettingsOpen.value = true
    }

    fun closeSettings() {
        _isSettingsOpen.value = false
    }

    fun updateSettings(transform: (LumeSettings) -> LumeSettings) {
        preferencesRepository.update(transform)
        _sortOption.value = preferencesRepository.settings.value.defaultSortOption
        _youtubeStatus.value = youtubeMusicProvider.currentStatus()
    }

    fun saveEncryptedSecret(key: String, value: String) {
        tokenStore.putSecret(key, value)
        spotifyController.refreshEnvironmentStatus()
        _youtubeStatus.value = youtubeMusicProvider.currentStatus()
        showToast("Credencial salva criptografada (Android Keystore)")
    }

    // Metadata Editor & Artwork Search
    fun openMetadataEditor(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        _editorTracks.value = tracks
        _editorPendingCoverPath.value = null
        _editorPendingArtistImagePath.value = null
    }

    fun closeMetadataEditor() {
        _editorTracks.value = emptyList()
        _editorPendingCoverPath.value = null
        _editorPendingArtistImagePath.value = null
    }

    fun openArtworkSearch(
        initialQuery: String,
        forArtist: Boolean,
        directApplyTracks: List<Track> = emptyList()
    ) {
        val sampleTrack = directApplyTracks.firstOrNull() ?: _editorTracks.value.firstOrNull()
        val suggestions = sampleTrack?.let { artworkSearchClient.buildAutomaticSuggestions(it) } ?: emptyList()
        val prefix = if (forArtist) {
            "artist_${initialQuery.lowercase()}"
        } else {
            sampleTrack?.id ?: "cover_${initialQuery.lowercase()}"
        }
        _artworkSearchSession.value = ArtworkSearchSession(
            initialQuery = initialQuery,
            suggestions = suggestions,
            forArtist = forArtist,
            filePrefix = prefix,
            directApplyTracks = directApplyTracks
        )
    }

    fun closeArtworkSearch() {
        _artworkSearchSession.value = null
    }

    fun onArtworkSelectedFromSearch(savedFilePath: String) {
        val session = _artworkSearchSession.value
        _artworkSearchSession.value = null
        if (session == null) return

        if (session.directApplyTracks.isNotEmpty()) {
            viewModelScope.launch {
                applyCoverDirectlyToTracks(session.directApplyTracks, savedFilePath)
            }
        } else if (session.forArtist) {
            _editorPendingArtistImagePath.value = savedFilePath
            showToast("Imagem do artista pronta para salvar")
        } else {
            _editorPendingCoverPath.value = savedFilePath
            showToast("Capa selecionada — toque em Salvar para aplicar")
        }
    }

    fun requestGalleryCoverPicker(forArtist: Boolean, directApplyTracks: List<Track> = emptyList()) {
        pendingGalleryForArtist = forArtist
        pendingGalleryDirectTracks = directApplyTracks
        _systemEvents.tryEmit(SystemActionEvent.LaunchGalleryPicker(forArtist))
    }

    fun handleGalleryImagePicked(uri: Uri) {
        viewModelScope.launch {
            val bitmap = artworkSearchClient.decodeFromUri(uri)
            if (bitmap == null) {
                showToast("Não foi possível ler a imagem selecionada")
                return@launch
            }
            val prefix = pendingGalleryDirectTracks.firstOrNull()?.id
                ?: _editorTracks.value.firstOrNull()?.id
                ?: "gallery"
            val saved = artworkSearchClient.cropAndCacheBitmap(
                source = bitmap,
                zoom = 1f,
                panXFraction = 0f,
                panYFraction = 0f,
                filePrefix = prefix,
                isArtistImage = pendingGalleryForArtist
            )
            bitmap.recycle()
            if (saved == null) {
                showToast("Erro ao salvar imagem da galeria")
                return@launch
            }

            if (pendingGalleryDirectTracks.isNotEmpty()) {
                applyCoverDirectlyToTracks(pendingGalleryDirectTracks, saved.absolutePath)
                pendingGalleryDirectTracks = emptyList()
            } else if (pendingGalleryForArtist) {
                _editorPendingArtistImagePath.value = saved.absolutePath
                showToast("Imagem do artista importada da galeria")
            } else {
                _editorPendingCoverPath.value = saved.absolutePath
                showToast("Capa importada da galeria")
            }
        }
    }

    private suspend fun applyCoverDirectlyToTracks(tracks: List<Track>, coverPath: String) {
        val overrides = tracks.map { track ->
            val existing = repository.getMetadataOverride(track.id)
            (existing ?: TrackMetadataOverrideEntity(trackId = track.id)).copy(
                coverFilePath = coverPath,
                source = "manual_cover",
                updatedAt = System.currentTimeMillis()
            )
        }
        repository.saveMetadataOverrides(overrides)
        showToast(if (tracks.size == 1) "Capa aplicada com sucesso" else "Capa aplicada a ${tracks.size} músicas")
    }

    fun saveMetadataEdit(submission: MetadataEditSubmission) {
        viewModelScope.launch {
            _isSavingMetadata.value = true
            var fileWriteSuccessCount = 0
            var fileWriteFallbackNote: String? = null
            val coverBytes = submission.newCoverPath?.let { path ->
                runCatching { File(path).takeIf { it.exists() }?.readBytes() }.getOrNull()
            }

            val updatedOverrides = mutableListOf<TrackMetadataOverrideEntity>()
            for (track in submission.tracks) {
                val existing = repository.getMetadataOverride(track.id)
                val finalCoverPath = when {
                    submission.removeCustomCover -> null
                    !submission.newCoverPath.isNullOrBlank() -> submission.newCoverPath
                    else -> existing?.coverFilePath ?: track.enrichedCoverPath
                }

                var writtenToFile = existing?.writtenToFile ?: false
                var backupPath = existing?.backupFilePath

                if (submission.writeToAudioFile) {
                    val payload = EditableMetadata(
                        title = submission.title ?: track.displayTitle,
                        artist = submission.artist ?: track.displayArtist,
                        album = submission.album ?: track.displayAlbum,
                        albumArtist = submission.albumArtist ?: track.displayAlbumArtist,
                        genre = submission.genre ?: track.displayGenre,
                        year = submission.year ?: track.displayYear,
                        trackNumber = submission.trackNumber ?: track.displayTrackNumber,
                        discNumber = submission.discNumber ?: track.displayDiscNumber,
                        composer = submission.composer ?: track.displayComposer,
                        coverImageBytes = coverBytes
                    )
                    when (
                        val writeResult = audioTagWriter.writeTagsToAudioFile(
                            trackId = track.id,
                            contentUri = track.contentUri,
                            mimeType = track.mimeType,
                            filePath = track.filePath,
                            metadata = payload
                        )
                    ) {
                        is TagWriteResult.Success -> {
                            writtenToFile = true
                            backupPath = writeResult.backupFilePath
                            fileWriteSuccessCount++
                        }
                        is TagWriteResult.PermissionRequired -> {
                            _systemEvents.tryEmit(
                                SystemActionEvent.RequestWriteOrDeletePermission(
                                    writeResult.intentSender,
                                    writeResult.message
                                )
                            )
                            fileWriteFallbackNote = "Autorize a permissão do Android e toque em Salvar novamente para gravar no arquivo."
                        }
                        is TagWriteResult.UnsupportedFormat -> {
                            fileWriteFallbackNote = writeResult.reason
                        }
                        is TagWriteResult.Error -> {
                            fileWriteFallbackNote = writeResult.message
                        }
                    }
                }

                updatedOverrides.add(
                    TrackMetadataOverrideEntity(
                        trackId = track.id,
                        coverFilePath = finalCoverPath,
                        title = submission.title ?: existing?.title,
                        artist = submission.artist ?: existing?.artist,
                        album = submission.album ?: existing?.album,
                        albumArtist = submission.albumArtist ?: existing?.albumArtist,
                        genre = submission.genre ?: existing?.genre,
                        year = submission.year ?: existing?.year,
                        trackNumber = submission.trackNumber ?: existing?.trackNumber,
                        discNumber = submission.discNumber ?: existing?.discNumber,
                        composer = submission.composer ?: existing?.composer,
                        musicBrainzId = existing?.musicBrainzId,
                        source = if (writtenToFile) "file_and_db" else "manual_db",
                        writtenToFile = writtenToFile,
                        backupFilePath = backupPath,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }

            // Incremental update in Room — never rescans MediaStore!
            repository.saveMetadataOverrides(updatedOverrides)

            if (!submission.newArtistImagePath.isNullOrBlank()) {
                val artistName = submission.artist ?: submission.tracks.first().displayArtist
                repository.saveArtistImage(artistName.lowercase(), artistName, submission.newArtistImagePath)
            }

            _isSavingMetadata.value = false
            closeMetadataEditor()

            val msg = when {
                fileWriteSuccessCount > 0 -> "Metadados gravados no app e em $fileWriteSuccessCount arquivo(s)"
                fileWriteFallbackNote != null -> "Salvo no banco do Lume. $fileWriteFallbackNote"
                else -> "Alterações salvas no banco do Lume"
            }
            showToast(msg)
        }
    }

    fun restoreOriginalMetadata(tracks: List<Track>) {
        viewModelScope.launch {
            _isSavingMetadata.value = true
            var filesRestored = 0
            for (track in tracks) {
                val ov = repository.getMetadataOverride(track.id)
                if (ov?.backupFilePath != null) {
                    if (audioTagWriter.restoreFromBackup(track.contentUri, ov.backupFilePath)) {
                        filesRestored++
                    }
                }
                repository.restoreTrackMetadata(track.id)
            }
            _isSavingMetadata.value = false
            closeMetadataEditor()
            showToast(
                if (filesRestored > 0) "Informações e $filesRestored arquivo(s) originais restaurados"
                else "Informações originais restauradas"
            )
        }
    }

    fun restoreAllMetadata() {
        viewModelScope.launch {
            repository.restoreAllMetadataOverrides()
            showToast("Todas as informações originais foram restauradas")
        }
    }

    // Track hide & original file deletion
    fun hideTrackFromLibrary(track: Track) {
        viewModelScope.launch {
            repository.hideTrackFromLibrary(track.id)
            showToast("Removida da biblioteca do Lume")
        }
    }

    fun restoreHiddenTracks() {
        viewModelScope.launch {
            repository.restoreHiddenTracks()
            showToast("Músicas ocultas reexibidas")
        }
    }

    fun requestDeleteOriginalFile(track: Track) {
        viewModelScope.launch {
            pendingDeleteTrackId = track.id
            when (val res = repository.deleteOriginalAudioFile(track)) {
                DeleteFileResult.Deleted -> {
                    pendingDeleteTrackId = null
                    showToast("Arquivo excluído do aparelho")
                }
                is DeleteFileResult.PermissionRequired -> {
                    _systemEvents.tryEmit(
                        SystemActionEvent.RequestWriteOrDeletePermission(
                            res.intentSender,
                            "Confirme a exclusão do arquivo no Android"
                        )
                    )
                }
                is DeleteFileResult.Error -> {
                    pendingDeleteTrackId = null
                    showToast(res.message)
                }
            }
        }
    }

    fun onSystemPermissionResult(granted: Boolean) {
        val deleteId = pendingDeleteTrackId
        if (granted && deleteId != null) {
            repository.removeTrackFromInMemoryList(deleteId)
            pendingDeleteTrackId = null
            showToast("Arquivo excluído com sucesso")
        } else if (granted) {
            showToast("Permissão concedida — toque em Salvar para gravar no arquivo")
        }
    }

    // Storage & Cache
    fun refreshStorageUsage() {
        viewModelScope.launch {
            _storageUsage.value = storageManager.inspectStorage()
        }
    }

    fun clearImageCache() {
        viewModelScope.launch {
            val freed = storageManager.clearImageCache()
            refreshStorageUsage()
            showToast("Cache de imagens limpo (${com.joao.lume.data.settings.StorageManagerHelper.formatBytes(freed)})")
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            val freed = storageManager.clearTempCache()
            refreshStorageUsage()
            showToast("Cache temporário limpo (${com.joao.lume.data.settings.StorageManagerHelper.formatBytes(freed)})")
        }
    }

    fun clearCustomCoversCache() {
        viewModelScope.launch {
            val freed = storageManager.clearCustomCovers()
            repository.restoreAllMetadataOverrides()
            refreshStorageUsage()
            showToast("Capas personalizadas limpas (${com.joao.lume.data.settings.StorageManagerHelper.formatBytes(freed)})")
        }
    }

    // Privacy
    fun clearPlaybackHistory() {
        viewModelScope.launch {
            repository.clearPlaybackHistory()
            showToast("Histórico de reprodução limpo")
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch {
            repository.clearRecentSearches()
            showToast("Pesquisas recentes limpas")
        }
    }

    fun resetPrivacySettings() {
        preferencesRepository.resetPrivacySettings()
        showToast("Configurações de privacidade restauradas")
    }

    // Backup & Restore
    fun requestBackupExport(options: BackupOptions) {
        pendingBackupOptions = options
        _systemEvents.tryEmit(SystemActionEvent.LaunchBackupExport(options))
    }

    fun requestBackupImport() {
        _systemEvents.tryEmit(SystemActionEvent.LaunchBackupImport)
    }

    fun performBackupExport(uri: Uri) {
        viewModelScope.launch {
            val res = backupManager.exportToUri(uri, pendingBackupOptions)
            showToast(
                if (res.success) "Backup salvo (${res.playlistsCount} playlists, ${res.favoritesCount} favoritos)"
                else res.message
            )
        }
    }

    fun performBackupImport(uri: Uri) {
        viewModelScope.launch {
            val res = backupManager.importFromUri(uri)
            showToast(
                if (res.success) "Restaurado (${res.playlistsCount} playlists, ${res.metadataCount} metadados)"
                else res.message
            )
        }
    }

    // YouTube Music
    fun openYouTubeMusicApp() {
        if (!youtubeMusicProvider.openYouTubeMusicHome()) {
            showToast("Não foi possível abrir o YouTube Music")
        }
    }

    fun searchYouTubeMusic(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _isYoutubeSearching.value = true
            _youtubeSearchResults.value = youtubeMusicProvider.search(query)
            _isYoutubeSearching.value = false
            if (_youtubeSearchResults.value.isEmpty()) {
                showToast("Nenhum resultado via API — você pode abrir a busca no app oficial")
            }
        }
    }

    fun openYouTubeMusicSearch(query: String) {
        youtubeMusicProvider.openSearchInYouTubeMusic(query)
    }

    fun openYouTubeMusicUrl(url: String) {
        if (!youtubeMusicProvider.openExternally(url)) {
            showToast("Link do YouTube Music inválido")
        }
    }

    fun saveYouTubeMusicLink(url: String, linkedLocalTrackId: String?) {
        viewModelScope.launch {
            val saved = youtubeMusicProvider.saveLink(url, linkedLocalTrackId = linkedLocalTrackId)
            showToast(if (saved != null) "Link salvo: ${saved.title}" else "URL inválida do YouTube Music")
        }
    }

    fun removeYouTubeMusicLink(id: String) {
        viewModelScope.launch {
            youtubeMusicProvider.removeSavedLink(id)
            showToast("Link removido")
        }
    }

    fun openYouTubePlaylist(item: ExternalMusicItem) {
        viewModelScope.launch {
            _isLoadingYoutubePlaylist.value = true
            val page = youtubeMusicProvider.resolvePlaylistPage(item.externalUrl, pageToken = null)
            _youtubeActivePlaylist.value = page.copy(title = item.title.ifBlank { page.title })
            _isLoadingYoutubePlaylist.value = false
            if (page.errorMessage != null) {
                showToast(page.errorMessage)
            }
        }
    }

    fun loadMoreYouTubePlaylistItems() {
        val current = _youtubeActivePlaylist.value ?: return
        val nextToken = current.nextPageToken ?: return
        if (_isLoadingYoutubePlaylist.value) return
        viewModelScope.launch {
            _isLoadingYoutubePlaylist.value = true
            val nextPage = youtubeMusicProvider.resolvePlaylistPage(current.externalUrl, pageToken = nextToken)
            if (nextPage.errorMessage == null) {
                _youtubeActivePlaylist.value = current.copy(
                    items = current.items + nextPage.items,
                    nextPageToken = nextPage.nextPageToken,
                    unavailableCount = current.unavailableCount + nextPage.unavailableCount
                )
            } else {
                showToast(nextPage.errorMessage)
            }
            _isLoadingYoutubePlaylist.value = false
        }
    }

    fun closeYouTubePlaylist() {
        _youtubeActivePlaylist.value = null
    }

    // Enrichment Wizard
    fun openEnrichmentWizard() {
        enrichmentCoordinator.resetToOverview(allTracks.value)
        _isEnrichmentOpen.value = true
    }

    fun closeEnrichmentWizard() {
        enrichmentCoordinator.cancelActiveTask()
        _isEnrichmentOpen.value = false
    }

    fun startEnrichmentSearch() = enrichmentCoordinator.startSearch(allTracks.value)
    fun toggleEnrichmentProposal(trackId: String) = enrichmentCoordinator.toggleProposalSelection(trackId)
    fun setAllEnrichmentProposalsSelected(selected: Boolean) = enrichmentCoordinator.setAllSelected(selected)
    fun applyEnrichmentProposals() = enrichmentCoordinator.applySelectedProposals()
    fun cancelEnrichmentOperation() = enrichmentCoordinator.cancelActiveTask()

    // Playback controls
    fun playTracks(tracks: List<Track>, startIndex: Int = 0) = playbackController.playTracks(tracks, startIndex)
    fun shuffleAll(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        playbackController.playTracks(tracks.shuffled(), 0)
        showToast("Reproduzindo em ordem aleatória")
    }

    fun playNext(track: Track) {
        playbackController.playNext(track)
        showToast("Vai tocar a seguir: ${track.displayTitle}")
    }

    fun addToQueue(track: Track) {
        playbackController.addToQueue(track)
        showToast("Adicionada à fila")
    }

    fun removeFromQueue(index: Int) {
        playbackController.removeFromQueue(index)
        showToast("Removida da fila")
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) = playbackController.moveQueueItem(fromIndex, toIndex)
    fun skipToQueueIndex(index: Int) = playbackController.skipToQueueIndex(index)
    fun togglePlayPause() = playbackController.togglePlayPause()
    fun skipNext() = playbackController.skipNext()
    fun skipPrevious() = playbackController.skipPrevious()
    fun seekTo(positionMs: Long) = playbackController.seekTo(positionMs)
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()
    fun setPlaybackSpeed(speed: Float) {
        playbackController.setPlaybackSpeed(speed)
        showToast("Velocidade ${if (speed == 1.0f) "1x" else "${speed}x"}")
    }

    fun scheduleSleepTimer(minutes: Int) {
        playbackController.scheduleSleepTimer(minutes)
        showToast("Sleep Timer ativo: pausa em $minutes min")
    }

    fun cancelSleepTimer() {
        playbackController.cancelSleepTimer()
        showToast("Sleep Timer cancelado")
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            val isNowFavorite = repository.toggleFavorite(track.id)
            showToast(if (isNowFavorite) "Salva nos favoritos" else "Removida dos favoritos")
        }
    }

    fun createPlaylist(name: String, initialTrack: Track? = null) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.createPlaylist(clean, initialTrack?.id)
            showToast("Playlist \"$clean\" criada")
        }
    }

    fun addTrackToPlaylist(playlist: LocalPlaylist, track: Track) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlist.id, track.id)
            showToast("Adicionada em \"${playlist.name}\"")
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
            showToast("Removida da playlist")
        }
    }

    fun deletePlaylist(playlist: LocalPlaylist) {
        viewModelScope.launch {
            repository.deletePlaylist(playlist.id)
            showToast("Playlist removida")
        }
    }

    // Spotify
    fun refreshSpotifyStatus(silent: Boolean = false) {
        spotifyController.refreshEnvironmentStatus()
        _youtubeStatus.value = youtubeMusicProvider.currentStatus()
        if (!silent) showToast("Status dos serviços atualizado")
    }

    fun requestSpotifyConnect() = spotifyController.requestConnect()

    fun handleSpotifyOAuthCallback(callbackUri: String) {
        viewModelScope.launch {
            val ok = spotifyController.handleOAuthCallback(callbackUri)
            showToast(if (ok) "Spotify conectado via OAuth PKCE" else "Não foi possível concluir o login do Spotify")
        }
    }

    fun reconnectSpotify() {
        viewModelScope.launch {
            val refreshed = spotifyController.refreshAccessTokenIfNeeded()
            if (refreshed) {
                showToast("Sessão Spotify renovada")
            } else {
                spotifyController.requestConnect()
            }
        }
    }

    fun disconnectSpotify() {
        spotifyController.disconnect()
        showToast("Spotify desconectado")
    }

    fun openSpotifyApp() {
        if (!spotifyController.openSpotifyApp()) {
            showToast("Não foi possível abrir o Spotify")
        }
    }

    fun openSpotifySearch(query: String) {
        spotifyController.openSpotifySearch(query)
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _toastMessage.value = message
        toastJob = viewModelScope.launch {
            delay(2500L)
            _toastMessage.value = null
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LumeViewModel(container) as T
        }
    }
}
