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
import com.joao.lume.ui.components.LumeSpectrum
import com.joao.lume.ui.components.LumeWordmark
import com.joao.lume.ui.components.TrackListRow
import com.joao.lume.ui.components.TrackRowSkeleton
import com.joao.lume.ui.theme.LocalLumeColors
import com.joao.lume.ui.theme.LocalLumeSettings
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
    onOpenLibraryRecents: () -> Unit = {},
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalLumeColors.current
    val settings = LocalLumeSettings.current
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
            .background(colors.background),
        contentPadding = PaddingValues(top = topInset + 12.dp, bottom = bottomInset)
    ) {
        // Editorial brand header: compact LUME wordmark + greeting + settings & amber shuffle
        item(key = "home_header", contentType = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    LumeWordmark(showPlayerLabel = true, iconSize = 17.dp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val subtitle = when {
                        loadState == LibraryLoadState.SCANNING -> "Lendo sua biblioteca local..."
                        tracks.isEmpty() -> "Nenhuma faixa local encontrada"
                        else -> "${tracks.size} músicas no aparelho"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(colors.surface)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Configurações",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    if (tracks.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                                .clickable(
                                    onClickLabel = "Tocar tudo em ordem aleatória",
                                    onClick = onShuffleAll
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Tocar aleatório",
                                tint = colors.onAccent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }

        // Subtle atmospheric Global Spectrum band (controlled by Settings)
        if (settings.isSpectrumActive && settings.spectrumShowInHome && playbackState.currentTrack != null) {
            item(key = "home_spectrum", contentType = "spectrum") {
                LumeSpectrum(
                    isPlaying = playbackState.isPlaying,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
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
                        .padding(horizontal = 20.dp, vertical = 28.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.divider, RoundedCornerShape(20.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Não foi possível ler as músicas",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = errorMessage ?: "Tente atualizar a biblioteca novamente.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    OutlinedButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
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
                        .padding(horizontal = 20.dp, vertical = 24.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.divider, RoundedCornerShape(20.dp))
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Nenhuma música encontrada neste aparelho",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Adicione arquivos MP3, FLAC, M4A ou OGG na pasta Music do celular e toque em atualizar. O Lume exibe apenas sua biblioteca real.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Button(
                        onClick = onRefresh,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        )
                    ) {
                        Text("Atualizar biblioteca")
                    }
                }
            }
            return@LazyColumn
        }

        if (auditSummary.affectedTrackCount > 0) {
            item(key = "enrichment_prompt", contentType = "banner") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.divider, RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenEnrichment)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Completar capas e metadados",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${auditSummary.affectedTrackCount} faixas com dados incompletos",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        if (recentOrAdded.isNotEmpty()) {
            item(key = "recent_title", contentType = "section_title") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = recentShelfTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Ver tudo",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenLibraryRecents)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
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
                                .width(140.dp)
                                .clickable { onPlayTracks(recentOrAdded, index) }
                        ) {
                            ArtworkThumbnail(
                                model = track.effectiveArtworkModel,
                                contentDescription = "Capa de ${track.displayTitle}",
                                shape = RoundedCornerShape(16.dp),
                                iconSize = 36.dp,
                                modifier = Modifier.size(140.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = track.displayTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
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
                }
            }
        }

        if (favoriteTracks.isNotEmpty()) {
            item(key = "fav_title", contentType = "section_title") {
                Text(
                    text = "Favoritas do momento",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 6.dp)
                )
            }
            itemsIndexed(
                items = favoriteTracks.take(6),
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

        item(key = "all_songs_title", contentType = "section_title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Na sua biblioteca",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Atualizar biblioteca",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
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
