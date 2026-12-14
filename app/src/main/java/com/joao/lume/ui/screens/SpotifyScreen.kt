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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.spotify.SpotifyAvailability
import com.joao.lume.spotify.SpotifyConnectionStatus
import com.joao.lume.spotify.SpotifyOAuthPkce
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.components.LumeSpectrum
import com.joao.lume.ui.theme.LocalLumeColors
import com.joao.lume.ui.theme.LocalLumeSettings

private val SpotifyBrandGreen = Color(0xFF1ED760)

/**
 * Spotify hub — Lume V3.1 unified design system:
 * - Same AMOLED/Light shell, subtle green service identifier, honest OAuth PKCE & external status
 * - Direct shortcut to Services Settings when Client ID is not configured
 * - Real Spotify Web API track search when OAuth PKCE is connected
 */
@Composable
fun SpotifyScreen(
    status: SpotifyConnectionStatus,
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
    modifier: Modifier = Modifier
) {
    val colors = LocalLumeColors.current
    val settings = LocalLumeSettings.current
    var searchQuery by remember { mutableStateOf("") }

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
                Text(
                    text = "Spotify",
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.textPrimary
                )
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

        // Inline Web API Search when connected
        if (status.isOAuthAuthenticated) {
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

            if (isSearching) {
                item(key = "spotify_searching") {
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

            items(searchResults, key = { it.id }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSpotifyUrl(item.externalUrl) }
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
                        "Configurado (criptografado via Android Keystore)"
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
                        "Desconectado • Redirect URI: ${SpotifyOAuthPkce.REDIRECT_URI}"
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
                RequirementLine("Controle remoto em segundo plano (play/pause/seek) depende do AAR oficial do Spotify App Remote SDK + conta Spotify Premium.")
            }
        }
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
