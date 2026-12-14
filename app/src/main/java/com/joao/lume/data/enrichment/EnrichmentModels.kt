package com.joao.lume.data.enrichment

import com.joao.lume.domain.model.MetadataIssue
import com.joao.lume.domain.model.Track

enum class EnrichmentSource(val displayName: String) {
    MUSICBRAINZ_CAA("MusicBrainz + Cover Art Archive"),
    ITUNES("iTunes (1000x1000)"),
    DEEZER("Deezer")
}

data class EnrichmentProposal(
    val track: Track,
    val proposedCoverUrl: String?,
    val proposedArtist: String?,
    val proposedAlbum: String?,
    val musicBrainzReleaseId: String?,
    val source: EnrichmentSource,
    val issuesAddressed: Set<MetadataIssue>,
    val selected: Boolean = true
) {
    val hasChanges: Boolean
        get() = proposedCoverUrl != null || proposedArtist != null || proposedAlbum != null
}

data class LibraryAuditSummary(
    val totalTracks: Int = 0,
    val tracksWithIssues: List<Track> = emptyList(),
    val missingArtworkCount: Int = 0,
    val lowResArtworkCount: Int = 0,
    val missingArtistCount: Int = 0,
    val missingAlbumCount: Int = 0
) {
    val affectedTrackCount: Int get() = tracksWithIssues.size
}

sealed interface EnrichmentStepState {
    data class Overview(val audit: LibraryAuditSummary) : EnrichmentStepState

    data class Searching(
        val currentIndex: Int,
        val total: Int,
        val currentTrackTitle: String,
        val currentSource: String,
        val foundSoFar: Int
    ) : EnrichmentStepState

    data class Preview(
        val proposals: List<EnrichmentProposal>,
        val skippedCount: Int
    ) : EnrichmentStepState

    data class Applying(
        val currentIndex: Int,
        val total: Int,
        val currentTrackTitle: String
    ) : EnrichmentStepState

    data class Completed(
        val tracksUpdated: Int,
        val coversAdded: Int,
        val artistsFixed: Int,
        val albumsFixed: Int,
        val savedCoverPaths: List<String>
    ) : EnrichmentStepState

    data class Offline(val audit: LibraryAuditSummary) : EnrichmentStepState

    data class NothingFound(
        val checkedCount: Int,
        val audit: LibraryAuditSummary
    ) : EnrichmentStepState

    data class Error(
        val message: String,
        val audit: LibraryAuditSummary
    ) : EnrichmentStepState
}
