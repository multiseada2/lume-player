package com.joao.lume.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joao.lume.domain.model.ArtistSummary
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.Track
import com.joao.lume.ui.SearchResults
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.components.TrackListRow
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LumePalette

/**
 * Local instant search screen with the search input anchored at the BOTTOM (within thumb reach),
 * sitting cleanly above the floating navigation chrome and lifting automatically with the IME.
 */
@Composable
fun SearchScreen(
    query: String,
    results: SearchResults,
    topArtists: List<ArtistSummary>,
    playbackState: PlaybackState,
    topInset: Dp,
    bottomChromeHeight: Dp,
    onQueryChange: (String) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onTrackOptions: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalDynamicPalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LumePalette.PureBlack)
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
                    color = LumePalette.TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }

            if (query.isBlank()) {
                item(key = "search_prompt", contentType = "hint") {
                    Text(
                        text = "Busque músicas, álbuns ou artistas da sua biblioteca local. O campo de busca fica embaixo, perto do polegar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LumePalette.TextSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }

                if (topArtists.isNotEmpty()) {
                    item(key = "quick_artists_title", contentType = "section_title") {
                        Text(
                            text = "Artistas na sua biblioteca",
                            style = MaterialTheme.typography.titleMedium,
                            color = LumePalette.TextPrimary,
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
                                        .background(LumePalette.SurfaceLow)
                                        .clickable { onQueryChange(artist.name) }
                                        .padding(horizontal = 14.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = LumePalette.TextPrimary,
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
                        color = LumePalette.TextSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
                    )
                }
            } else {
                if (results.tracks.isNotEmpty()) {
                    item(key = "res_tracks_header", contentType = "section_title") {
                        Text(
                            text = "Músicas (${results.tracks.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = LumePalette.TextSecondary,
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
                            color = LumePalette.TextSecondary,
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
                                    color = LumePalette.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${album.artist}  •  ${album.trackCount} músicas",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LumePalette.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Thumb-first search bar positioned at the bottom above floating controls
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
                    .background(LumePalette.SurfaceMedium)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = palette.accent,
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
                            color = LumePalette.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = LumePalette.TextPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Limpar busca",
                            tint = LumePalette.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
