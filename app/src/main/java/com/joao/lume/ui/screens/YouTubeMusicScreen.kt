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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joao.lume.data.youtube.YouTubeMusicEnvironmentStatus
import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.Track
import com.joao.lume.domain.provider.ExternalPlaylistPage
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.components.formatDurationMs
import com.joao.lume.ui.glass.FlutedGlassArtworkHero
import com.joao.lume.ui.glass.ObsidianColors
import com.joao.lume.ui.glass.ObsidianMatteCard
import com.joao.lume.ui.glass.ObsidianSpectrumPill
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LumePalette
import kotlinx.coroutines.flow.StateFlow

private val YtmRed = Color(0xFFFF2B45)

/**
 * YouTube Music screen (Lume 3.0 Fluted Glass + Obsidian Matte):
 * - Full-bleed fluted glass hero with top-left "LUME PLAYER" + red YouTube Music indicator
 *   and top-right glassmorphism card with HI-RES pill
 * - Card 1 (Obsidian Matte #131316): crisp thumbnail + title/artist + isolated monospace timer + `|<`, white circle Play/Pause, `>|`
 * - Card 2 (Obsidian Matte #131316): YouTube Music Library with `+` button, search, saved links/playlists and `>` chevrons
 * - Playlist Sheet: resolves real tracks via YouTube Data API v3 with pagination and honest external playback delegation
 * - Bottom capsule pill with `<` | 12 spectrum bars | UPPERCASE TITLE | 12 spectrum bars | `>`
 */
@Composable
fun YouTubeMusicScreen(
    status: YouTubeMusicEnvironmentStatus,
    playbackState: PlaybackState,
    positionMsFlow: StateFlow<Long>,
    searchResults: List<ExternalMusicItem>,
    savedLinks: List<ExternalMusicItem>,
    localTracks: List<Track>,
    isSearching: Boolean,
    activePlaylist: ExternalPlaylistPage?,
    isLoadingPlaylist: Boolean,
    topInset: Dp,
    bottomInset: Dp,
    onOpenYouTubeMusicApp: () -> Unit,
    onSearch: (String) -> Unit,
    onSearchInOfficialApp: (String) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onSaveLink: (url: String, linkedTrackId: String?) -> Unit,
    onRemoveSavedLink: (String) -> Unit,
    onOpenPlaylist: (ExternalMusicItem) -> Unit,
    onLoadMorePlaylist: () -> Unit,
    onClosePlaylist: () -> Unit,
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
    val heroArtist = activeTrack?.displayArtist ?: "LUME PLAYER"
    val heroAlbum = activeTrack?.displayAlbum ?: "YOUTUBE MUSIC"
    val heroTitle = activeTrack?.displayTitle ?: savedLinks.firstOrNull()?.title ?: "YouTube Music"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianColors.DeepBackdrop)
            .padding(top = topInset + 4.dp, start = 6.dp, end = 6.dp, bottom = bottomInset)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(36.dp))
                .background(ObsidianColors.ContainerSurface)
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(36.dp)),
            contentPadding = PaddingValues(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Full-bleed Fluted Glass Hero
            item(key = "ytm_hero") {
                FlutedGlassArtworkHero(
                    artworkModel = heroArtwork,
                    artistName = heroArtist,
                    albumName = heroAlbum,
                    badgeLabel = if (activeTrack != null) "HI-RES" else "YT MUSIC",
                    accentTint = activePalette.ambientPrimary,
                    modifier = Modifier.height(276.dp),
                    topOverlay = {
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 18.dp, top = 20.dp)
                                .clickable(onClick = onOpenYouTubeMusicApp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "LUME PLAYER",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.6.sp,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.48f))
                                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(YtmRed)
                                )
                                Text(
                                    text = "YouTube Music",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
                                )
                            }
                        }
                    }
                )
            }

            // 2. Card 1 — Now Playing (Obsidian Matte #131316 + crisp thumbnail + timer + |<, white circle, >|)
            item(key = "ytm_now_playing_card") {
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
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkThumbnail(
                            model = heroArtwork,
                            contentDescription = heroTitle,
                            shape = RoundedCornerShape(12.dp),
                            decodeSizePx = 192,
                            modifier = Modifier.size(width = 62.dp, height = 48.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = heroTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ObsidianColors.TextHigh,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activeTrack != null) {
                                Text(
                                    text = activeTrack.displayArtist,
                                    fontSize = 11.sp,
                                    color = ObsidianColors.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            IsolatedYtmTimerText(
                                hasActiveTrack = activeTrack != null,
                                positionMsFlow = positionMsFlow,
                                durationMs = playbackState.durationMs,
                                savedLinksCount = savedLinks.size
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = onSkipPrevious,
                                enabled = activeTrack != null,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "Faixa anterior",
                                    tint = if (activeTrack != null) ObsidianColors.TextHigh else ObsidianColors.TextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(44.dp)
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
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            IconButton(
                                onClick = onSkipNext,
                                enabled = activeTrack != null,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Próxima faixa",
                                    tint = if (activeTrack != null) ObsidianColors.TextHigh else ObsidianColors.TextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Card 2 — YouTube Music Library (#131316)
            item(key = "ytm_library_card") {
                ObsidianMatteCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                                        "API v3 ativa • Reprodução externa no app oficial"
                                    } else {
                                        "App Links & oEmbed • Reprodução externa"
                                    },
                                    fontSize = 11.sp,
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
                                        contentDescription = "Pesquisar no YouTube Music",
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

                        if (isSearching || isLoadingPlaylist) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = LumePalette.DefaultAccent, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                            }
                        }

                        searchResults.forEach { item ->
                            ObsidianPlatformRow(
                                item = item,
                                onClick = { onOpenExternalUrl(item.externalUrl) },
                                onMoreClick = { onOpenExternalItemOptions(item) },
                                trailingAction = {
                                    IconButton(onClick = { onSaveLink(item.externalUrl, null) }, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Rounded.AddLink, contentDescription = "Salvar", tint = ObsidianColors.TextHigh, modifier = Modifier.size(18.dp))
                                    }
                                }
                            )
                        }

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
                                        "Toque em + para salvar links do YouTube Music ou listar faixas de playlists via API oficial",
                                        fontSize = 12.sp,
                                        color = ObsidianColors.TextMuted
                                    )
                                }
                            }
                        } else {
                            savedLinks.forEach { item ->
                                ObsidianPlatformRow(
                                    item = item,
                                    onClick = {
                                        if (item.isPlaylist) {
                                            onOpenPlaylist(item)
                                        } else {
                                            onOpenExternalUrl(item.externalUrl)
                                        }
                                    },
                                    onMoreClick = { onOpenExternalItemOptions(item) },
                                    trailingAction = {
                                        IconButton(onClick = { onRemoveSavedLink(item.id) }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remover", tint = ObsidianColors.TextMuted, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                )
                            }
                        }

                        Text(
                            text = "Reprodução externa: a YouTube Data API v3 entrega apenas metadados e faixas de playlists. Ao tocar numa faixa do YouTube Music, o Lume abre o aplicativo ou site oficial sem extração de áudio.",
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = ObsidianColors.TextMuted
                        )
                    }
                }
            }

            // 4. Bottom Capsule Pill with `<` | 12 spectrum bars | UPPERCASE TITLE | 12 spectrum bars | `>`
            item(key = "ytm_spectrum_pill") {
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

    // Resolved YouTube Music Playlist Bottom Sheet
    if (activePlaylist != null) {
        YouTubePlaylistSheet(
            playlist = activePlaylist,
            isLoadingMore = isLoadingPlaylist,
            onDismiss = onClosePlaylist,
            onOpenTrackExternal = onOpenExternalUrl,
            onOpenPlaylistExternal = { onOpenExternalUrl(activePlaylist.externalUrl) },
            onLoadMore = onLoadMorePlaylist
        )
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
                        label = { Text("URL de vídeo ou playlist") },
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
private fun IsolatedYtmTimerText(
    hasActiveTrack: Boolean,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    savedLinksCount: Int
) {
    val currentPos by positionMsFlow.collectAsStateWithLifecycle()
    val timeCode = if (hasActiveTrack) {
        "${formatDurationMs(currentPos)} / ${formatDurationMs(durationMs)}"
    } else {
        "YT-MUSIC • $savedLinksCount LINKS"
    }
    Text(
        text = timeCode,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
        color = ObsidianColors.TextMuted,
        maxLines = 1
    )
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
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianColors.IconCircle),
            contentAlignment = Alignment.Center
        ) {
            if (!item.artworkUrl.isNullOrBlank()) {
                ArtworkThumbnail(
                    model = item.artworkUrl,
                    contentDescription = item.title,
                    shape = RoundedCornerShape(12.dp),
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
                    if (item.isPlaylist) append(" • Playlist (ver faixas)")
                    else append(" • Abre no YouTube Music")
                    if (!item.linkedLocalTrackId.isNullOrBlank()) append(" • Local")
                },
                fontSize = 11.sp,
                color = ObsidianColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailingAction()
        IconButton(onClick = onMoreClick, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Mais opções", tint = ObsidianColors.TextMuted, modifier = Modifier.size(18.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = ObsidianColors.TextMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun YouTubePlaylistSheet(
    playlist: ExternalPlaylistPage,
    isLoadingMore: Boolean,
    onDismiss: () -> Unit,
    onOpenTrackExternal: (String) -> Unit,
    onOpenPlaylistExternal: () -> Unit,
    onLoadMore: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LumePalette.SurfaceLow,
        contentColor = LumePalette.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = LumePalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("${playlist.items.size} de ${playlist.totalResults} faixas carregadas")
                            if (playlist.unavailableCount > 0) {
                                append(" • ${playlist.unavailableCount} indisponíveis/privadas")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = LumePalette.TextSecondary
                    )
                }
                OutlinedButton(onClick = onOpenPlaylistExternal) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Abrir no app")
                }
            }

            Text(
                text = "Reprodução externa: toque em qualquer faixa para abrir no app oficial do YouTube Music.",
                style = MaterialTheme.typography.bodySmall,
                color = LumePalette.DefaultAccent
            )

            HorizontalDivider(color = LumePalette.Hairline)

            if (playlist.errorMessage != null && playlist.items.isEmpty()) {
                Text(
                    text = playlist.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LumePalette.TextSecondary,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(playlist.items, key = { it.id }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenTrackExternal(track.externalUrl) }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkThumbnail(
                                model = track.artworkUrl,
                                contentDescription = track.title,
                                shape = RoundedCornerShape(10.dp),
                                decodeSizePx = 128,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LumePalette.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LumePalette.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Abrir no YouTube Music",
                                tint = LumePalette.TextTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (playlist.hasMore) {
                        item(key = "load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isLoadingMore) {
                                    CircularProgressIndicator(color = LumePalette.DefaultAccent, modifier = Modifier.size(24.dp))
                                } else {
                                    OutlinedButton(onClick = onLoadMore) {
                                        Text("Carregar mais faixas")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
