package com.joao.lume.domain.provider

import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.Track
import com.joao.lume.domain.model.TrackSource

/**
 * Declares the real, verified capabilities of a music source.
 * UI menus and audio engines query these flags so Lume never promises
 * unsupported controls (e.g. applying audio effects to external streams
 * or pretending a Data API catalog item can play inside ExoPlayer).
 */
data class ProviderCapabilities(
    val canPlayInApp: Boolean,
    val canQueueInApp: Boolean,
    val canEditMetadata: Boolean,
    val canSearch: Boolean,
    val canOpenExternal: Boolean,
    val supportsAudioEffects: Boolean,
    val supportsOffline: Boolean,
    val canResolvePlaylists: Boolean = false
)

/**
 * Distinguishes the real playback engine active in the UI.
 */
enum class PlaybackEngineKind(val label: String) {
    LOCAL_MEDIA3("Reprodução local (Media3)"),
    SPOTIFY_APP_REMOTE("Spotify App Remote"),
    EXTERNAL_DELEGATED("Reprodução externa (app oficial)")
}

/**
 * Common, source-namespaced representation of a resolved external playlist page.
 * Preserves original playlist ordering and tracks unavailable/private items transparently.
 */
data class ExternalPlaylistPage(
    val source: TrackSource,
    val playlistId: String,
    val title: String,
    val externalUrl: String,
    val items: List<ExternalMusicItem>,
    val nextPageToken: String? = null,
    val totalResults: Int = items.size,
    val unavailableCount: Int = 0,
    val errorMessage: String? = null
) {
    val hasMore: Boolean get() = !nextPageToken.isNullOrBlank()
}

/**
 * Modular contract for each independent music source in Lume 3.0:
 * - LocalMusicProvider (Media3 + MediaStore)
 * - SpotifyController (OAuth PKCE + Web API + official App Links / App Remote)
 * - YouTubeMusicProvider (YouTube Data API v3 + oEmbed + official App Links)
 */
interface MusicProvider {
    val source: TrackSource
    val displayName: String
    val capabilities: ProviderCapabilities

    fun isAvailable(): Boolean

    suspend fun search(query: String): List<ExternalMusicItem>

    fun openExternally(urlOrId: String): Boolean
}

/**
 * Catalog-only contract separating metadata/playlist discovery from audio playback.
 */
interface MusicCatalogProvider : MusicProvider {
    suspend fun resolvePlaylistPage(
        playlistUrlOrId: String,
        pageToken: String? = null
    ): ExternalPlaylistPage
}

data class MultiSourceSearchResult(
    val query: String,
    val localTracks: List<Track> = emptyList(),
    val spotifyItems: List<ExternalMusicItem> = emptyList(),
    val youtubeMusicItems: List<ExternalMusicItem> = emptyList()
) {
    val isEmpty: Boolean
        get() = localTracks.isEmpty() && spotifyItems.isEmpty() && youtubeMusicItems.isEmpty()
}

/**
 * Central hub organizing content across all 3 independent sources without
 * mixing responsibilities or queues between them. Identifies origin and routes actions
 * to the appropriate playback/provider engine.
 */
class MultiSourceMusicHub(
    val localProvider: MusicProvider,
    val spotifyProvider: MusicProvider,
    val youtubeMusicProvider: MusicProvider
) {
    val allProviders: List<MusicProvider>
        get() = listOf(localProvider, spotifyProvider, youtubeMusicProvider)

    fun providerFor(source: TrackSource): MusicProvider = when (source) {
        TrackSource.LOCAL -> localProvider
        TrackSource.SPOTIFY -> spotifyProvider
        TrackSource.YOUTUBE_MUSIC -> youtubeMusicProvider
    }

    fun capabilitiesFor(source: TrackSource): ProviderCapabilities = providerFor(source).capabilities

    fun engineFor(source: TrackSource): PlaybackEngineKind = when (source) {
        TrackSource.LOCAL -> PlaybackEngineKind.LOCAL_MEDIA3
        TrackSource.SPOTIFY -> if (spotifyProvider.capabilities.canPlayInApp) {
            PlaybackEngineKind.SPOTIFY_APP_REMOTE
        } else {
            PlaybackEngineKind.EXTERNAL_DELEGATED
        }
        TrackSource.YOUTUBE_MUSIC -> PlaybackEngineKind.EXTERNAL_DELEGATED
    }

    fun canApplyAudioEffects(source: TrackSource): Boolean = providerFor(source).capabilities.supportsAudioEffects

    fun openExternal(item: ExternalMusicItem): Boolean {
        return providerFor(item.source).openExternally(item.externalUrl)
    }

    fun openExternal(source: TrackSource, urlOrId: String): Boolean {
        return providerFor(source).openExternally(urlOrId)
    }
}
