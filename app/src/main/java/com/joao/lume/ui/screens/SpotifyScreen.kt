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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.spotify.SpotifyAvailability
import com.joao.lume.spotify.SpotifyConnectionStatus
import com.joao.lume.spotify.SpotifyLibrarySnapshot
import com.joao.lume.spotify.SpotifyOAuthPkce
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.components.LumeSpectrum
import com.joao.lume.ui.theme.LocalLumeColors
import com.joao.lume.ui.theme.LocalLumeSettings

private val SpotifyBrandGreen = Color(0xFF1ED760)

/**
 * Spotify hub — Lume V3.1 unified design system:
 * - Same AMOLED/Light shell, subtle green service identifier, honest OAuth PKCE & external status
 * - Displays saved masked Client ID, one-tap Redirect URI copy, and direct shortcut to Services Settings
 * - Displays real Spotify profile, playlists, saved tracks, and Web API search when OAuth PKCE is connected
 */
@Composable
fun SpotifyScreen(
    status: SpotifyConnectionStatus,
    library: SpotifyLibrarySnapshot,
    isLoadingLibrary: Boolean,
    playbackState: PlaybackState,
    searchResults: List<ExternalMusicItem>,
    isSearching: Boolean,
    topInset: Dp,
    bottomInset: Dp,
    onRefreshStatus: () -> Unit,
    onRequestConnect: () -> Unit,
    onDisconnect: () -> Unit = {},
    onOpenSpotifyApp: () -> Unit = {},
    onOpenServicesSettings: () -> Unit = {},
    onSearchSpotify: (String) -> Unit = {},
    onOpenSpotifyUrl: (String) -> Unit = {},
    onPreviewSpotifyLink: (String) -> Unit = {},
    onOpenHelp: () -> Unit = {},
    onNotify: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalLumeColors.current
    val settings = LocalLumeSettings.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var searchQuery by remember { mutableStateOf("") }
    var pasteLinkInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(top = topInset + 12.dp, bottom = bottomInset)
    ) {
        item(key = "spotify_header", contentType = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(SpotifyBrandGreen)
                    )
                    Text(
                        text = if (status.isOAuthAuthenticated) {
                            "OAUTH PKCE CONECTADO • REPRODUÇÃO NO APP OFICIAL"
                        } else {
                            "OAUTH 2.0 PKCE & APP LINKS"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                        color = colors.textSecondary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Spotify",
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.textPrimary
                    )
                    OutlinedButton(onClick = onOpenHelp) {
                        Icon(Icons.Rounded.Info, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Guia 10 passos")
                    }
                }
            }
        }

        if (settings.isSpectrumActive && settings.spectrumShowInSpotify && playbackState.currentTrack != null) {
            item(key = "spotify_spectrum") {
                LumeSpectrum(
                    isPlaying = playbackState.isPlaying,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
        }

        // Open any Spotify URL (works pre-OAuth via oEmbed and full tracklist post-OAuth)
        item(key = "spotify_paste_link") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.divider, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Abrir link do Spotify",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                OutlinedTextField(
                    value = pasteLinkInput,
                    onValueChange = { pasteLinkInput = it },
                    singleLine = true,
                    placeholder = { Text("Cole open.spotify.com/track/... álbum ou playlist") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onPreviewSpotifyLink(pasteLinkInput)
                            pasteLinkInput = ""
                        },
                        enabled = pasteLinkInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SpotifyBrandGreen,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Abrir prévia")
                    }
                    OutlinedButton(
                        onClick = {
                            val clipText = clipboard.getText()?.text.orEmpty().trim()
                            if (clipText.isNotBlank()) {
                                pasteLinkInput = clipText
                                onPreviewSpotifyLink(clipText)
                            } else {
                                onNotify("Área de transferência vazia.")
                            }
                        }
                    ) {
                        Text("Colar")
                    }
                }
            }
        }

        // Connected account profile + search + real playlists & saved tracks
        if (status.isOAuthAuthenticated) {
            library.profile?.let { profile ->
                item(key = "spotify_profile") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.divider, RoundedCornerShape(18.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkThumbnail(
                            model = profile.avatarUrl,
                            contentDescription = profile.displayName,
                            shape = CircleShape,
                            decodeSizePx = 128,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("Conta Spotify conectada")
                                    profile.product?.takeIf { it.isNotBlank() }?.let {
                                        append(" • ")
                                        append(it.replaceFirstChar(Char::uppercase))
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.success
                            )
                        }
                    }
                }
            }

            item(key = "spotify_search") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Buscar na Spotify Web API...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onSearchSpotify(searchQuery) },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Buscar no Spotify")
                    }
                }
            }

            if (isSearching || isLoadingLibrary) {
                item(key = "spotify_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                    }
                }
            }

            library.errorMessage?.let { apiError ->
                item(key = "spotify_api_error") {
                    Text(
                        text = apiError,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.warning.copy(alpha = 0.12f))
                            .padding(12.dp)
                    )
                }
            }

            if (searchResults.isNotEmpty()) {
                item(key = "spotify_search_heading") {
                    Text(
                        text = "Resultados da busca",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                }
                items(searchResults, key = { "search_${it.id}" }) { item ->
                    SpotifyItemRow(item = item, onClick = { onOpenSpotifyUrl(item.externalUrl) })
                }
            }

            if (library.playlists.isNotEmpty()) {
                item(key = "spotify_playlists_heading") {
                    Text(
                        text = "Suas playlists no Spotify (${library.playlists.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
                item(key = "spotify_playlists_rail") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(library.playlists, key = { it.id }) { pl ->
                            Column(
                                modifier = Modifier
                                    .width(136.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colors.surface)
                                    .border(1.dp, colors.divider, RoundedCornerShape(16.dp))
                                    .clickable { onOpenSpotifyUrl(pl.externalUrl) }
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ArtworkThumbnail(
                                    model = pl.artworkUrl,
                                    contentDescription = pl.title,
                                    shape = RoundedCornerShape(12.dp),
                                    decodeSizePx = 220,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(116.dp)
                                )
                                Text(
                                    text = pl.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = pl.artist,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (library.savedTracks.isNotEmpty()) {
                item(key = "spotify_saved_heading") {
                    Text(
                        text = "Músicas curtidas no Spotify",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp)
                    )
                }
                items(library.savedTracks, key = { "saved_${it.id}" }) { item ->
                    SpotifyItemRow(item = item, onClick = { onOpenSpotifyUrl(item.externalUrl) })
                }
            }
        }

        item(key = "spotify_status_block", contentType = "status") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.divider, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = status.statusHeadline,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = status.statusDetail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )

                HorizontalDivider(color = colors.divider)

                StatusCheckRow(
                    icon = Icons.Rounded.VpnKey,
                    title = "Client ID do Spotify Developer",
                    subtitle = if (status.isClientIdConfigured) {
                        val previewSuffix = status.clientIdPreview.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                        "Salvo$previewSuffix • Pronto para autenticar"
                    } else {
                        "Pendente — toque abaixo para configurar em Serviços"
                    },
                    isReady = status.isClientIdConfigured
                )

                StatusCheckRow(
                    icon = Icons.Rounded.Lock,
                    title = "Sessão OAuth 2.0 PKCE",
                    subtitle = if (status.isOAuthAuthenticated) {
                        "Autenticado • Redirect: ${SpotifyOAuthPkce.REDIRECT_URI}"
                    } else {
                        "Desconectado • Cadastre ${SpotifyOAuthPkce.REDIRECT_URI} no Dashboard e conecte"
                    },
                    isReady = status.isOAuthAuthenticated
                )

                StatusCheckRow(
                    icon = Icons.Rounded.Smartphone,
                    title = "Aplicativo oficial Spotify",
                    subtitle = if (status.isSpotifyAppInstalled) {
                        "Instalado (com.spotify.music)"
                    } else {
                        "Não encontrado neste aparelho"
                    },
                    isReady = status.isSpotifyAppInstalled
                )
            }
        }

        item(key = "spotify_actions", contentType = "actions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = when {
                        !status.isClientIdConfigured -> onOpenServicesSettings
                        status.isOAuthAuthenticated -> onOpenSpotifyApp
                        else -> onRequestConnect
                    },
                    enabled = status.availability != SpotifyAvailability.AUTHORIZING,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                        disabledContainerColor = colors.surfaceRaised,
                        disabledContentColor = colors.textMuted
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = when {
                            !status.isClientIdConfigured -> Icons.Rounded.Settings
                            status.isOAuthAuthenticated -> Icons.AutoMirrored.Rounded.OpenInNew
                            else -> Icons.Rounded.Radio
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            !status.isClientIdConfigured -> "Configurar Client ID em Serviços"
                            status.isOAuthAuthenticated -> "Abrir app oficial do Spotify"
                            status.availability == SpotifyAvailability.AUTHORIZING -> "Aguardando retorno OAuth..."
                            else -> "Conectar conta Spotify (OAuth PKCE)"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (status.isClientIdConfigured && !status.isOAuthAuthenticated) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(SpotifyOAuthPkce.REDIRECT_URI))
                                onNotify("Redirect URI copiado: ${SpotifyOAuthPkce.REDIRECT_URI}")
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copiar URI", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onOpenServicesSettings,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Editar ID", maxLines = 1)
                        }
                    }
                }

                if (status.isOAuthAuthenticated) {
                    OutlinedButton(
                        onClick = onDisconnect,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Desconectar conta Spotify", color = colors.error)
                    }
                }

                OutlinedButton(
                    onClick = onRefreshStatus,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Atualizar status")
                }
            }
        }

        item(key = "spotify_requirements", contentType = "requirements") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RequirementLine("O áudio do Spotify sempre roda no aplicativo oficial — o Lume não baixa nem extrai streams protegidos por DRM.")
                RequirementLine("Salvar o Client ID apenas identifica seu app; para carregar playlists e buscar na Web API, conclua o passo Conectar conta Spotify (OAuth PKCE).")
                RequirementLine("No Spotify Developer Dashboard, adicione exatamente `${SpotifyOAuthPkce.REDIRECT_URI}` em Redirect URIs.")
            }
        }
    }
}

@Composable
private fun SpotifyItemRow(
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
                text = "${item.artist} • Abre no Spotify",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = "Abrir no Spotify",
            tint = colors.textMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun StatusCheckRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isReady: Boolean
) {
    val colors = LocalLumeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isReady) Icons.Rounded.CheckCircle else icon,
            contentDescription = null,
            tint = if (isReady) colors.success else colors.warning,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun RequirementLine(text: String) {
    val colors = LocalLumeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(15.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}
