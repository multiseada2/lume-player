package com.joao.lume.data.enrichment

import com.joao.lume.data.local.TrackMetadataOverrideEntity
import com.joao.lume.data.repository.MusicRepository
import com.joao.lume.domain.model.MetadataIssue
import com.joao.lume.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates the multi-step "Completar minha biblioteca" guided flow:
 * Overview -> Searching -> Preview (user confirms!) -> Applying (Room + local cover files) -> Completed (Peak-End).
 */
class LibraryEnrichmentCoordinator(
    private val client: MetadataEnrichmentClient,
    private val repository: MusicRepository,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow<EnrichmentStepState>(
        EnrichmentStepState.Overview(LibraryAuditSummary())
    )
    val state: StateFlow<EnrichmentStepState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var latestAudit: LibraryAuditSummary = LibraryAuditSummary()

    fun auditTracks(tracks: List<Track>): LibraryAuditSummary {
        val withIssues = mutableListOf<Track>()
        var missingArt = 0
        var lowResArt = 0
        var missingArtist = 0
        var missingAlbum = 0

        for (track in tracks) {
            val issues = track.metadataIssues
            if (issues.isNotEmpty()) {
                withIssues += track
                if (MetadataIssue.MISSING_ARTWORK in issues) missingArt++
                if (MetadataIssue.LOW_RES_ARTWORK in issues) lowResArt++
                if (MetadataIssue.MISSING_ARTIST in issues) missingArtist++
                if (MetadataIssue.MISSING_ALBUM in issues) missingAlbum++
            }
        }

        val summary = LibraryAuditSummary(
            totalTracks = tracks.size,
            tracksWithIssues = withIssues,
            missingArtworkCount = missingArt,
            lowResArtworkCount = lowResArt,
            missingArtistCount = missingArtist,
            missingAlbumCount = missingAlbum
        )
        latestAudit = summary
        if (_state.value is EnrichmentStepState.Overview) {
            _state.value = EnrichmentStepState.Overview(summary)
        }
        return summary
    }

    fun resetToOverview(tracks: List<Track>) {
        activeJob?.cancel()
        val summary = auditTracks(tracks)
        _state.value = EnrichmentStepState.Overview(summary)
    }

    fun startSearch(tracks: List<Track>) {
        activeJob?.cancel()
        val audit = auditTracks(tracks)

        if (!client.isNetworkAvailable()) {
            _state.value = EnrichmentStepState.Offline(audit)
            return
        }

        val candidates = audit.tracksWithIssues
        if (candidates.isEmpty()) {
            _state.value = EnrichmentStepState.Overview(audit)
            return
        }

        activeJob = scope.launch {
            val proposals = mutableListOf<EnrichmentProposal>()
            var skipped = 0
            var wentOffline = false

            try {
                candidates.forEachIndexed { index, track ->
                    _state.value = EnrichmentStepState.Searching(
                        currentIndex = index + 1,
                        total = candidates.size,
                        currentTrackTitle = track.displayTitle,
                        currentSource = "MusicBrainz",
                        foundSoFar = proposals.size
                    )

                    val lookup = client.lookupTrack(track) { sourceLabel ->
                        _state.value = EnrichmentStepState.Searching(
                            currentIndex = index + 1,
                            total = candidates.size,
                            currentTrackTitle = track.displayTitle,
                            currentSource = sourceLabel,
                            foundSoFar = proposals.size
                        )
                    }

                    when (lookup) {
                        MetadataEnrichmentClient.LookupResult.Offline -> {
                            wentOffline = true
                            return@forEachIndexed
                        }
                        MetadataEnrichmentClient.LookupResult.NotFound -> skipped++
                        is MetadataEnrichmentClient.LookupResult.Found -> proposals += lookup.proposal
                    }
                }

                _state.value = when {
                    wentOffline && proposals.isEmpty() -> EnrichmentStepState.Offline(audit)
                    proposals.isEmpty() -> EnrichmentStepState.NothingFound(candidates.size, audit)
                    else -> EnrichmentStepState.Preview(proposals = proposals, skippedCount = skipped)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.value = EnrichmentStepState.Error(
                    message = t.message ?: "Não foi possível consultar os catálogos de capas agora.",
                    audit = audit
                )
            }
        }
    }

    fun toggleProposalSelection(trackId: String) {
        val current = _state.value as? EnrichmentStepState.Preview ?: return
        _state.value = current.copy(
            proposals = current.proposals.map { item ->
                if (item.track.id == trackId) item.copy(selected = !item.selected) else item
            }
        )
    }

    fun setAllSelected(selected: Boolean) {
        val current = _state.value as? EnrichmentStepState.Preview ?: return
        _state.value = current.copy(
            proposals = current.proposals.map { it.copy(selected = selected) }
        )
    }

    fun applySelectedProposals() {
        val preview = _state.value as? EnrichmentStepState.Preview ?: return
        val chosen = preview.proposals.filter { it.selected && it.hasChanges }
        if (chosen.isEmpty()) return

        activeJob?.cancel()
        activeJob = scope.launch {
            val entitiesToSave = mutableListOf<TrackMetadataOverrideEntity>()
            val savedCovers = mutableListOf<String>()
            var coversAdded = 0
            var artistsFixed = 0
            var albumsFixed = 0

            try {
                chosen.forEachIndexed { index, proposal ->
                    _state.value = EnrichmentStepState.Applying(
                        currentIndex = index + 1,
                        total = chosen.size,
                        currentTrackTitle = proposal.track.displayTitle
                    )

                    var coverPath = proposal.track.enrichedCoverPath
                    if (proposal.proposedCoverUrl != null) {
                        val downloaded = client.downloadCoverToCache(
                            imageUrl = proposal.proposedCoverUrl,
                            trackId = proposal.track.id
                        )
                        if (downloaded != null) {
                            coverPath = downloaded.absolutePath
                            savedCovers += downloaded.absolutePath
                            coversAdded++
                        }
                    }

                    val artistToSave = proposal.proposedArtist ?: proposal.track.enrichedArtist
                    val albumToSave = proposal.proposedAlbum ?: proposal.track.enrichedAlbum
                    if (proposal.proposedArtist != null) artistsFixed++
                    if (proposal.proposedAlbum != null) albumsFixed++

                    entitiesToSave += TrackMetadataOverrideEntity(
                        trackId = proposal.track.id,
                        coverFilePath = coverPath,
                        artist = artistToSave,
                        album = albumToSave,
                        title = proposal.track.enrichedTitle,
                        musicBrainzId = proposal.musicBrainzReleaseId,
                        source = proposal.source.name,
                        updatedAt = System.currentTimeMillis()
                    )
                }

                repository.saveMetadataOverrides(entitiesToSave)

                _state.value = EnrichmentStepState.Completed(
                    tracksUpdated = entitiesToSave.size,
                    coversAdded = coversAdded,
                    artistsFixed = artistsFixed,
                    albumsFixed = albumsFixed,
                    savedCoverPaths = savedCovers
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.value = EnrichmentStepState.Error(
                    message = t.message ?: "Erro ao salvar as capas no cache local.",
                    audit = latestAudit
                )
            }
        }
    }

    fun cancelActiveTask() {
        activeJob?.cancel()
        _state.value = EnrichmentStepState.Overview(latestAudit)
    }
}
