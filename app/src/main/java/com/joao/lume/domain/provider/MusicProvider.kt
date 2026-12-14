package com.joao.lume.domain.provider

import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.Track
import com.joao.lume.domain.model.TrackSource

/**
 * Declares the real, honest capabilities of a music source.
 * UI menus and audio engines query these flags so Lume never promises
 * unsupported controls (e.g. applying audio effects to external streams).
 */
data class ProviderCapabilities(
    val canPlayInApp: Boolean,
    val canQueueInApp: Boolean,
    val canEditMetadata: Boolean,
    val canSearch: Boolean,
    val canOpenExternal: Boolean,
    val supportsAudioEffects: Boolean,
    val supportsOffline: Boolean
)

/**
 * Modular contract for each independent music source in Lume V2:
 * - LocalMusicProvider
 * - SpotifyMusicProvider
 * - YouTubeMusicProvider
 */
interface MusicProvider {
    val source: TrackSource
    val displayName: String
    val capabilities: ProviderCapabilities

    fun isAvailable(): Boolean

    suspend fun search(query: String): List<ExternalMusicItem>

    fun openExternally(urlOrId: String): Boolean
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
 * mixing responsibilities between them. Identifies origin and routes actions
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

    fun canApplyAudioEffects(source: TrackSource): Boolean = providerFor(source).capabilities.supportsAudioEffects

    fun openExternal(item: ExternalMusicItem): Boolean {
        return providerFor(item.source).openExternally(item.externalUrl)
    }

    fun openExternal(source: TrackSource, urlOrId: String): Boolean {
        return providerFor(source).openExternally(urlOrId)
    }
}
