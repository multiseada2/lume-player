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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joao.lume.data.enrichment.LibraryAuditSummary
import com.joao.lume.data.repository.LibraryLoadState
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.Track
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.components.TrackListRow
import com.joao.lume.ui.components.TrackRowSkeleton
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LumePalette
import java.util.Calendar

@Composable
fun HomeScreen(
    tracks: List<Track>,
    recentTracks: List<Track>,
    favoriteTracks: List<Track>,
    playbackState: PlaybackState,
    loadState: LibraryLoadState,
    errorMessage: String?,
    auditSummary: LibraryAuditSummary,
    topInset: Dp,
    bottomInset: Dp,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffleAll: () -> Unit,
    onTrackOptions: (Track) -> Unit,
    onOpenEnrichment: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalDynamicPalette.current
    val greeting = remember { timeOfDayGreeting() }
    val recentOrAdded = remember(recentTracks, tracks) {
        if (recentTracks.isNotEmpty()) {
            recentTracks.take(12)
        } else {
            tracks.sortedByDescending { it.dateAddedSec }.take(12)
        }
    }
    val recentShelfTitle = if (recentTracks.isNotEmpty()) "Ouvidas recentemente" else "Adicionadas recentemente"

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LumePalette.PureBlack),
        contentPadding = PaddingValues(top = topInset + 12.dp, bottom = bottomInset)
    ) {
        item(key = "home_header", contentType = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.displaySmall,
                        color = LumePalette.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val subtitle = when {
                        loadState == LibraryLoadState.SCANNING -> "Lendo sua biblioteca local..."
                        tracks.isEmpty() -> "Nenhuma faixa local encontrada"
                        else -> "${tracks.size} músicas prontas para tocar offline"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LumePalette.TextSecondary
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Rounded.Settings,
                            contentDescription = "Configurações",
                            tint = LumePalette.TextPrimary
                        )
                    }
                    if (tracks.isNotEmpty()) {
                        IconButton(onClick = onRefresh) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Atualizar biblioteca",
                                tint = LumePalette.TextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                                .clickable(
                                    onClickLabel = "Tocar tudo em ordem aleatória",
                                    onClick = onShuffleAll
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Tocar aleatório",
                                tint = palette.onAccent,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
        }

        if (loadState == LibraryLoadState.SCANNING) {
            items(count = 7, key = { "home_skel_$it" }, contentType = { "skeleton" }) {
                TrackRowSkeleton()
            }
            return@LazyColumn
        }

        if (loadState == LibraryLoadState.ERROR) {
            item(key = "home_error", contentType = "state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Não foi possível ler as músicas",
                        style = MaterialTheme.typography.titleLarge,
                        color = LumePalette.TextPrimary
                    )
                    Text(
                        text = errorMessage ?: "Tente atualizar a biblioteca novamente.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LumePalette.TextSecondary
                    )
                    OutlinedButton(onClick = onRefresh) {
                        Text("Tentar novamente")
                    }
                }
            }
            return@LazyColumn
        }

        if (tracks.isEmpty()) {
            item(key = "home_empty", contentType = "state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Nenhuma música encontrada neste aparelho",
                        style = MaterialTheme.typography.headlineSmall,
                        color = LumePalette.TextPrimary
                    )
                    Text(
                        text = "Adicione arquivos MP3, FLAC, M4A ou OGG na pasta Music do celular e toque em atualizar. O Lume nunca exibe faixas fictícias no lugar da sua biblioteca real.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LumePalette.TextSecondary
                    )
                    Button(
                        onClick = onRefresh,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent
                        )
                    ) {
                        Text("Atualizar biblioteca")
                    }
                }
            }
            return@LazyColumn
        }

        // Metadata enrichment prompt (flat dark neutral surface — NO glass on content!)
        if (auditSummary.affectedTrackCount > 0) {
            item(key = "enrichment_prompt", contentType = "banner") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(LumePalette.SurfaceLow)
                        .clickable(onClick = onOpenEnrichment)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Completar minha biblioteca",
                            style = MaterialTheme.typography.titleSmall,
                            color = LumePalette.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${auditSummary.affectedTrackCount} faixas sem capa em alta ou dados completos",
                            style = MaterialTheme.typography.bodySmall,
                            color = LumePalette.TextSecondary
                        )
                    }
                }
            }
        }

        // Recent / Recently Added horizontal cover shelf
        if (recentOrAdded.isNotEmpty()) {
            item(key = "recent_title", contentType = "section_title") {
                Text(
                    text = recentShelfTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = LumePalette.TextPrimary,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp)
                )
            }
            item(key = "recent_row", contentType = "horizontal_shelf") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(
                        items = recentOrAdded,
                        key = { _, item -> "recent_${item.id}" },
                        contentType = { _, _ -> "cover_tile" }
                    ) { index, track ->
                        Column(
                            modifier = Modifier
                                .width(138.dp)
                                .clickable { onPlayTracks(recentOrAdded, index) }
                        ) {
                            ArtworkThumbnail(
                                model = track.effectiveArtworkModel,
                                contentDescription = "Capa de ${track.displayTitle}",
                                shape = RoundedCornerShape(16.dp),
                                iconSize = 36.dp,
                                modifier = Modifier.size(138.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = track.displayTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = LumePalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.displayArtist,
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

        // Favorites shelf (only if user has saved real favorites)
        if (favoriteTracks.isNotEmpty()) {
            item(key = "fav_title", contentType = "section_title") {
                Text(
                    text = "Suas favoritas",
                    style = MaterialTheme.typography.titleLarge,
                    color = LumePalette.TextPrimary,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp)
                )
            }
            itemsIndexed(
                items = favoriteTracks.take(5),
                key = { _, item -> "home_fav_${item.id}" },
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

        // Quick access list of local songs
        item(key = "all_songs_title", contentType = "section_title") {
            Text(
                text = "Na sua biblioteca",
                style = MaterialTheme.typography.titleLarge,
                color = LumePalette.TextPrimary,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp)
            )
        }

        itemsIndexed(
            items = tracks.take(25),
            key = { _, item -> "home_track_${item.id}" },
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

private fun timeOfDayGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> "Bom dia"
        hour < 18 -> "Boa tarde"
        else -> "Boa noite"
    }
}
