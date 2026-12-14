package com.joao.lume.domain.model

import android.net.Uri
import java.io.File

enum class TrackSource {
    LOCAL,
    SPOTIFY
}

enum class MetadataIssue {
    MISSING_ARTWORK,
    LOW_RES_ARTWORK,
    MISSING_ARTIST,
    MISSING_ALBUM
}

enum class SortOption(val label: String) {
    TITLE("Título"),
    ARTIST("Artista"),
    DATE_ADDED("Mais recentes"),
    MOST_PLAYED("Mais tocadas")
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

data class Track(
    val id: String,
    val mediaStoreId: Long,
    val contentUri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val trackNumber: Int,
    val year: Int,
    val dateAddedSec: Long,
    val albumArtUri: Uri?,
    val artworkWidth: Int = 0,
    val artworkHeight: Int = 0,
    val hasValidArt: Boolean = false,
    val enrichedCoverPath: String? = null,
    val enrichedArtist: String? = null,
    val enrichedAlbum: String? = null,
    val enrichedTitle: String? = null,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val source: TrackSource = TrackSource.LOCAL
) {
    val displayTitle: String
        get() = enrichedTitle?.takeIf { it.isNotBlank() } ?: title.ifBlank { "Faixa sem título" }

    val displayArtist: String
        get() = enrichedArtist?.takeIf { it.isNotBlank() }
            ?: artist.takeUnless { isUnknownMetadata(it) }
            ?: "Artista desconhecido"

    val displayAlbum: String
        get() = enrichedAlbum?.takeIf { it.isNotBlank() }
            ?: album.takeUnless { isUnknownMetadata(it) }
            ?: "Álbum desconhecido"

    val effectiveArtworkModel: Any?
        get() {
            val localFile = enrichedCoverPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            return localFile ?: if (hasValidArt) albumArtUri else null
        }

    val artworkKey: String
        get() = enrichedCoverPath?.let { "file:$it" } ?: "album:$albumId:$id"

    val metadataIssues: Set<MetadataIssue>
        get() = buildSet {
            val hasEnrichedCover = enrichedCoverPath?.let { File(it).exists() } == true
            if (!hasEnrichedCover) {
                if (!hasValidArt) {
                    add(MetadataIssue.MISSING_ARTWORK)
                } else if (artworkWidth in 1..399 || artworkHeight in 1..399) {
                    add(MetadataIssue.LOW_RES_ARTWORK)
                }
            }
            if (enrichedArtist.isNullOrBlank() && isUnknownMetadata(artist)) {
                add(MetadataIssue.MISSING_ARTIST)
            }
            if (enrichedAlbum.isNullOrBlank() && isUnknownMetadata(album)) {
                add(MetadataIssue.MISSING_ALBUM)
            }
        }

    companion object {
        fun isUnknownMetadata(value: String?): Boolean {
            if (value.isNullOrBlank()) return true
            val normalized = value.trim().lowercase()
            return normalized == "<unknown>" ||
                normalized == "unknown" ||
                normalized == "unknown artist" ||
                normalized == "unknown album" ||
                normalized == "artista desconhecido" ||
                normalized == "álbum desconhecido" ||
                normalized == "desconhecido"
        }
    }
}

data class AlbumSummary(
    val key: String,
    val name: String,
    val artist: String,
    val artworkModel: Any?,
    val trackCount: Int,
    val year: Int,
    val tracks: List<Track>
)

data class ArtistSummary(
    val key: String,
    val name: String,
    val artworkModel: Any?,
    val albumCount: Int,
    val trackCount: Int,
    val tracks: List<Track>
)

data class LocalPlaylist(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val tracks: List<Track>
) {
    val coverModel: Any? get() = tracks.firstOrNull { it.effectiveArtworkModel != null }?.effectiveArtworkModel
}

data class PlaybackState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val isConnected: Boolean = false
)
