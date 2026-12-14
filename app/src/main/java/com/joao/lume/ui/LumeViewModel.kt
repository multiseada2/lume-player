package com.joao.lume.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.joao.lume.data.enrichment.EnrichmentStepState
import com.joao.lume.data.enrichment.LibraryAuditSummary
import com.joao.lume.data.enrichment.LibraryEnrichmentCoordinator
import com.joao.lume.data.repository.LibraryLoadState
import com.joao.lume.data.repository.MusicRepository
import com.joao.lume.di.AppContainer
import com.joao.lume.domain.model.AlbumSummary
import com.joao.lume.domain.model.ArtistSummary
import com.joao.lume.domain.model.LocalPlaylist
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.SortOption
import com.joao.lume.domain.model.Track
import com.joao.lume.spotify.SpotifyConnectionStatus
import com.joao.lume.ui.theme.DynamicArtworkPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

class LumeViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val repository = container.musicRepository
    private val playbackController = container.playbackController
    private val paletteExtractor = container.paletteExtractor
    private val spotifyController = container.spotifyController

    private val enrichmentCoordinator = LibraryEnrichmentCoordinator(
        client = container.enrichmentClient,
        repository = repository,
        scope = viewModelScope
    )

    val libraryLoadState: StateFlow<LibraryLoadState> = repository.loadState
    val libraryErrorMessage: StateFlow<String?> = repository.errorMessage
    val playbackState: StateFlow<PlaybackState> = playbackController.state
    val spotifyStatus: StateFlow<SpotifyConnectionStatus> = spotifyController.status
    val enrichmentState: StateFlow<EnrichmentStepState> = enrichmentCoordinator.state

    private val _sortOption = MutableStateFlow(SortOption.TITLE)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _selectedLibrarySection = MutableStateFlow(LibrarySection.SONGS)
    val selectedLibrarySection: StateFlow<LibrarySection> = _selectedLibrarySection.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _dynamicPalette = MutableStateFlow(DynamicArtworkPalette())
    val dynamicPalette: StateFlow<DynamicArtworkPalette> = _dynamicPalette.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isNowPlayingOpen = MutableStateFlow(false)
    val isNowPlayingOpen: StateFlow<Boolean> = _isNowPlayingOpen.asStateFlow()

    private val _isEnrichmentOpen = MutableStateFlow(false)
    val isEnrichmentOpen: StateFlow<Boolean> = _isEnrichmentOpen.asStateFlow()

    val allTracks: StateFlow<List<Track>> = repository.tracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sortedTracks: StateFlow<List<Track>> = combine(allTracks, _sortOption) { list, sort ->
        MusicRepository.sortTracks(list, sort)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteTracks: StateFlow<List<Track>> = allTracks
        .map { list -> list.filter { it.isFavorite } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTracks: StateFlow<List<Track>> = repository.recentTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albums: StateFlow<List<AlbumSummary>> = allTracks
        .map { MusicRepository.groupAlbums(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artists: StateFlow<List<ArtistSummary>> = allTracks
        .map { MusicRepository.groupArtists(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<LocalPlaylist>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditSummary: StateFlow<LibraryAuditSummary> = allTracks
        .map { enrichmentCoordinator.auditTracks(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryAuditSummary())

    val searchResults: StateFlow<SearchResults> = combine(
        _searchQuery,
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
                        it.displayAlbum.lowercase().contains(q)
                },
                albums = albumList.filter {
                    it.name.lowercase().contains(q) || it.artist.lowercase().contains(q)
                },
                artists = artistList.filter {
                    it.name.lowercase().contains(q)
                }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SearchResults())

    private var toastJob: Job? = null

    init {
        playbackController.connect()
        refreshLibrary()

        // Keep MediaController snapshot updated when favorites or enriched artwork change
        viewModelScope.launch {
            allTracks.collect { tracks ->
                playbackController.updateLibrarySnapshot(tracks)
            }
        }

        // Auto-extract dynamic artwork palette whenever active track or its cover changes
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

        // Observe MediaStore additions/deletions reactively
        viewModelScope.launch {
            repository.observeMediaStoreChanges()
                .debounce(600L)
                .collect {
                    if (repository.hasAudioPermission()) {
                        repository.refreshLibrary()
                    }
                }
        }
    }

    fun requiredAudioPermission(): String = repository.requiredAudioPermission()

    fun hasAudioPermission(): Boolean = repository.hasAudioPermission()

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
    }

    fun openNowPlaying() {
        if (playbackState.value.currentTrack != null) {
            _isNowPlayingOpen.value = true
        }
    }

    fun closeNowPlaying() {
        _isNowPlayingOpen.value = false
    }

    fun openEnrichmentWizard() {
        enrichmentCoordinator.resetToOverview(allTracks.value)
        _isEnrichmentOpen.value = true
    }

    fun closeEnrichmentWizard() {
        enrichmentCoordinator.cancelActiveTask()
        _isEnrichmentOpen.value = false
    }

    fun startEnrichmentSearch() {
        enrichmentCoordinator.startSearch(allTracks.value)
    }

    fun toggleEnrichmentProposal(trackId: String) {
        enrichmentCoordinator.toggleProposalSelection(trackId)
    }

    fun setAllEnrichmentProposalsSelected(selected: Boolean) {
        enrichmentCoordinator.setAllSelected(selected)
    }

    fun applyEnrichmentProposals() {
        enrichmentCoordinator.applySelectedProposals()
    }

    fun cancelEnrichmentOperation() {
        enrichmentCoordinator.cancelActiveTask()
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0) {
        playbackController.playTracks(tracks, startIndex)
    }

    fun shuffleAll(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        playbackController.playTracks(shuffled, 0)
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

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        playbackController.moveQueueItem(fromIndex, toIndex)
    }

    fun skipToQueueIndex(index: Int) {
        playbackController.skipToQueueIndex(index)
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun skipNext() = playbackController.skipNext()
    fun skipPrevious() = playbackController.skipPrevious()
    fun seekTo(positionMs: Long) = playbackController.seekTo(positionMs)
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()
    fun setPlaybackSpeed(speed: Float) {
        playbackController.setPlaybackSpeed(speed)
        showToast("Velocidade ${formatSpeed(speed)}")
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

    fun refreshSpotifyStatus() {
        spotifyController.refreshEnvironmentStatus()
        showToast("Status do Spotify atualizado")
    }

    fun requestSpotifyConnect() {
        spotifyController.requestConnect()
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _toastMessage.value = message
        toastJob = viewModelScope.launch {
            delay(2300L)
            _toastMessage.value = null
        }
    }

    private fun formatSpeed(speed: Float): String {
        return if (speed == 1.0f) "1x" else "${speed}x"
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LumeViewModel(container) as T
        }
    }
}
