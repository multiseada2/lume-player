package com.joao.lume.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    onOpenLibraryRecents: () -> Unit = {},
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
        // Brand overline + contextual greeting + settings & amber shuffle circle
        item(key = "home_header", contentType = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        LumeBrandGlyph(
                            accent = palette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "LUME PLAYER",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.8.sp,
                            color = palette.accent
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.displaySmall,
                        color = LumePalette.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val subtitle = when {
                        loadState == LibraryLoadState.SCANNING -> "Lendo sua biblioteca local..."
                        tracks.isEmpty() -> "Nenhuma faixa local encontrada"
                        else -> "${tracks.size} músicas prontas para tocar offline"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = LumePalette.TextSecondary
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(LumePalette.SurfaceLow)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Configurações",
                            tint = LumePalette.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (tracks.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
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
                                modifier = Modifier.size(22.dp)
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
                        .padding(horizontal = 20.dp, vertical = 32.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(LumePalette.SurfaceLow)
                        .border(1.dp, LumePalette.Hairline, RoundedCornerShape(20.dp))
                        .padding(20.dp),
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
                        .padding(horizontal = 20.dp, vertical = 28.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(LumePalette.SurfaceLow)
                        .border(1.dp, LumePalette.Hairline, RoundedCornerShape(22.dp))
                        .padding(22.dp),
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

        // Metadata enrichment prompt (flat dark neutral surface)
        if (auditSummary.affectedTrackCount > 0) {
            item(key = "enrichment_prompt", contentType = "banner") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(LumePalette.SurfaceLow)
                        .border(1.dp, LumePalette.Hairline, RoundedCornerShape(18.dp))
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

        // Recent / Recently Added horizontal cover shelf with amber "Ver tudo"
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
                        color = LumePalette.TextPrimary
                    )
                    Text(
                        text = "Ver tudo",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenLibraryRecents)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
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
                                .width(142.dp)
                                .clickable { onPlayTracks(recentOrAdded, index) }
                        ) {
                            ArtworkThumbnail(
                                model = track.effectiveArtworkModel,
                                contentDescription = "Capa de ${track.displayTitle}",
                                shape = RoundedCornerShape(18.dp),
                                iconSize = 36.dp,
                                modifier = Modifier.size(142.dp)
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

        // Favorites shelf (only real saved favorites)
        if (favoriteTracks.isNotEmpty()) {
            item(key = "fav_title", contentType = "section_title") {
                Text(
                    text = "Favoritas do momento",
                    style = MaterialTheme.typography.titleLarge,
                    color = LumePalette.TextPrimary,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp)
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

        // Quick access list of local songs
        item(key = "all_songs_title", contentType = "section_title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Na sua biblioteca",
                    style = MaterialTheme.typography.titleLarge,
                    color = LumePalette.TextPrimary
                )
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Atualizar biblioteca",
                        tint = LumePalette.TextSecondary,
                        modifier = Modifier.size(18.dp)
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

/**
 * Minimal geometric vector of the Lume Player crystal play-triangle + amber waveform mark.
 */
@Composable
fun LumeBrandGlyph(
    accent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val tri = Path().apply {
            moveTo(w * 0.14f, h * 0.10f)
            lineTo(w * 0.90f, h * 0.50f)
            lineTo(w * 0.14f, h * 0.90f)
            close()
        }
        drawPath(
            path = tri,
            color = accent.copy(alpha = 0.22f)
        )
        drawPath(
            path = tri,
            color = accent,
            style = Stroke(width = w * 0.09f)
        )
        // Inner amber waveform bars
        val barHeights = floatArrayOf(0.24f, 0.44f, 0.30f)
        val xs = floatArrayOf(0.32f, 0.46f, 0.60f)
        for (i in barHeights.indices) {
            val bh = h * barHeights[i]
            drawLine(
                color = LumePalette.AccentBright,
                start = Offset(w * xs[i], (h - bh) / 2f),
                end = Offset(w * xs[i], (h + bh) / 2f),
                strokeWidth = w * 0.085f,
                cap = StrokeCap.Round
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
