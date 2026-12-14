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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joao.lume.domain.model.Track
import com.joao.lume.spotify.SpotifyPreviewData
import com.joao.lume.spotify.SpotifyPreviewState
import com.joao.lume.spotify.SpotifyPreviewTrackItem
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.components.formatDurationMs
import com.joao.lume.ui.theme.LocalLumeColors

private val SpotifyGreen = Color(0xFF1ED760)

/**
 * Overlay screen displaying a Spotify link opened via deep link, share sheet, or pasted URL.
 * Honestly distinguishes:
 * - Public oEmbed metadata preview (pre-OAuth)
 * - Official Spotify Web API track/album/playlist/artist view (post-OAuth)
 * - Local library match playback vs opening in the official Spotify app.
 */
@Composable
fun SpotifyPreviewScreen(
    state: SpotifyPreviewState,
    findLocalMatch: (title: String, artist: String) -> Track?,
    onBack: () -> Unit,
    onRetry: (String) -> Unit,
    onLoadMore: () -> Unit,
    onOpenInSpotify: (String) -> Unit,
    onPlayLocalMatch: (Track) -> Unit,
    onOpenSpotifySetup: () -> Unit
) {
    val colors = LocalLumeColors.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(top = topInset)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Voltar",
                    tint = colors.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Link do Spotify",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Text(
                    text = "Prévia e abertura oficial",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
        HorizontalDivider(color = colors.divider)

        when (state) {
            SpotifyPreviewState.Idle -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Nenhum link carregado.", color = colors.textSecondary)
                }
            }

            is SpotifyPreviewState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        CircularProgressIndicator(color = SpotifyGreen)
                        Text(
                            text = "Resolvendo link do Spotify...",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = state.rawInput,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            is SpotifyPreviewState.ShortLinkNotice -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = SpotifyGreen,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Link encurtado do Spotify",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Links link.tospotify.com redirecionam diretamente no app oficial do Spotify.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = { onOpenInSpotify(state.url) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SpotifyGreen,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Abrir no Spotify")
                    }
                }
            }

            is SpotifyPreviewState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Não foi possível abrir a prévia",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { onRetry(state.rawInput) }) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tentar novamente")
                        }
                        if (!state.fallbackUrl.isNullOrBlank()) {
                            Button(
                                onClick = { onOpenInSpotify(state.fallbackUrl) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SpotifyGreen,
                                    contentColor = Color.Black
                                )
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Abrir no Spotify")
                            }
                        }
                    }
                }
            }

            is SpotifyPreviewState.Ready -> {
                SpotifyPreviewReadyContent(
                    data = state.data,
                    isLoadingMore = state.isLoadingMore,
                    loadMoreError = state.loadMoreError,
                    bottomInset = bottomInset,
                    findLocalMatch = findLocalMatch,
                    onOpenInSpotify = onOpenInSpotify,
                    onPlayLocalMatch = onPlayLocalMatch,
                    onLoadMore = onLoadMore,
                    onOpenSpotifySetup = onOpenSpotifySetup
                )
            }
        }
    }
}

@Composable
private fun SpotifyPreviewReadyContent(
    data: SpotifyPreviewData,
    isLoadingMore: Boolean,
    loadMoreError: String?,
    bottomInset: androidx.compose.ui.unit.Dp,
    findLocalMatch: (String, String) -> Track?,
    onOpenInSpotify: (String) -> Unit,
    onPlayLocalMatch: (Track) -> Unit,
    onLoadMore: () -> Unit,
    onOpenSpotifySetup: () -> Unit
) {
    val colors = LocalLumeColors.current
    val primaryLocalMatch = if (data.tracks.size == 1) {
        findLocalMatch(data.tracks.first().title, data.tracks.first().artist)
    } else {
        null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = bottomInset + 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "preview_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.divider, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkThumbnail(
                        model = data.artworkUrl,
                        contentDescription = data.title,
                        shape = RoundedCornerShape(14.dp),
                        decodeSizePx = 256,
                        modifier = Modifier.size(92.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(SpotifyGreen)
                            )
                            Text(
                                text = "${data.link.type.labelPt.uppercase()} • ${data.sourceLabel}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = data.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (data.subtitle.isNotBlank()) {
                            Text(
                                text = data.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (data.description.isNotBlank()) {
                    Text(
                        text = data.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onOpenInSpotify(data.link.canonicalUrl) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SpotifyGreen,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Abrir no Spotify")
                    }

                    if (primaryLocalMatch != null) {
                        OutlinedButton(
                            onClick = { onPlayLocalMatch(primaryLocalMatch) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.LibraryMusic, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tocar local")
                        }
                    }
                }
            }
        }

        if (!data.isAuthenticatedFetch) {
            item(key = "preview_oauth_prompt") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceRaised)
                        .border(1.dp, colors.divider, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Quer ver a lista completa de faixas no Lume?",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Sem login OAuth PKCE, o Spotify expõe apenas título e capa via oEmbed. Conecte seu Client ID oficial para carregar faixas de álbuns e playlists.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    OutlinedButton(onClick = onOpenSpotifySetup) {
                        Icon(Icons.Rounded.VpnKey, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Abrir guia de configuração do Spotify")
                    }
                }
            }
        }

        if (data.tracks.isNotEmpty()) {
            item(key = "preview_tracks_header") {
                Text(
                    text = "FAIXAS (${data.tracks.size}${if (data.totalTracks > data.tracks.size) " de ${data.totalTracks}" else ""})",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(
                items = data.tracks,
                key = { "${it.position}_${it.id}" }
            ) { item ->
                val localMatch = if (item.isAvailable) findLocalMatch(item.title, item.artist) else null
                SpotifyPreviewTrackRow(
                    item = item,
                    localMatch = localMatch,
                    onOpenInSpotify = onOpenInSpotify,
                    onPlayLocalMatch = onPlayLocalMatch
                )
            }

            if (data.hasMore) {
                item(key = "preview_load_more") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!loadMoreError.isNullOrBlank()) {
                            Text(
                                text = loadMoreError,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.error
                            )
                        }
                        OutlinedButton(
                            onClick = onLoadMore,
                            enabled = !isLoadingMore
                        ) {
                            if (isLoadingMore) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(if (isLoadingMore) "Carregando..." else "Carregar mais faixas")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyPreviewTrackRow(
    item: SpotifyPreviewTrackItem,
    localMatch: Track?,
    onOpenInSpotify: (String) -> Unit,
    onPlayLocalMatch: (Track) -> Unit
) {
    val colors = LocalLumeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.divider, RoundedCornerShape(14.dp))
            .clickable(enabled = item.isAvailable && item.externalUrl.isNotBlank()) {
                if (localMatch != null) {
                    onPlayLocalMatch(localMatch)
                } else {
                    onOpenInSpotify(item.externalUrl)
                }
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${item.position}",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textMuted,
            modifier = Modifier.width(26.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (item.isAvailable) colors.textPrimary else colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(item.artist.ifBlank { "Artista desconhecido" })
                    if (item.durationMs > 0L) {
                        append(" • ")
                        append(formatDurationMs(item.durationMs))
                    }
                    if (localMatch != null) {
                        append(" • Local disponível")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (localMatch != null) colors.accent else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (localMatch != null) {
            IconButton(onClick = { onPlayLocalMatch(localMatch) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Tocar arquivo local", tint = colors.accent)
            }
        }
        if (item.externalUrl.isNotBlank()) {
            IconButton(onClick = { onOpenInSpotify(item.externalUrl) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Abrir no Spotify", tint = colors.textSecondary)
            }
        }
    }
}
