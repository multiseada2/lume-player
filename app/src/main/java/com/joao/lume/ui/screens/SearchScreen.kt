package com.joao.lume.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joao.lume.domain.model.ArtistSummary
import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.Track
import com.joao.lume.ui.SearchResults
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.components.LumeSpectrum
import com.joao.lume.ui.components.TrackListRow
import com.joao.lume.ui.theme.LocalLumeColors
import com.joao.lume.ui.theme.LocalLumeSettings

private enum class SearchOriginTab(val label: String) {
    LOCAL("Local"),
    YOUTUBE_MUSIC("YouTube Music"),
    SPOTIFY("Spotify")
}

/**
 * Unified Search Screen (V3.1):
 * - Separates origins cleanly into Local, YouTube Music, and Spotify chips (never mixes IDs/queues).
 * - Thumb-reach bottom search bar lifting smoothly with the IME.
 * - Uses [LocalLumeColors] (AMOLED Dark + Warm-Paper Light) & Global [LumeSpectrum].
 */
@Composable
fun SearchScreen(
    query: String,
    results: SearchResults,
    recentSearches: List<String>,
    topArtists: List<ArtistSummary>,
    youtubeResults: List<ExternalMusicItem>,
    spotifyResults: List<ExternalMusicItem>,
    playbackState: PlaybackState,
    topInset: Dp,
    bottomChromeHeight: Dp,
    onQueryChange: (String) -> Unit,
    onSearchYouTube: (String) -> Unit,
    onSearchYouTubeExternal: (String) -> Unit,
    onSearchSpotify: (String) -> Unit,
    onSearchSpotifyExternal: (String) -> Unit,
    onOpenExternalUrl: (ExternalMusicItem) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onTrackOptions: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalLumeColors.current
    val settings = LocalLumeSettings.current
    var selectedOrigin by remember { mutableStateOf(SearchOriginTab.LOCAL) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(top = topInset + 12.dp, bottom = 16.dp)
        ) {
            item(key = "search_header", contentType = "header") {
                Text(
                    text = "Busca",
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }

            if (settings.isSpectrumActive && settings.spectrumShowInSearch && playbackState.currentTrack != null) {
                item(key = "search_spectrum") {
                    LumeSpectrum(
                        isPlaying = playbackState.isPlaying,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                }
            }

            item(key = "search_origin_tabs") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(SearchOriginTab.entries, key = { it.name }) { origin ->
                        val selected = origin == selectedOrigin
                        FilterChip(
                            selected = selected,
                            onClick = { selectedOrigin = origin },
                            label = { Text(origin.label, style = MaterialTheme.typography.labelLarge) },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accent,
                                selectedLabelColor = colors.onAccent,
                                containerColor = colors.surface,
                                labelColor = colors.textSecondary
                            ),
                            border = null
                        )
                    }
                }
            }

            when (selectedOrigin) {
                SearchOriginTab.LOCAL -> {
                    if (query.isBlank()) {
                        if (recentSearches.isNotEmpty()) {
                            item(key = "recent_searches_title") {
                                Text(
                                    text = "Pesquisas recentes",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)
                                )
                            }
                            item(key = "recent_searches_chips") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(recentSearches.take(8), key = { "rec_q_$it" }) { recent ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(colors.surface)
                                                .border(1.dp, colors.divider, RoundedCornerShape(999.dp))
                                                .clickable { onQueryChange(recent) }
                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text(recent, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                                        }
                                    }
                                }
                            }
                        }

                        if (topArtists.isNotEmpty()) {
                            item(key = "quick_artists_title", contentType = "section_title") {
                                Text(
                                    text = "Artistas na sua biblioteca",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp)
                                )
                            }
                            item(key = "quick_artists_chips", contentType = "chip_row") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(
                                        items = topArtists.take(10),
                                        key = { "hint_artist_${it.key}" },
                                        contentType = { "artist_chip" }
                                    ) { artist ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(colors.surface)
                                                .clickable { onQueryChange(artist.name) }
                                                .padding(horizontal = 14.dp, vertical = 9.dp)
                                        ) {
                                            Text(
                                                text = artist.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = colors.textPrimary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (results.isEmpty) {
                        item(key = "search_no_results", contentType = "empty") {
                            Text(
                                text = "Nenhum resultado local para \"${query.trim()}\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
                            )
                        }
                    } else {
                        if (results.tracks.isNotEmpty()) {
                            item(key = "res_tracks_header", contentType = "section_title") {
                                Text(
                                    text = "Músicas locais (${results.tracks.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                                )
                            }
                            itemsIndexed(
                                items = results.tracks,
                                key = { _, item -> "search_track_${item.id}" },
                                contentType = { _, _ -> "track_row" }
                            ) { index, track ->
                                TrackListRow(
                                    track = track,
                                    isCurrent = playbackState.currentTrack?.id == track.id,
                                    isPlaying = playbackState.isPlaying,
                                    onClick = { onPlayTracks(results.tracks, index) },
                                    onMoreClick = { onTrackOptions(track) }
                                )
                            }
                        }

                        if (results.albums.isNotEmpty()) {
                            item(key = "res_albums_header", contentType = "section_title") {
                                Text(
                                    text = "Álbuns (${results.albums.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)
                                )
                            }
                            items(
                                items = results.albums,
                                key = { "search_album_${it.key}" },
                                contentType = { "album_row" }
                            ) { album ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPlayTracks(album.tracks, 0) }
                                        .padding(horizontal = 20.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ArtworkThumbnail(
                                        model = album.artworkModel,
                                        contentDescription = album.name,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.size(50.dp)
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = album.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${album.artist}  •  ${album.trackCount} músicas",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SearchOriginTab.YOUTUBE_MUSIC -> {
                    item(key = "ytm_search_action") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Busca no YouTube Music (catálogo externo — abre no app oficial)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onSearchYouTube(query) },
                                    enabled = query.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Buscar via API v3") }
                                OutlinedButton(
                                    onClick = { onSearchYouTubeExternal(query) },
                                    enabled = query.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Abrir no app") }
                            }
                        }
                    }
                    items(youtubeResults, key = { "s_ytm_${it.id}" }) { item ->
                        ExternalSearchRow(item = item, onClick = { onOpenExternalUrl(item) })
                    }
                }

                SearchOriginTab.SPOTIFY -> {
                    item(key = "sp_search_action") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Busca no Spotify (Web API OAuth PKCE — reprodução no app oficial)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onSearchSpotify(query) },
                                    enabled = query.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Buscar via Web API") }
                                OutlinedButton(
                                    onClick = { onSearchSpotifyExternal(query) },
                                    enabled = query.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Abrir no app") }
                            }
                        }
                    }
                    items(spotifyResults, key = { "s_sp_${it.id}" }) { item ->
                        ExternalSearchRow(item = item, onClick = { onOpenExternalUrl(item) })
                    }
                }
            }
        }

        // Thumb-first search bar positioned at bottom above floating chrome
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = bottomChromeHeight
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surfaceRaised)
                    .border(1.dp, colors.divider, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Buscar música, artista ou álbum...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Limpar busca",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExternalSearchRow(
    item: ExternalMusicItem,
    onClick: () -> Unit
) {
    val colors = LocalLumeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkThumbnail(
            model = item.artworkUrl,
            contentDescription = item.title,
            shape = RoundedCornerShape(12.dp),
            decodeSizePx = 128,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${item.artist} • ${item.source.label} (externo)",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = "Abrir externamente",
            tint = colors.textMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}
