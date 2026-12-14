package com.joao.lume.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joao.lume.spotify.SpotifyAvailability
import com.joao.lume.spotify.SpotifyConnectionStatus
import com.joao.lume.spotify.SpotifyOAuthPkce
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LumePalette

private val SpotifyBrandGreen = Color(0xFF1ED760)

/**
 * Honest Spotify integration hub for Lume 3.0 (AMOLED + Amber design system).
 * Supports official OAuth 2.0 PKCE + Web API search + official App Links,
 * and transparently states that background remote playback requires the official App Remote SDK AAR.
 */
@Composable
fun SpotifyScreen(
    status: SpotifyConnectionStatus,
    topInset: Dp,
    bottomInset: Dp,
    onRefreshStatus: () -> Unit,
    onRequestConnect: () -> Unit,
    onDisconnect: () -> Unit = {},
    onOpenSpotifyApp: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = LocalDynamicPalette.current.accent

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LumePalette.PureBlack),
        contentPadding = PaddingValues(top = topInset + 12.dp, bottom = bottomInset)
    ) {
        item(key = "spotify_header", contentType = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(SpotifyBrandGreen.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radio,
                            contentDescription = null,
                            tint = SpotifyBrandGreen,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Spotify",
                            style = MaterialTheme.typography.displaySmall,
                            color = LumePalette.TextPrimary
                        )
                        Text(
                            text = if (status.isOAuthAuthenticated) {
                                "OAuth 2.0 PKCE conectado • Reprodução externa"
                            } else {
                                "Integração oficial OAuth PKCE & App Links"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (status.isOAuthAuthenticated) SpotifyBrandGreen else LumePalette.TextSecondary
                        )
                    }
                }
            }
        }

        item(key = "spotify_status_block", contentType = "status") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(LumePalette.SurfaceLow)
                    .border(1.dp, LumePalette.Hairline, RoundedCornerShape(22.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = status.statusHeadline,
                    style = MaterialTheme.typography.titleLarge,
                    color = LumePalette.TextPrimary
                )
                Text(
                    text = status.statusDetail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LumePalette.TextSecondary
                )

                HorizontalDivider(color = LumePalette.Hairline)

                StatusCheckRow(
                    icon = Icons.Rounded.VpnKey,
                    title = "Client ID do Spotify Developer",
                    subtitle = if (status.isClientIdConfigured) {
                        "Configurado (criptografado via Android Keystore)"
                    } else {
                        "Pendente — configure em Configurações > Serviços ou local.properties"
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
                    title = "App oficial do Spotify neste aparelho",
                    subtitle = if (status.isSpotifyAppInstalled) {
                        "Instalado (com.spotify.music)"
                    } else {
                        "Não encontrado neste aparelho"
                    },
                    isReady = status.isSpotifyAppInstalled
                )
            }
        }

        item(key = "spotify_requirements", contentType = "requirements") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Transparência de reprodução",
                    style = MaterialTheme.typography.titleMedium,
                    color = LumePalette.TextPrimary
                )
                RequirementLine(
                    text = "A busca na Spotify Web API funciona dentro do Lume após autenticar via OAuth 2.0 PKCE."
                )
                RequirementLine(
                    text = "O Lume não extrai streams do Spotify nem contorna DRM. A reprodução de faixas do Spotify acontece sempre no aplicativo oficial."
                )
                RequirementLine(
                    text = "Controle remoto em segundo plano (play/pause/seek) exige o AAR oficial do Spotify App Remote SDK e assinatura Spotify Premium."
                )
            }
        }

        item(key = "spotify_actions", contentType = "actions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val canConnectOAuth = status.isClientIdConfigured &&
                    status.availability != SpotifyAvailability.CONNECTED_WEB_API &&
                    status.availability != SpotifyAvailability.AUTHORIZING

                Button(
                    onClick = if (status.isOAuthAuthenticated) onOpenSpotifyApp else onRequestConnect,
                    enabled = status.isOAuthAuthenticated || canConnectOAuth,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (status.isOAuthAuthenticated) accent else SpotifyBrandGreen,
                        contentColor = Color(0xFF0A0A0A),
                        disabledContainerColor = LumePalette.SurfaceHigh,
                        disabledContentColor = LumePalette.TextTertiary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    if (status.isOAuthAuthenticated) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = when {
                            status.isOAuthAuthenticated -> "Abrir app oficial do Spotify"
                            status.availability == SpotifyAvailability.AUTHORIZING -> "Aguardando retorno OAuth..."
                            status.isClientIdConfigured -> "Conectar Spotify (OAuth PKCE)"
                            else -> "Configure o Client ID nas Configurações"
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
                        Text("Desconectar conta Spotify", color = LumePalette.Danger)
                    }
                }

                OutlinedButton(
                    onClick = onRefreshStatus,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Verificar status novamente")
                }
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isReady) Icons.Rounded.CheckCircle else icon,
            contentDescription = null,
            tint = if (isReady) LumePalette.Positive else LumePalette.Warning,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = LumePalette.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = LumePalette.TextSecondary
            )
        }
    }
}

@Composable
private fun RequirementLine(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            tint = LumePalette.TextTertiary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = LumePalette.TextSecondary
        )
    }
}
