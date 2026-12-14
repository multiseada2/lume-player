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
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joao.lume.data.youtube.YouTubeMusicEnvironmentStatus
import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.Track
import com.joao.lume.domain.provider.ExternalPlaylistPage
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.components.LumeSpectrum
import com.joao.lume.ui.glass.FlutedGlassArtworkHero
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LocalLumeColors
import com.joao.lume.ui.theme.LocalLumeSettings

private val YtmDotRed = Color(0xFFFF3B4E)

/**
 * YouTube Music screen — Lume V3.1 unified shell (`design.md`):
 * - Uses the same AMOLED / Warm-Paper shell as the entire Lume app (zero duplicate mini-player or
 *   duplicate bottom spectrum bar stacked above the real global chrome).
 * - Compact Fluted Glass artwork hero showing real service status + Search & Add Link actions.
 * - Global configurable [LumeSpectrum] when enabled by the user.
 * - Real YouTube Data API v3 playlist track viewer with pagination and honest external delegation.
 */
@Composable
fun YouTubeMusicScreen(
    status: YouTubeMusicEnvironmentStatus,
    playbackState: PlaybackState,
    searchResults: List<ExternalMusicItem>,
    savedLinks: List<ExternalMusicItem>,
    localTracks: List<Track>,
    isSearching: Boolean,
    activePlaylist: ExternalPlaylistPage?,
    isLoadingPlaylist: Boolean,
    topInset: Dp,
    bottomInset: Dp,
    onOpenYouTubeMusicApp: () -> Unit,
    onOpenServicesSettings: () -> Unit,
    onSearch: (String) -> Unit,
    onSearchInOfficialApp: (String) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onSaveLink: (url: String, linkedTrackId: String?) -> Unit,
    onRemoveSavedLink: (String) -> Unit,
    onOpenPlaylist: (ExternalMusicItem) -> Unit,
    onLoadMorePlaylist: () -> Unit,
    onClosePlaylist: () -> Unit,
    onOpenExternalItemOptions: (ExternalMusicItem) -> Unit
) {
    val colors = LocalLumeColors.current
    val settings = LocalLumeSettings.current
    val activePalette = LocalDynamicPalette.current

    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var linkInput by remember { mutableStateOf("") }
    var showLinkDialog by remember { mutableStateOf(false) }
    var selectedTrackToLink by remember { mutableStateOf<Track?>(null) }
    var showTrackPicker by remember { mutableStateOf(false) }

    val activeTrack = playbackState.currentTrack
    val heroArtwork: Any? = savedLinks.firstOrNull()?.artworkUrl ?: activeTrack?.effectiveArtworkModel
    val heroArtist = savedLinks.firstOrNull()?.artist ?: activeTrack?.displayArtist ?: "YouTube Music"
    val heroAlbum = if (status.isDataApiConfigured) "API v3 conectada" else "App Links & oEmbed"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(top = topInset + 10.dp, bottom = bottomInset),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Editorial header consistent with Home / Library / Spotify
        item(key = "ytm_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(YtmDotRed)
                        )
                        Text(
                            text = if (status.isDataApiConfigured) "CATÁLOGO API V3 • REPRODUÇÃO EXTERNA" else "APP LINKS • REPRODUÇÃO EXTERNA",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp,
                            color = colors.textSecondary
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "YouTube Music",
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.textPrimary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = { showSearchBar = !showSearchBar },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.surface)
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = "Buscar no YouTube Music",
                            tint = if (showSearchBar) colors.accent else colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { showLinkDialog = true },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.accent)
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Adicionar link ou playlist",
                            tint = colors.onAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Global Spectrum band when enabled for YouTube Music
        if (settings.isSpectrumActive && settings.spectrumShowInYouTubeMusic && activeTrack != null) {
            item(key = "ytm_spectrum") {
                LumeSpectrum(
                    isPlaying = playbackState.isPlaying,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
                )
            }
        }

        // Compact Fluted Glass Visual Banner (signature material, zero redundant controls)
        item(key = "ytm_fluted_banner") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, colors.divider, RoundedCornerShape(24.dp))
                    .clickable(onClick = onOpenYouTubeMusicApp)
            ) {
                FlutedGlassArtworkHero(
                    artworkModel = heroArtwork,
                    artistName = heroArtist,
                    albumName = heroAlbum,
                    badgeLabel = if (status.isAppInstalled) "APP OFICIAL" else "WEB",
                    accentTint = activePalette.ambientPrimary,
                    modifier = Modifier.height(176.dp),
                    topOverlay = {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 16.dp, bottom = 14.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (status.isAppInstalled) "Abrir YouTube Music" else "Abrir no navegador",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                        }
                    }
                )
            }
        }

        // Inline API status shortcut if Data API v3 isn't configured yet
        if (!status.isDataApiConfigured) {
            item(key = "ytm_api_setup_hint") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.divider, RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenServicesSettings)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Configurar YouTube Data API v3",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Necessária para listar faixas de playlists e buscar no Lume. Reprodução abre no app oficial.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textMuted
                    )
                }
            }
        }

        // Expandable search bar
        if (showSearchBar) {
            item(key = "ytm_search_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Buscar música ou artista...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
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
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Buscar")
                    }
                }
            }
        }

        if (isSearching || isLoadingPlaylist) {
            item(key = "ytm_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
        }

        if (searchResults.isNotEmpty()) {
            item(key = "ytm_search_title") {
                Text(
                    text = "Resultados da busca (${searchResults.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
            items(searchResults, key = { "ytm_res_${it.id}" }) { item ->
                YtmLibraryRow(
                    item = item,
                    onClick = { onOpenExternalUrl(item.externalUrl) },
                    onMoreClick = { onOpenExternalItemOptions(item) },
                    trailingAction = {
                        IconButton(onClick = { onSaveLink(item.externalUrl, null) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Rounded.AddLink, contentDescription = "Salvar link", tint = colors.accent, modifier = Modifier.size(20.dp))
                        }
                    }
                )
            }
        }

        item(key = "ytm_saved_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Playlists e links salvos",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Text(
                    text = "${savedLinks.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textMuted
                )
            }
        }

        if (savedLinks.isEmpty()) {
            item(key = "ytm_empty_saved") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.divider, RoundedCornerShape(18.dp))
                        .clickable { showLinkDialog = true }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceRaised),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = YtmDotRed, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Salvar música ou playlist", color = colors.textPrimary, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Toque em + para adicionar URLs do YouTube Music e navegar nas faixas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        } else {
            items(savedLinks, key = { "ytm_saved_${it.id}" }) { item ->
                YtmLibraryRow(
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
                        IconButton(onClick = { onRemoveSavedLink(item.id) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remover", tint = colors.textMuted, modifier = Modifier.size(19.dp))
                        }
                    }
                )
            }
        }
    }

    // Resolved YouTube Music Playlist Bottom Sheet
    if (activePlaylist != null) {
        YouTubePlaylistSheet(
            playlist = activePlaylist,
            isLoadingMore = isLoadingPlaylist,
            isApiConfigured = status.isDataApiConfigured,
            onDismiss = onClosePlaylist,
            onOpenTrackExternal = onOpenExternalUrl,
            onOpenPlaylistExternal = { onOpenExternalUrl(activePlaylist.externalUrl) },
            onConfigureApiKey = {
                onClosePlaylist()
                onOpenServicesSettings()
            },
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
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.success)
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
private fun YtmLibraryRow(
    item: ExternalMusicItem,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    trailingAction: @Composable () -> Unit
) {
    val colors = LocalLumeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkThumbnail(
            model = item.artworkUrl,
            contentDescription = item.title,
            shape = RoundedCornerShape(12.dp),
            decodeSizePx = 160,
            iconSize = 20.dp,
            modifier = Modifier.size(50.dp)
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
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    append(item.artist)
                    if (item.isPlaylist) append(" • Playlist")
                    else append(" • Abre no app oficial")
                    if (!item.linkedLocalTrackId.isNullOrBlank()) append(" • Local")
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailingAction()
        IconButton(onClick = onMoreClick, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Mais opções", tint = colors.textMuted, modifier = Modifier.size(19.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun YouTubePlaylistSheet(
    playlist: ExternalPlaylistPage,
    isLoadingMore: Boolean,
    isApiConfigured: Boolean,
    onDismiss: () -> Unit,
    onOpenTrackExternal: (String) -> Unit,
    onOpenPlaylistExternal: () -> Unit,
    onConfigureApiKey: () -> Unit,
    onLoadMore: () -> Unit
) {
    val colors = LocalLumeColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        contentColor = colors.textPrimary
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
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("${playlist.items.size} de ${playlist.totalResults} faixas")
                            if (playlist.unavailableCount > 0) {
                                append(" • ${playlist.unavailableCount} indisponíveis")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                OutlinedButton(onClick = onOpenPlaylistExternal) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Abrir no app")
                }
            }

            Text(
                text = "Reprodução externa: ao tocar numa faixa, o Lume delega ao aplicativo oficial do YouTube Music.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.accent
            )

            HorizontalDivider(color = colors.divider)

            if (playlist.errorMessage != null && playlist.items.isEmpty()) {
                Column(
                    modifier = Modifier.padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = playlist.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    if (!isApiConfigured) {
                        Button(
                            onClick = onConfigureApiKey,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Configurar YouTube Data API v3")
                        }
                    }
                }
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
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Abrir no YouTube Music",
                                tint = colors.textMuted,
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
                                    CircularProgressIndicator(color = colors.accent, modifier = Modifier.size(24.dp))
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
