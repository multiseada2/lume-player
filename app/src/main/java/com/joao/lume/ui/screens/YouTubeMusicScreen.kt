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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joao.lume.data.youtube.YouTubeMusicEnvironmentStatus
import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.Track
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.components.formatDurationMs
import com.joao.lume.ui.glass.FlutedGlassArtworkHero
import com.joao.lume.ui.glass.ObsidianColors
import com.joao.lume.ui.glass.ObsidianMatteCard
import com.joao.lume.ui.glass.ObsidianSpectrumPill
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LumePalette

private val YtmRed = Color(0xFFFF2B45)

/**
 * YouTube Music screen styled with the Fluted Glass + Obsidian Matte aesthetic:
 * - Deep `#070708` backdrop with `#0B0B0D` rounded-[36dp] main container & white/10% border
 * - Top ~42% vertical Fluted Glass cover hero with floating top-right Glassmorphism Artist/HI-RES card
 * - Card 1 (Obsidian Matte #131316): Crisp un-fluted thumbnail + monospace timer + pure white circular Play/Pause
 * - Card 2 (Obsidian Matte #131316): YouTube Music Library + circular `+` button + `#1C1C21` icon list
 * - Bottom capsule pill (`#131316`): `<` | 12 spectrum bars | Track Title | 12 spectrum bars | `>`
 */
@Composable
fun YouTubeMusicScreen(
    status: YouTubeMusicEnvironmentStatus,
    playbackState: PlaybackState,
    currentPositionMs: Long,
    searchResults: List<ExternalMusicItem>,
    savedLinks: List<ExternalMusicItem>,
    localTracks: List<Track>,
    isSearching: Boolean,
    topInset: Dp,
    bottomInset: Dp,
    onOpenYouTubeMusicApp: () -> Unit,
    onSearch: (String) -> Unit,
    onSearchInOfficialApp: (String) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onSaveLink: (url: String, linkedTrackId: String?) -> Unit,
    onRemoveSavedLink: (String) -> Unit,
    onOpenExternalItemOptions: (ExternalMusicItem) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var linkInput by remember { mutableStateOf("") }
    var showLinkDialog by remember { mutableStateOf(false) }
    var selectedTrackToLink by remember { mutableStateOf<Track?>(null) }
    var showTrackPicker by remember { mutableStateOf(false) }

    val activeTrack = playbackState.currentTrack
    val activePalette = LocalDynamicPalette.current
    val heroArtwork: Any? = activeTrack?.effectiveArtworkModel
        ?: savedLinks.firstOrNull()?.artworkUrl
    val heroArtist = activeTrack?.displayArtist ?: savedLinks.firstOrNull()?.artist ?: "YouTube Music"
    val heroAlbum = activeTrack?.displayAlbum ?: if (status.isAppInstalled) "App oficial conectado" else "Plataforma Web"
    val heroTitle = activeTrack?.displayTitle ?: savedLinks.firstOrNull()?.title ?: "YouTube Music"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianColors.DeepBackdrop)
            .padding(top = topInset + 6.dp, start = 8.dp, end = 8.dp, bottom = bottomInset)
    ) {
        // Main Obsidian container rounded-[36dp] with subtle white/10% border
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(36.dp))
                .background(ObsidianColors.ContainerSurface)
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(36.dp)),
            contentPadding = PaddingValues(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Fluted Glass Artwork Hero (~42% mobile viewport height)
            item {
                FlutedGlassArtworkHero(
                    artworkModel = heroArtwork,
                    artistName = heroArtist,
                    albumName = heroAlbum,
                    badgeLabel = if (activeTrack != null) "HI-RES" else "YT MUSIC",
                    accentTint = activePalette.ambientPrimary,
                    modifier = Modifier.height(270.dp),
                    topOverlay = {
                        // Subtle status pill at top-left
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 16.dp, top = 20.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                .clickable(onClick = onOpenYouTubeMusicApp)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.PlayCircle,
                                contentDescription = null,
                                tint = YtmRed,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (status.isAppInstalled) "Abrir YT Music" else "Web YT Music",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                        }
                    }
                )
            }

            // 2. Card 1 — Now Playing (Obsidian Matte #131316 + crisp thumbnail + white circular Play/Pause)
            item {
                ObsidianMatteCard(
                    ambientGlowColor = activePalette.accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .clickable {
                            if (activeTrack != null) onOpenNowPlaying() else onOpenYouTubeMusicApp()
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Crisp un-fluted thumbnail (w-16 h-12 rounded-xl)
                        ArtworkThumbnail(
                            model = heroArtwork,
                            contentDescription = heroTitle,
                            shape = RoundedCornerShape(12.dp),
                            decodeSizePx = 192,
                            modifier = Modifier.size(width = 64.dp, height = 48.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = heroTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = ObsidianColors.TextHigh,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            val timeCode = if (activeTrack != null) {
                                "${formatDurationMs(currentPositionMs)} / ${formatDurationMs(playbackState.durationMs)}"
                            } else {
                                "YT-MUSIC • ${savedLinks.size} LINKS"
                            }
                            Text(
                                text = timeCode,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = ObsidianColors.TextMuted,
                                maxLines = 1
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        // Pure white high-contrast circular Play/Pause button
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable {
                                    if (activeTrack != null) onTogglePlayPause() else onOpenYouTubeMusicApp()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playbackState.isPlaying) "Pausar" else "Reproduzir",
                                tint = Color.Black,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            // 3. Card 2 — YouTube Music Library & Authenticated Platform (#131316)
            item {
                ObsidianMatteCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Minimalist header + circular `+` & search buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "YouTube Music Library",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ObsidianColors.TextHigh
                                )
                                Text(
                                    text = if (status.isDataApiConfigured) {
                                        "API Oficial v3 ativa • Intents & App Links"
                                    } else {
                                        "Integração oficial via App Links & oEmbed"
                                    },
                                    fontSize = 12.sp,
                                    color = ObsidianColors.TextMuted
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .clickable { showSearchBar = !showSearchBar },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = "Pesquisar",
                                        tint = ObsidianColors.TextHigh,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .clickable { showLinkDialog = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = "Adicionar link ou playlist",
                                        tint = ObsidianColors.TextHigh,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        if (showSearchBar) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Buscar música ou artista...") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        if (status.isDataApiConfigured) {
                                            onSearch(searchQuery)
                                        } else {
                                            onSearchInOfficialApp(searchQuery)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.height(52.dp)
                                ) {
                                    Icon(Icons.Rounded.Search, contentDescription = "Buscar")
                                }
                            }
                        }

                        if (isSearching) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                            }
                        }

                        // Search results inline when API key is configured
                        searchResults.forEach { item ->
                            ObsidianPlatformRow(
                                item = item,
                                onClick = { onOpenExternalUrl(item.externalUrl) },
                                onMoreClick = { onOpenExternalItemOptions(item) },
                                trailingAction = {
                                    IconButton(onClick = { onSaveLink(item.externalUrl, null) }) {
                                        Icon(Icons.Rounded.AddLink, contentDescription = "Salvar", tint = ObsidianColors.TextHigh)
                                    }
                                }
                            )
                        }

                        // Saved links & playlists
                        if (savedLinks.isEmpty() && searchResults.isEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(ObsidianColors.IconCircle.copy(alpha = 0.55f))
                                    .clickable { showLinkDialog = true }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(ObsidianColors.IconCircle),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = YtmRed, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Adicionar música ou playlist", color = ObsidianColors.TextHigh, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Toque em + para salvar links do YouTube Music ou associar faixas locais",
                                        fontSize = 12.sp,
                                        color = ObsidianColors.TextMuted
                                    )
                                }
                            }
                        } else {
                            savedLinks.forEach { item ->
                                ObsidianPlatformRow(
                                    item = item,
                                    onClick = { onOpenExternalUrl(item.externalUrl) },
                                    onMoreClick = { onOpenExternalItemOptions(item) },
                                    trailingAction = {
                                        IconButton(onClick = { onRemoveSavedLink(item.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remover", tint = ObsidianColors.TextMuted)
                                        }
                                    }
                                )
                            }
                        }

                        Text(
                            text = "Conformidade oficial: a reprodução de faixas do YouTube Music abre no aplicativo ou site oficial sem extração de áudio ou contorno de anúncios.",
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = ObsidianColors.TextMuted
                        )
                    }
                }
            }

            // 4. Bottom Capsule Pill with `<` | 12 spectrum bars | Title | 12 spectrum bars | `>`
            item {
                ObsidianSpectrumPill(
                    trackTitle = heroTitle,
                    isPlaying = playbackState.isPlaying,
                    onPrevious = onSkipPrevious,
                    onNext = onSkipNext,
                    onClickTitle = {
                        if (activeTrack != null) onOpenNowPlaying() else onOpenYouTubeMusicApp()
                    },
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
            }
        }
    }

    if (showLinkDialog) {
        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text("Salvar link do YouTube Music") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = linkInput,
                        onValueChange = { linkInput = it },
                        label = { Text("URL (music.youtube.com/...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (localTracks.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { showTrackPicker = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = selectedTrackToLink?.let { "Vinculado: ${it.displayTitle}" }
                                    ?: "Associar a uma música local (opcional)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (linkInput.isNotBlank()) {
                            onSaveLink(linkInput, selectedTrackToLink?.id)
                            linkInput = ""
                            selectedTrackToLink = null
                            showLinkDialog = false
                        }
                    }
                ) { Text("Salvar") }
            },
            dismissButton = {
                TextButton(onClick = { showLinkDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showTrackPicker) {
        AlertDialog(
            onDismissRequest = { showTrackPicker = false },
            title = { Text("Escolher música local") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(localTracks.take(100), key = { it.id }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedTrackToLink = track
                                    showTrackPicker = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.displayTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    track.displayArtist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (selectedTrackToLink?.id == track.id) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = LumePalette.Positive)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTrackPicker = false }) { Text("Fechar") }
            }
        )
    }
}

@Composable
private fun ObsidianPlatformRow(
    item: ExternalMusicItem,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    trailingAction: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(ObsidianColors.IconCircle),
            contentAlignment = Alignment.Center
        ) {
            if (!item.artworkUrl.isNullOrBlank()) {
                ArtworkThumbnail(
                    model = item.artworkUrl,
                    contentDescription = item.title,
                    shape = CircleShape,
                    decodeSizePx = 128,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = YtmRed, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = ObsidianColors.TextHigh,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(item.artist)
                    append(" • YouTube Music")
                    if (item.isPlaylist) append(" • Playlist")
                    if (!item.linkedLocalTrackId.isNullOrBlank()) append(" • Local")
                },
                fontSize = 12.sp,
                color = ObsidianColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailingAction()
        IconButton(onClick = onMoreClick, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Mais opções", tint = ObsidianColors.TextMuted, modifier = Modifier.size(18.dp))
        }
    }
}
