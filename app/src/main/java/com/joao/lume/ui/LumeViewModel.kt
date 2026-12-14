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
import com.joao.lume.data.settings.SecretStorageMode
import com.joao.lume.data.settings.SecureTokenStore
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
import com.joao.lume.spotify.SpotifyLibrarySnapshot
import com.joao.lume.spotify.SpotifyOAuthPkce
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.net.URLEncoder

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

data class ServiceCredentialStatus(
    val hasSpotifyClientId: Boolean = false,
    val spotifyClientIdPreview: String = "",
    val hasYouTubeApiKey: Boolean = false,
    val youtubeApiKeyPreview: String = "",
    val hasGoogleCseApiKey: Boolean = false,
    val googleCseApiKeyPreview: String = "",
    val hasGoogleCseCx: Boolean = false,
    val googleCseCxPreview: String = ""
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

    private val _spotifySearchResults = MutableStateFlow<List<ExternalMusicItem>>(emptyList())
    val spotifySearchResults: StateFlow<List<ExternalMusicItem>> = _spotifySearchResults.asStateFlow()

    private val _isSpotifySearching = MutableStateFlow(false)
    val isSpotifySearching: StateFlow<Boolean> = _isSpotifySearching.asStateFlow()

    private val _spotifyLibrary = MutableStateFlow(SpotifyLibrarySnapshot())
    val spotifyLibrary: StateFlow<SpotifyLibrarySnapshot> = _spotifyLibrary.asStateFlow()

    private val _isLoadingSpotifyLibrary = MutableStateFlow(false)
    val isLoadingSpotifyLibrary: StateFlow<Boolean> = _isLoadingSpotifyLibrary.asStateFlow()

    private val _spotifyPreviewState = MutableStateFlow<com.joao.lume.spotify.SpotifyPreviewState>(
        com.joao.lume.spotify.SpotifyPreviewState.Idle
    )
    val spotifyPreviewState: StateFlow<com.joao.lume.spotify.SpotifyPreviewState> = _spotifyPreviewState.asStateFlow()

    private val _storageUsage = MutableStateFlow(StorageUsageSnapshot())
    val storageUsage: StateFlow<StorageUsageSnapshot> = _storageUsage.asStateFlow()

    private val _sortOption = MutableStateFlow(preferencesRepository.settings.value.defaultSortOption)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _selectedLibrarySection = MutableStateFlow(
        LibrarySection.entries.firstOrNull {
            it.name == preferencesRepository.settings.value.defaultLibrarySectionName
        } ?: LibrarySection.SONGS
    )
    val selectedLibrarySection: StateFlow<LibrarySection> = _selectedLibrarySection.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val recentSearches: StateFlow<List<String>> = repository.recentSearches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _dynamicPalette = MutableStateFlow(DynamicArtworkPalette())
    val dynamicPalette: StateFlow<DynamicArtworkPalette> = _dynamicPalette.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // Authoritative V3.1 Navigation & Overlay Back-Stack State
    private val _navState = MutableStateFlow(LumeNavigationState())
    val navState: StateFlow<LumeNavigationState> = _navState.asStateFlow()

    val isNowPlayingOpen: StateFlow<Boolean> = _navState
        .map { it.isNowPlayingOpen }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val isEnrichmentOpen: StateFlow<Boolean> = _navState
        .map { it.isEnrichmentOpen }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val isSettingsOpen: StateFlow<Boolean> = _navState
        .map { it.isSettingsOpen }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val activeSettingsCategoryName: StateFlow<String?> = _navState
        .map { it.activeSettingsCategoryName }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Credential presence & live API test diagnostics (never exposes raw secrets)
    private val _credentialStatus = MutableStateFlow(readCredentialStatus())
    val credentialStatus: StateFlow<ServiceCredentialStatus> = _credentialStatus.asStateFlow()

    private val _apiTestResults = MutableStateFlow<Map<String, String>>(emptyMap())
    val apiTestResults: StateFlow<Map<String, String>> = _apiTestResults.asStateFlow()

    private val _isTestingApi = MutableStateFlow(false)
    val isTestingApi: StateFlow<Boolean> = _isTestingApi.asStateFlow()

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

        if (spotifyController.status.value.isOAuthAuthenticated) {
            loadSpotifyLibrary(silent = true)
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

    fun selectTab(index: Int, tabCount: Int) {
        _navState.update { it.selectTab(index, tabCount) }
    }

    fun openNowPlaying() {
        if (playbackState.value.currentTrack != null) {
            _navState.update { it.copy(isNowPlayingOpen = true) }
        }
    }

    fun closeNowPlaying() {
        _navState.update { it.copy(isNowPlayingOpen = false) }
    }

    fun openSettings(categoryName: String? = null) {
        _youtubeStatus.value = youtubeMusicProvider.currentStatus()
        _credentialStatus.value = readCredentialStatus()
        _navState.update { it.openSettings(categoryName) }
    }

    fun selectSettingsCategory(categoryName: String?) {
        _navState.update { it.selectSettingsCategory(categoryName) }
    }

    fun navigateBackInSettings() {
        val current = _navState.value
        if (current.activeSettingsCategoryName != null) {
            _navState.update { it.selectSettingsCategory(null) }
        } else {
            _navState.update { it.closeSettingsCompletely() }
        }
    }

    fun closeSettings() {
        _navState.update { it.closeSettingsCompletely() }
    }

    /**
     * Authoritative overlay back handler shared by system Back gesture/button and top-bar Back arrows.
     */
    fun handleOverlayBack(): Boolean {
        val current = _navState.value
        val (next, consumed) = current.handleBackPress()
        if (!consumed) return false

        if (current.isArtworkSearchOpen && !next.isArtworkSearchOpen) {
            _artworkSearchSession.value = null
        } else if (current.isMetadataEditorOpen && !next.isMetadataEditorOpen) {
            _editorTracks.value = emptyList()
            _editorPendingCoverPath.value = null
            _editorPendingArtistImagePath.value = null
        } else if (current.isEnrichmentOpen && !next.isEnrichmentOpen) {
            enrichmentCoordinator.cancelActiveTask()
        }
        _navState.value = next
        return true
    }

    fun updateSettings(transform: (LumeSettings) -> LumeSettings) {
        preferencesRepository.update(transform)
        val updated = preferencesRepository.settings.value
        _sortOption.value = updated.defaultSortOption
        _youtubeStatus.value = youtubeMusicProvider.currentStatus()
    }

    fun resetSettingsToDefaults() {
        preferencesRepository.resetToDefaults()
        val reset = preferencesRepository.settings.value
        _sortOption.value = reset.defaultSortOption
        _selectedLibrarySection.value = LibrarySection.SONGS
        _youtubeStatus.value = youtubeMusicProvider.currentStatus()
        showToast("Configurações restauradas para o padrão Lume 3.1")
    }

    private fun readCredentialStatus(): ServiceCredentialStatus {
        return ServiceCredentialStatus(
            hasSpotifyClientId = tokenStore.getSpotifyClientId().isNotBlank(),
            spotifyClientIdPreview = tokenStore.getSpotifyClientIdPreview(),
            hasYouTubeApiKey = tokenStore.getYouTubeApiKey().isNotBlank(),
            youtubeApiKeyPreview = tokenStore.getYouTubeApiKeyPreview(),
            hasGoogleCseApiKey = tokenStore.getGoogleCseApiKey().isNotBlank(),
            googleCseApiKeyPreview = tokenStore.getGoogleCseApiKeyPreview(),
            hasGoogleCseCx = tokenStore.getGoogleCseCx().isNotBlank(),
            googleCseCxPreview = tokenStore.getGoogleCseCxPreview()
        )
    }

    private fun diagnosticBucketForSecretKey(key: String): String? = when (key) {
        SecureTokenStore.KEY_SPOTIFY_CLIENT_ID -> "spotify"
        SecureTokenStore.KEY_YOUTUBE_API_KEY -> "youtube"
        SecureTokenStore.KEY_GOOGLE_CSE_API_KEY, SecureTokenStore.KEY_GOOGLE_CSE_CX -> "google_cse"
        else -> null
    }

    fun saveEncryptedSecret(key: String, value: String): Boolean {
        val cleaned = SecureTokenStore.sanitizeCredentialInput(value)
        val previousSpotifyId = if (key == SecureTokenStore.KEY_SPOTIFY_CLIENT_ID) {
            tokenStore.getSpotifyClientId()
        } else {
            ""
        }

        val result = tokenStore.putSecretDetailed(key, cleaned)

        if (result.success &&
            key == SecureTokenStore.KEY_SPOTIFY_CLIENT_ID &&
            previousSpotifyId.isNotBlank() &&
            previousSpotifyId != cleaned
        ) {
            // Client ID changed — clear any old OAuth token bound to the previous Client ID.
            spotifyController.disconnect()
            _spotifyLibrary.value = SpotifyLibrarySnapshot()
            _spotifySearchResults.value = emptyList()
        } else {
            spotifyController.refreshEnvironmentStatus()
        }
        _youtubeStatus.value = youtubeMusicProvider.currentStatus()
        _credentialStatus.value = readCredentialStatus()

        val bucket = diagnosticBucketForSecretKey(key)
        if (result.success) {
            val preview = SecureTokenStore.maskCredentialPreview(cleaned)
            val storageTag = when (result.storageMode) {
                SecretStorageMode.KEYSTORE_AES256_GCM -> "Android Keystore"
                SecretStorageMode.APP_PRIVATE_PUBLIC_ID -> "armazenamento privado do app (ID público)"
                null -> "atualizado"
            }
            if (bucket == "spotify") {
                val formatWarning = if (cleaned.isNotEmpty() && !SecureTokenStore.isLikelySpotifyClientId(cleaned)) {
                    " Atenção: um Client ID oficial do Spotify costuma ter exatamente 32 caracteres hexadecimais (0-9, a-f)."
                } else {
                    ""
                }
                val diag = "OK: Spotify Client ID salvo ($preview) em $storageTag.$formatWarning " +
                    "Passo seguinte: cadastre o Redirect URI ${SpotifyOAuthPkce.REDIRECT_URI} no Spotify Developer Dashboard e toque em Conectar OAuth."
                _apiTestResults.update { it + ("spotify" to diag) }
                showToast("Spotify Client ID salvo ($preview) — agora toque em Conectar OAuth")
            } else if (bucket != null) {
                _apiTestResults.update {
                    it + (bucket to "OK: Credencial salva ($preview) via $storageTag. Use o botão de teste para verificar resposta HTTP.")
                }
                showToast("Credencial salva ($preview)")
            } else {
                showToast("Credencial salva com segurança")
            }
        } else {
            val errDetail = result.errorReason ?: "erro desconhecido"
            if (bucket != null) {
                _apiTestResults.update {
                    it + (bucket to "Erro ao salvar no Android Keystore ($errDetail). Verifique se o aparelho possui bloqueio de tela ativo ou tente novamente.")
                }
            }
            showToast("Erro ao salvar no Android Keystore ($errDetail)")
        }
        return result.success
    }

    fun removeEncryptedSecret(key: String, label: String) {
        tokenStore.removeSecret(key)
        if (key == SecureTokenStore.KEY_SPOTIFY_CLIENT_ID) {
            spotifyController.disconnect()
            _spotifyLibrary.value = SpotifyLibrarySnapshot()
            _spotifySearchResults.value = emptyList()
        } else {
            spotifyController.refreshEnvironmentStatus()
        }
        _youtubeStatus.value = youtubeMusicProvider.currentStatus()
        _credentialStatus.value = readCredentialStatus()
        diagnosticBucketForSecretKey(key)?.let { bucket ->
            _apiTestResults.update { it - bucket }
        }
        showToast("$label removida")
    }

    fun testYouTubeApiKey() {
        viewModelScope.launch {
            val apiKey = tokenStore.getYouTubeApiKey()
            if (apiKey.isBlank()) {
                _apiTestResults.update { it + ("youtube" to "Pendente: salve uma YouTube Data API v3 Key antes de testar.") }
                return@launch
            }
            _isTestingApi.value = true
            val resultMsg = withContext(Dispatchers.IO) {
                try {
                    val url = "https://www.googleapis.com/youtube/v3/videos?part=id&id=dQw4w9WgXcQ&key=${URLEncoder.encode(apiKey, "UTF-8")}"
                    val req = Request.Builder().url(url).header("User-Agent", "LumePlayer/3.1 (Android)").build()
                    container.okHttpClient.newCall(req).execute().use { resp ->
                        when (resp.code) {
                            200 -> "OK (HTTP 200): YouTube Data API v3 respondeu corretamente."
                            400 -> "Chave inválida (HTTP 400): confira se copiou a API Key completa sem espaços."
                            403 -> "Acesso negado ou cota excedida (HTTP 403): verifique se a YouTube Data API v3 está ativada no Google Cloud."
                            else -> "Resposta inesperada (HTTP ${resp.code})."
                        }
                    }
                } catch (_: Throwable) {
                    "Sem conexão ou timeout ao contactar a API do YouTube."
                }
            }
            _apiTestResults.update { it + ("youtube" to resultMsg) }
            _isTestingApi.value = false
        }
    }

    fun testGoogleCseCredentials() {
        viewModelScope.launch {
            val apiKey = tokenStore.getGoogleCseApiKey()
            val cx = tokenStore.getGoogleCseCx()
            if (apiKey.isBlank() || cx.isBlank()) {
                _apiTestResults.update { it + ("google_cse" to "Pendente: informe tanto a API Key quanto o Search Engine ID (cx).") }
                return@launch
            }
            _isTestingApi.value = true
            val resultMsg = withContext(Dispatchers.IO) {
                try {
                    val url = "https://www.googleapis.com/customsearch/v1?searchType=image&num=1&q=album+cover" +
                        "&key=${URLEncoder.encode(apiKey, "UTF-8")}&cx=${URLEncoder.encode(cx, "UTF-8")}"
                    val req = Request.Builder().url(url).header("User-Agent", "LumePlayer/3.1 (Android)").build()
                    container.okHttpClient.newCall(req).execute().use { resp ->
                        when (resp.code) {
                            200 -> "OK (HTTP 200): Google Programmable Search (Imagens) funcionando."
                            400 -> "Parâmetro inválido (HTTP 400): confira a API Key e o Search Engine ID (cx)."
                            403 -> "Cota excedida ou API desativada (HTTP 403): ative Custom Search API no Google Cloud."
                            429 -> "Limite diário atingido (HTTP 429). iTunes e Cover Art Archive continuam disponíveis."
                            else -> "Resposta inesperada (HTTP ${resp.code})."
                        }
                    }
                } catch (_: Throwable) {
                    "Falha de rede ao testar Google Programmable Search."
                }
            }
            _apiTestResults.update { it + ("google_cse" to resultMsg) }
            _isTestingApi.value = false
        }
    }

    fun testSpotifyConfiguration() {
        viewModelScope.launch {
            spotifyController.refreshEnvironmentStatus()
            val st = spotifyController.status.value
            if (!st.isClientIdConfigured) {
                _apiTestResults.update {
                    it + ("spotify" to "Client ID pendente: crie um app em developer.spotify.com/dashboard com Redirect URI ${SpotifyOAuthPkce.REDIRECT_URI} e salve o Client ID acima.")
                }
                return@launch
            }
            if (!st.isOAuthAuthenticated) {
                val rawId = tokenStore.getSpotifyClientId()
                val fmtNote = if (!SecureTokenStore.isLikelySpotifyClientId(rawId)) {
                    " Aviso: formato incomum para Client ID (esperado 32 caracteres hex)."
                } else {
                    ""
                }
                _apiTestResults.update {
                    it + ("spotify" to "Client ID salvo (${st.clientIdPreview}).$fmtNote Falta autorizar sua conta: cadastre ${SpotifyOAuthPkce.REDIRECT_URI} no Spotify Developer Dashboard e toque em Conectar OAuth.")
                }
                return@launch
            }
            _isTestingApi.value = true
            val snapshot = spotifyController.fetchUserLibrary()
            _spotifyLibrary.value = snapshot
            val msg = when {
                snapshot.profile != null ->
                    "OK (HTTP 200): Conectado como ${snapshot.profile.displayName} • ${snapshot.playlists.size} playlist(s) e ${snapshot.savedTracks.size} curtida(s) carregadas."
                snapshot.errorMessage != null -> snapshot.errorMessage
                else -> "OAuth ativo, mas a Spotify Web API não retornou dados do perfil."
            }
            _apiTestResults.update { it + ("spotify" to msg) }
            _isTestingApi.value = false
        }
    }

    // Metadata Editor & Artwork Search
    fun openMetadataEditor(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        _editorTracks.value = tracks
        _editorPendingCoverPath.value = null
        _editorPendingArtistImagePath.value = null
        _navState.update { it.copy(isMetadataEditorOpen = true) }
    }

    fun closeMetadataEditor() {
        _editorTracks.value = emptyList()
        _editorPendingCoverPath.value = null
        _editorPendingArtistImagePath.value = null
        _navState.update { it.copy(isMetadataEditorOpen = false) }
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
        _navState.update { it.copy(isArtworkSearchOpen = true) }
    }

    fun closeArtworkSearch() {
        _artworkSearchSession.value = null
        _navState.update { it.copy(isArtworkSearchOpen = false) }
    }

    fun onArtworkSelectedFromSearch(savedFilePath: String) {
        val session = _artworkSearchSession.value
        _artworkSearchSession.value = null
        _navState.update { it.copy(isArtworkSearchOpen = false) }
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
        _navState.update { it.copy(isEnrichmentOpen = true) }
    }

    fun closeEnrichmentWizard() {
        enrichmentCoordinator.cancelActiveTask()
        _navState.update { it.copy(isEnrichmentOpen = false) }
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
        _credentialStatus.value = readCredentialStatus()
        if (spotifyController.status.value.isOAuthAuthenticated) {
            loadSpotifyLibrary(silent = silent)
        } else if (!silent) {
            showToast("Status dos serviços atualizado")
        }
    }

    fun loadSpotifyLibrary(silent: Boolean = false) {
        if (!spotifyController.status.value.isOAuthAuthenticated) return
        viewModelScope.launch {
            _isLoadingSpotifyLibrary.value = true
            val snapshot = spotifyController.fetchUserLibrary()
            _spotifyLibrary.value = snapshot
            _isLoadingSpotifyLibrary.value = false
            if (!silent) {
                val msg = when {
                    snapshot.errorMessage != null -> snapshot.errorMessage
                    snapshot.profile != null -> "Spotify atualizado (${snapshot.playlists.size} playlists, ${snapshot.savedTracks.size} curtidas)"
                    else -> "Status do Spotify atualizado"
                }
                showToast(msg)
            }
        }
    }

    fun requestSpotifyConnect() {
        if (tokenStore.getSpotifyClientId().isBlank()) {
            _apiTestResults.update {
                it + ("spotify" to "Pendente: cole e salve seu Spotify Client ID antes de conectar via OAuth.")
            }
            showToast("Salve seu Spotify Client ID antes de conectar.")
            return
        }
        spotifyController.requestConnect()
    }

    fun searchSpotify(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _isSpotifySearching.value = true
            _spotifySearchResults.value = container.musicHub.spotifyProvider.search(clean)
            _isSpotifySearching.value = false
            if (_spotifySearchResults.value.isEmpty() && !spotifyController.status.value.isOAuthAuthenticated) {
                showToast("Conecte o Spotify via OAuth PKCE para buscar na Web API, ou abra a busca no app oficial.")
            }
        }
    }

    fun openSpotifyUrl(url: String) {
        spotifyController.openSpotifyUrl(url)
    }

    fun handleSpotifyOAuthCallback(callbackUri: String) {
        viewModelScope.launch {
            val ok = spotifyController.handleOAuthCallback(callbackUri)
            _credentialStatus.value = readCredentialStatus()
            if (ok) {
                _apiTestResults.update {
                    it + ("spotify" to "OK: Conta Spotify conectada via OAuth 2.0 PKCE! Carregando playlists e músicas salvas...")
                }
                showToast("Spotify conectado via OAuth PKCE")
                loadSpotifyLibrary(silent = true)
            } else {
                val err = spotifyController.status.value.lastError
                    ?: "Não foi possível concluir o login do Spotify"
                _apiTestResults.update { it + ("spotify" to err) }
                showToast(err)
            }
        }
    }

    fun reconnectSpotify() {
        viewModelScope.launch {
            if (tokenStore.getSpotifyClientId().isBlank()) {
                showToast("Salve seu Spotify Client ID antes de renovar.")
                return@launch
            }
            val refreshed = spotifyController.refreshAccessTokenIfNeeded()
            if (refreshed) {
                showToast("Sessão Spotify renovada")
                loadSpotifyLibrary(silent = true)
            } else {
                spotifyController.requestConnect()
            }
        }
    }

    fun disconnectSpotify() {
        spotifyController.disconnect()
        _spotifyLibrary.value = SpotifyLibrarySnapshot()
        _spotifySearchResults.value = emptyList()
        _apiTestResults.update { it - "spotify" }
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

    fun openHelp() {
        _navState.update { it.copy(isHelpOpen = true) }
    }

    fun closeHelp() {
        _navState.update { it.copy(isHelpOpen = false) }
    }

    fun saveTutorialVideoUrl(url: String) {
        updateSettings { it.copy(tutorialVideoUrl = url.trim()) }
    }

    fun closeSpotifyPreview() {
        _navState.update { it.copy(isSpotifyPreviewOpen = false) }
    }

    fun openSpotifyLink(rawInput: String) {
        val trimmed = rawInput.trim()
        _navState.update { it.copy(isSpotifyPreviewOpen = true) }

        when (val parsed = com.joao.lume.spotify.SpotifyLinkParser.parse(trimmed)) {
            is com.joao.lume.spotify.SpotifyLinkParseResult.Invalid -> {
                _spotifyPreviewState.value = com.joao.lume.spotify.SpotifyPreviewState.Error(
                    rawInput = trimmed,
                    message = parsed.reason,
                    fallbackUrl = null
                )
            }
            is com.joao.lume.spotify.SpotifyLinkParseResult.ShortLink -> {
                _spotifyPreviewState.value = com.joao.lume.spotify.SpotifyPreviewState.ShortLinkNotice(parsed.url)
            }
            is com.joao.lume.spotify.SpotifyLinkParseResult.Valid -> {
                _spotifyPreviewState.value = com.joao.lume.spotify.SpotifyPreviewState.Loading(parsed.link.canonicalUrl)
                viewModelScope.launch {
                    val token = if (spotifyStatus.value.isOAuthAuthenticated) {
                        spotifyController.refreshAccessTokenIfNeeded()
                        tokenStore.getSecret(SecureTokenStore.KEY_SPOTIFY_ACCESS_TOKEN)
                            .takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                    val result = container.spotifyPreviewClient.fetchPreview(parsed.link, token)
                    _spotifyPreviewState.value = result.fold(
                        onSuccess = { data -> com.joao.lume.spotify.SpotifyPreviewState.Ready(data) },
                        onFailure = { err ->
                            com.joao.lume.spotify.SpotifyPreviewState.Error(
                                rawInput = trimmed,
                                message = err.message ?: "Não foi possível carregar metadados deste link.",
                                fallbackUrl = parsed.link.canonicalUrl
                            )
                        }
                    )
                }
            }
        }
    }

    fun loadMoreSpotifyPreviewTracks() {
        val current = _spotifyPreviewState.value as? com.joao.lume.spotify.SpotifyPreviewState.Ready ?: return
        if (current.isLoadingMore || !current.data.hasMore) return
        _spotifyPreviewState.value = current.copy(isLoadingMore = true, loadMoreError = null)
        viewModelScope.launch {
            spotifyController.refreshAccessTokenIfNeeded()
            val token = tokenStore.getSecret(SecureTokenStore.KEY_SPOTIFY_ACCESS_TOKEN)
                .takeIf { it.isNotBlank() }
            val result = container.spotifyPreviewClient.fetchMoreTracks(current.data, token)
            _spotifyPreviewState.value = result.fold(
                onSuccess = { updated -> com.joao.lume.spotify.SpotifyPreviewState.Ready(updated) },
                onFailure = { err ->
                    current.copy(
                        isLoadingMore = false,
                        loadMoreError = err.message ?: "Falha ao carregar mais faixas."
                    )
                }
            )
        }
    }

    fun findLocalTrackMatch(title: String, artist: String): Track? {
        val normTitle = normalizeMatchText(title)
        if (normTitle.isBlank()) return null
        val normArtist = normalizeMatchText(artist)
        val tracks = allTracks.value
        return tracks.firstOrNull { track ->
            val tTitle = normalizeMatchText(track.displayTitle)
            val tArtist = normalizeMatchText(track.displayArtist)
            tTitle == normTitle && (normArtist.isBlank() || tArtist.contains(normArtist) || normArtist.contains(tArtist))
        }
    }

    private fun normalizeMatchText(raw: String): String {
        return raw.lowercase()
            .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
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
