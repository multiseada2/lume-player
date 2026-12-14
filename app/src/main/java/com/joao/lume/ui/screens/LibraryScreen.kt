package com.joao.lume.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joao.lume.data.enrichment.LibraryAuditSummary
import com.joao.lume.data.repository.LibraryLoadState
import com.joao.lume.data.settings.LibraryLayout
import com.joao.lume.domain.model.AlbumSummary
import com.joao.lume.domain.model.ArtistSummary
import com.joao.lume.domain.model.LocalPlaylist
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.SortOption
import com.joao.lume.domain.model.Track
import com.joao.lume.ui.LibrarySection
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.components.CreatePlaylistDialog
import com.joao.lume.ui.components.LumeSpectrum
import com.joao.lume.ui.components.TrackListRow
import com.joao.lume.ui.components.TrackRowSkeleton
import com.joao.lume.ui.theme.LocalLumeColors
import com.joao.lume.ui.theme.LocalLumeSettings

private sealed interface LibraryDrilldown {
    data class Album(val key: String) : LibraryDrilldown
    data class Artist(val key: String) : LibraryDrilldown
    data class Playlist(val id: Long) : LibraryDrilldown
}

@Composable
fun LibraryScreen(
    tracks: List<Track>,
    albums: List<AlbumSummary>,
    artists: List<ArtistSummary>,
    playlists: List<LocalPlaylist>,
    favoriteTracks: List<Track>,
    recentTracks: List<Track>,
    selectedSection: LibrarySection,
    sortOption: SortOption,
    loadState: LibraryLoadState,
    playbackState: PlaybackState,
    auditSummary: LibraryAuditSummary,
    topInset: Dp,
    bottomInset: Dp,
    onSelectSection: (LibrarySection) -> Unit,
    onSelectSort: (SortOption) -> Unit,
    onToggleLibraryLayout: () -> Unit = {},
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onTrackOptions: (Track) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (LocalPlaylist) -> Unit,
    onOpenEnrichment: () -> Unit,
    onBatchEditTracks: (List<Track>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalLumeColors.current
    val settings = LocalLumeSettings.current
    val listState = rememberLazyListState()
    var drilldown by remember { mutableStateOf<LibraryDrilldown?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedTrackIds by remember { mutableStateOf(setOf<String>()) }
    var visibleTrackLimit by remember(tracks.size, sortOption) { mutableStateOf(80) }

    BackHandler(enabled = drilldown != null || isSelectionMode) {
        if (isSelectionMode) {
            isSelectionMode = false
            selectedTrackIds = emptySet()
        } else {
            drilldown = null
        }
    }

    Box(modifier = modifier.fillMaxSize().background(colors.background)) {
        // Keep main list mounted so scroll position is preserved when returning from drilldown!
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topInset + 12.dp, bottom = bottomInset)
        ) {
            item(key = "lib_header", contentType = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Biblioteca",
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.textPrimary
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (auditSummary.affectedTrackCount > 0) {
                            IconButton(onClick = onOpenEnrichment) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
                                    contentDescription = "Completar capas e artistas",
                                    tint = colors.accent
                                )
                            }
                        }

                        // Live List / Grid layout toggle synced to LumeSettings.libraryLayout
                        IconButton(onClick = onToggleLibraryLayout) {
                            Icon(
                                imageVector = if (settings.libraryLayout == LibraryLayout.GRID) {
                                    Icons.AutoMirrored.Rounded.ViewList
                                } else {
                                    Icons.Rounded.GridView
                                },
                                contentDescription = if (settings.libraryLayout == LibraryLayout.GRID) {
                                    "Mudar para lista"
                                } else {
                                    "Mudar para grade"
                                },
                                tint = colors.textPrimary
                            )
                        }

                        Box {
                            IconButton(onClick = { sortMenuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapVert,
                                    contentDescription = "Ordenar músicas",
                                    tint = colors.textPrimary
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false },
                                containerColor = colors.surfaceRaised
                            ) {
                                SortOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.label,
                                                color = if (option == sortOption) colors.accent else colors.textPrimary
                                            )
                                        },
                                        onClick = {
                                            onSelectSort(option)
                                            sortMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (settings.isSpectrumActive && settings.spectrumShowInLibrary && playbackState.currentTrack != null) {
                item(key = "lib_spectrum") {
                    LumeSpectrum(
                        isPlaying = playbackState.isPlaying,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                }
            }

            item(key = "lib_sections", contentType = "chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = LibrarySection.entries,
                        key = { it.name },
                        contentType = { "filter_chip" }
                    ) { section ->
                        val selected = section == selectedSection
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSection(section) },
                            label = {
                                Text(
                                    text = section.label,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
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

            if (loadState == LibraryLoadState.SCANNING) {
                items(count = 8, key = { "lib_skel_$it" }, contentType = { "skeleton" }) {
                    TrackRowSkeleton()
                }
                return@LazyColumn
            }

            when (selectedSection) {
                LibrarySection.SONGS -> {
                    if (tracks.isEmpty()) {
                        item(key = "empty_songs", contentType = "empty") {
                            LibraryEmptyNotice("Nenhuma música encontrada no aparelho.")
                        }
                    } else {
                        item(key = "songs_meta", contentType = "meta_row") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isSelectionMode) {
                                        "${selectedTrackIds.size} selecionadas"
                                    } else {
                                        "${tracks.size} músicas  •  ${sortOption.label}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (isSelectionMode && selectedTrackIds.isNotEmpty()) {
                                        Text(
                                            text = "Editar (${selectedTrackIds.size})",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.accent,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    val chosen = tracks.filter { it.id in selectedTrackIds }
                                                    isSelectionMode = false
                                                    selectedTrackIds = emptySet()
                                                    onBatchEditTracks(chosen)
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isSelectionMode) "Cancelar" else "Selecionar",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.textSecondary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                isSelectionMode = !isSelectionMode
                                                if (!isSelectionMode) selectedTrackIds = emptySet()
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                    if (!isSelectionMode) {
                                        Text(
                                            text = "Aleatório",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.accent,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { onShuffleTracks(tracks) }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        val pagedTracks = tracks.take(visibleTrackLimit)
                        if (settings.libraryLayout == LibraryLayout.GRID && !isSelectionMode) {
                            val pairs = pagedTracks.chunked(2)
                            itemsIndexed(
                                items = pairs,
                                key = { _, pair -> "song_grid_${pair.first().id}" },
                                contentType = { _, _ -> "track_grid_pair" }
                            ) { rowIdx, pair ->
                                if (rowIdx == pairs.lastIndex && pagedTracks.size < tracks.size) {
                                    LaunchedEffect(pagedTracks.size) { visibleTrackLimit += 80 }
                                }
                                TrackGridPairRow(
                                    pair = pair,
                                    baseIndex = rowIdx * 2,
                                    fullList = tracks,
                                    currentTrackId = playbackState.currentTrack?.id,
                                    onPlayTracks = onPlayTracks,
                                    onTrackOptions = onTrackOptions
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = pagedTracks,
                                key = { _, item -> "song_${item.id}" },
                                contentType = { _, _ -> "track_row" }
                            ) { index, track ->
                                if (index == pagedTracks.lastIndex && pagedTracks.size < tracks.size) {
                                    LaunchedEffect(pagedTracks.size) { visibleTrackLimit += 80 }
                                }
                                if (isSelectionMode) {
                                    val checked = track.id in selectedTrackIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedTrackIds = if (checked) selectedTrackIds - track.id else selectedTrackIds + track.id
                                            }
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = {
                                                selectedTrackIds = if (checked) selectedTrackIds - track.id else selectedTrackIds + track.id
                                            }
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(track.displayTitle, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(track.displayArtist, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                } else {
                                    TrackListRow(
                                        track = track,
                                        isCurrent = playbackState.currentTrack?.id == track.id,
                                        isPlaying = playbackState.isPlaying,
                                        onClick = { onPlayTracks(tracks, index) },
                                        onMoreClick = { onTrackOptions(track) }
                                    )
                                }
                            }
                        }
                    }
                }

                LibrarySection.ALBUMS -> {
                    if (albums.isEmpty()) {
                        item(key = "empty_albums", contentType = "empty") {
                            LibraryEmptyNotice("Nenhum álbum disponível ainda.")
                        }
                    } else {
                        val rows = albums.chunked(2)
                        itemsIndexed(
                            items = rows,
                            key = { _, pair -> "album_pair_${pair.first().key}" },
                            contentType = { _, _ -> "album_pair" }
                        ) { _, pair ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                pair.forEach { album ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { drilldown = LibraryDrilldown.Album(album.key) }
                                    ) {
                                        ArtworkThumbnail(
                                            model = album.artworkModel,
                                            contentDescription = "Capa de ${album.name}",
                                            shape = RoundedCornerShape(16.dp),
                                            iconSize = 36.dp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = album.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = album.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                LibrarySection.ARTISTS -> {
                    if (artists.isEmpty()) {
                        item(key = "empty_artists", contentType = "empty") {
                            LibraryEmptyNotice("Nenhum artista encontrado ainda.")
                        }
                    } else {
                        items(
                            items = artists,
                            key = { "artist_${it.key}" },
                            contentType = { "artist_row" }
                        ) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { drilldown = LibraryDrilldown.Artist(artist.key) }
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (artist.effectiveArtworkModel != null) {
                                    ArtworkThumbnail(
                                        model = artist.effectiveArtworkModel,
                                        contentDescription = artist.name,
                                        shape = CircleShape,
                                        modifier = Modifier.size(54.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(colors.surfaceRaised),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = colors.textMuted
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${artist.albumCount} álbuns  •  ${artist.trackCount} músicas",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                LibrarySection.PLAYLISTS -> {
                    item(key = "create_playlist_row", contentType = "action") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surface)
                                .clickable { showCreatePlaylistDialog = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(imageVector = Icons.Rounded.Add, contentDescription = null, tint = colors.accent)
                            Text(
                                text = "Criar nova playlist local",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                        }
                    }

                    if (playlists.isEmpty()) {
                        item(key = "empty_playlists", contentType = "empty") {
                            LibraryEmptyNotice("Você ainda não criou nenhuma playlist local.")
                        }
                    } else {
                        items(
                            items = playlists,
                            key = { "playlist_${it.id}" },
                            contentType = { "playlist_row" }
                        ) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { drilldown = LibraryDrilldown.Playlist(playlist.id) }
                                    .padding(start = 20.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkThumbnail(
                                    model = playlist.coverModel,
                                    contentDescription = playlist.name,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(54.dp)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${playlist.tracks.size} músicas",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                IconButton(onClick = { onDeletePlaylist(playlist) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remover playlist",
                                        tint = colors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }

                LibrarySection.FAVORITES -> {
                    if (favoriteTracks.isEmpty()) {
                        item(key = "empty_favs", contentType = "empty") {
                            LibraryEmptyNotice("Toque no coração em qualquer música para salvar aqui.")
                        }
                    } else if (settings.libraryLayout == LibraryLayout.GRID) {
                        val pairs = favoriteTracks.chunked(2)
                        itemsIndexed(pairs, key = { _, p -> "fav_grid_${p.first().id}" }) { rowIdx, pair ->
                            TrackGridPairRow(
                                pair = pair,
                                baseIndex = rowIdx * 2,
                                fullList = favoriteTracks,
                                currentTrackId = playbackState.currentTrack?.id,
                                onPlayTracks = onPlayTracks,
                                onTrackOptions = onTrackOptions
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = favoriteTracks,
                            key = { _, item -> "fav_${item.id}" },
                            contentType = { _, _ -> "track_row" }
                        ) { index, track ->
                            TrackListRow(
                                track = track,
                                isCurrent = playbackState.currentTrack?.id == track.id,
                                isPlaying = playbackState.isPlaying,
                                onClick = { onPlayTracks(favoriteTracks, index) },
                                onMoreClick = { onTrackOptions(track) }
                            )
                        }
                    }
                }

                LibrarySection.RECENTS -> {
                    if (recentTracks.isEmpty()) {
                        item(key = "empty_recents", contentType = "empty") {
                            LibraryEmptyNotice("As músicas que você ouvir vão aparecer aqui automaticamente.")
                        }
                    } else if (settings.libraryLayout == LibraryLayout.GRID) {
                        val pairs = recentTracks.chunked(2)
                        itemsIndexed(pairs, key = { _, p -> "rec_grid_${p.first().id}" }) { rowIdx, pair ->
                            TrackGridPairRow(
                                pair = pair,
                                baseIndex = rowIdx * 2,
                                fullList = recentTracks,
                                currentTrackId = playbackState.currentTrack?.id,
                                onPlayTracks = onPlayTracks,
                                onTrackOptions = onTrackOptions
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = recentTracks,
                            key = { _, item -> "rec_${item.id}" },
                            contentType = { _, _ -> "track_row" }
                        ) { index, track ->
                            TrackListRow(
                                track = track,
                                isCurrent = playbackState.currentTrack?.id == track.id,
                                isPlaying = playbackState.isPlaying,
                                onClick = { onPlayTracks(recentTracks, index) },
                                onMoreClick = { onTrackOptions(track) }
                            )
                        }
                    }
                }
            }
        }

        // Layered CollectionDetailView so main LazyListState is never destroyed on drilldown!
        val activeDrill = drilldown
        if (activeDrill != null) {
            val title: String
            val subtitle: String
            val coverModel: Any?
            val detailTracks: List<Track>

            when (activeDrill) {
                is LibraryDrilldown.Album -> {
                    val album = albums.find { it.key == activeDrill.key }
                    title = album?.name ?: "Álbum"
                    subtitle = album?.let { "${it.artist}  •  ${it.trackCount} faixas" }.orEmpty()
                    coverModel = album?.artworkModel
                    detailTracks = album?.tracks.orEmpty()
                }
                is LibraryDrilldown.Artist -> {
                    val artist = artists.find { it.key == activeDrill.key }
                    title = artist?.name ?: "Artista"
                    subtitle = artist?.let { "${it.albumCount} álbuns  •  ${it.trackCount} faixas" }.orEmpty()
                    coverModel = artist?.effectiveArtworkModel
                    detailTracks = artist?.tracks.orEmpty()
                }
                is LibraryDrilldown.Playlist -> {
                    val playlist = playlists.find { it.id == activeDrill.id }
                    title = playlist?.name ?: "Playlist"
                    subtitle = "${playlist?.tracks?.size ?: 0} faixas"
                    coverModel = playlist?.coverModel
                    detailTracks = playlist?.tracks.orEmpty()
                }
            }

            CollectionDetailView(
                title = title,
                subtitle = subtitle,
                coverModel = coverModel,
                tracks = detailTracks,
                playbackState = playbackState,
                topInset = topInset,
                bottomInset = bottomInset,
                onBack = { drilldown = null },
                onPlayTracks = onPlayTracks,
                onShuffle = { onShuffleTracks(detailTracks) },
                onTrackOptions = onTrackOptions
            )
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { name ->
                onCreatePlaylist(name)
                showCreatePlaylistDialog = false
            }
        )
    }
}

@Composable
private fun TrackGridPairRow(
    pair: List<Track>,
    baseIndex: Int,
    fullList: List<Track>,
    currentTrackId: String?,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onTrackOptions: (Track) -> Unit
) {
    val colors = LocalLumeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        pair.forEachIndexed { offset, track ->
            val isCurrent = track.id == currentTrackId
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onPlayTracks(fullList, baseIndex + offset) }
            ) {
                ArtworkThumbnail(
                    model = track.effectiveArtworkModel,
                    contentDescription = "Capa de ${track.displayTitle}",
                    shape = RoundedCornerShape(16.dp),
                    iconSize = 36.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                )
                Spacer(modifier = Modifier.height(7.dp))
                Text(
                    text = track.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isCurrent) colors.accent else colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.displayArtist,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun CollectionDetailView(
    title: String,
    subtitle: String,
    coverModel: Any?,
    tracks: List<Track>,
    playbackState: PlaybackState,
    topInset: Dp,
    bottomInset: Dp,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffle: () -> Unit,
    onTrackOptions: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalLumeColors.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(top = topInset + 6.dp, bottom = bottomInset)
    ) {
        item(key = "detail_top", contentType = "detail_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Voltar",
                        tint = colors.textPrimary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArtworkThumbnail(
                        model = coverModel,
                        contentDescription = title,
                        shape = RoundedCornerShape(18.dp),
                        iconSize = 40.dp,
                        modifier = Modifier.size(116.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (tracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { onPlayTracks(tracks, 0) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tocar")
                        }
                        OutlinedButton(
                            onClick = onShuffle,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Aleatório")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        itemsIndexed(
            items = tracks,
            key = { _, item -> "detail_${item.id}" },
            contentType = { _, _ -> "track_row" }
        ) { index, track ->
            TrackListRow(
                track = track,
                isCurrent = playbackState.currentTrack?.id == track.id,
                isPlaying = playbackState.isPlaying,
                onClick = { onPlayTracks(tracks, index) },
                onMoreClick = { onTrackOptions(track) }
            )
        }
    }
}

@Composable
private fun LibraryEmptyNotice(message: String) {
    val colors = LocalLumeColors.current
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 32.dp)
    )
}
