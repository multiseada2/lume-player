package com.joao.lume.data.provider

import com.joao.lume.data.repository.MusicRepository
import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.TrackSource
import com.joao.lume.domain.provider.MusicProvider
import com.joao.lume.domain.provider.ProviderCapabilities
import kotlinx.coroutines.flow.first

/**
 * Independent local music library provider adapter.
 * Owns offline MediaStore audio discovery, metadata editing, and local playback capabilities.
 */
class LocalMusicProvider(
    private val repository: MusicRepository
) : MusicProvider {

    override val source: TrackSource = TrackSource.LOCAL
    override val displayName: String = "Biblioteca local"

    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        canPlayInApp = true,
        canQueueInApp = true,
        canEditMetadata = true,
        canSearch = true,
        canOpenExternal = false,
        supportsAudioEffects = true,
        supportsOffline = true
    )

    override fun isAvailable(): Boolean = repository.hasAudioPermission()

    override suspend fun search(query: String): List<ExternalMusicItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val tracks = repository.tracks.first()
        return tracks
            .filter {
                it.displayTitle.lowercase().contains(q) ||
                    it.displayArtist.lowercase().contains(q) ||
                    it.displayAlbum.lowercase().contains(q)
            }
            .take(25)
            .map { track ->
                ExternalMusicItem(
                    id = track.id,
                    title = track.displayTitle,
                    artist = track.displayArtist,
                    album = track.displayAlbum,
                    externalUrl = track.contentUri.toString(),
                    source = TrackSource.LOCAL,
                    durationMs = track.durationMs
                )
            }
    }

    override fun openExternally(urlOrId: String): Boolean = false
}
