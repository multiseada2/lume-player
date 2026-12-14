package com.joao.lume.domain.model

import android.net.Uri
import java.io.File

enum class TrackSource(val label: String) {
    LOCAL("Local"),
    SPOTIFY("Spotify"),
    YOUTUBE_MUSIC("YouTube Music")
}

enum class MetadataEditOrigin(val label: String) {
    ORIGINAL("Original do arquivo"),
    APP_DB_ONLY("Editado no app (BD local)"),
    FILE_WRITTEN("Gravado no arquivo")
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
    val albumArtist: String = "",
    val genre: String = "",
    val composer: String = "",
    val albumId: Long,
    val durationMs: Long,
    val trackNumber: Int,
    val discNumber: Int = 0,
    val year: Int,
    val dateAddedSec: Long,
    val albumArtUri: Uri?,
    val artworkWidth: Int = 0,
    val artworkHeight: Int = 0,
    val hasValidArt: Boolean = false,
    val filePath: String? = null,
    val mimeType: String? = null,
    val enrichedCoverPath: String? = null,
    val hasValidEnrichedCover: Boolean = false,
    val enrichedArtist: String? = null,
    val enrichedAlbum: String? = null,
    val enrichedTitle: String? = null,
    val enrichedAlbumArtist: String? = null,
    val enrichedGenre: String? = null,
    val enrichedYear: Int? = null,
    val enrichedTrackNumber: Int? = null,
    val enrichedDiscNumber: Int? = null,
    val enrichedComposer: String? = null,
    val metadataOrigin: MetadataEditOrigin = MetadataEditOrigin.ORIGINAL,
    val backupFilePath: String? = null,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val source: TrackSource = TrackSource.LOCAL,
    val externalUrl: String? = null,
    val youtubeMusicUrl: String? = null,
    val precomputedMetadataIssues: Set<MetadataIssue>? = null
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

    val displayAlbumArtist: String
        get() = enrichedAlbumArtist?.takeIf { it.isNotBlank() }
            ?: albumArtist.takeUnless { isUnknownMetadata(it) }
            ?: displayArtist

    val displayGenre: String
        get() = enrichedGenre?.takeIf { it.isNotBlank() } ?: genre

    val displayComposer: String
        get() = enrichedComposer?.takeIf { it.isNotBlank() } ?: composer

    val displayYear: Int
        get() = enrichedYear?.takeIf { it > 0 } ?: year

    val displayTrackNumber: Int
        get() = enrichedTrackNumber?.takeIf { it > 0 } ?: trackNumber

    val displayDiscNumber: Int
        get() = enrichedDiscNumber?.takeIf { it > 0 } ?: discNumber

    val folderPath: String
        get() = filePath?.substringBeforeLast('/')?.ifBlank { "Armazenamento interno" }
            ?: "Armazenamento interno"

    /**
     * Zero-I/O artwork model resolution.
     * [hasValidEnrichedCover] is validated off-thread when merging Room overrides.
     */
    val effectiveArtworkModel: Any?
        get() {
            if (hasValidEnrichedCover && !enrichedCoverPath.isNullOrBlank()) {
                return File(enrichedCoverPath)
            }
            return if (hasValidArt) albumArtUri else null
        }

    val artworkKey: String
        get() = if (hasValidEnrichedCover && !enrichedCoverPath.isNullOrBlank()) {
            "file:$enrichedCoverPath"
        } else {
            "album:$albumId:$id"
        }

    val metadataIssues: Set<MetadataIssue>
        get() = precomputedMetadataIssues ?: computeMetadataIssues(
            hasEnrichedCover = hasValidEnrichedCover,
            hasValidArt = hasValidArt,
            artworkWidth = artworkWidth,
            artworkHeight = artworkHeight,
            enrichedArtist = enrichedArtist,
            artist = artist,
            enrichedAlbum = enrichedAlbum,
            album = album
        )

    companion object {
        fun computeMetadataIssues(
            hasEnrichedCover: Boolean,
            hasValidArt: Boolean,
            artworkWidth: Int,
            artworkHeight: Int,
            enrichedArtist: String?,
            artist: String,
            enrichedAlbum: String?,
            album: String
        ): Set<MetadataIssue> = buildSet {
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

data class ExternalMusicItem(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUrl: String? = null,
    val externalUrl: String,
    val source: TrackSource,
    val durationMs: Long = 0L,
    val isPlaylist: Boolean = false,
    val linkedLocalTrackId: String? = null
)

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
    val customImagePath: String? = null,
    val albumCount: Int,
    val trackCount: Int,
    val tracks: List<Track>
) {
    val effectiveArtworkModel: Any?
        get() = customImagePath?.takeIf { it.isNotBlank() }?.let(::File) ?: artworkModel
}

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
    val isConnected: Boolean = false,
    val activeSource: TrackSource = TrackSource.LOCAL
)
