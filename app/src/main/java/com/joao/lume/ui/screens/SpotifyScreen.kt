package com.joao.lume.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joao.lume.spotify.SpotifyAvailability
import com.joao.lume.spotify.SpotifyConnectionStatus
import com.joao.lume.ui.theme.LumePalette

private val SpotifyBrandGreen = Color(0xFF1ED760)

/**
 * Honest Spotify integration hub matching Lume's AMOLED visual language (not a webview).
 * Clearly communicates the real requirements: Spotify Premium + official Spotify app installed
 * and signed in, plus `spotify.client.id` provided by the developer in `local.properties`.
 */
@Composable
fun SpotifyScreen(
    status: SpotifyConnectionStatus,
    topInset: Dp,
    bottomInset: Dp,
    onRefreshStatus: () -> Unit,
    onRequestConnect: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    Text(
                        text = "Spotify",
                        style = MaterialTheme.typography.displaySmall,
                        color = LumePalette.TextPrimary
                    )
                }

                Text(
                    text = "Controle suas playlists, álbuns salvos e a reprodução do Spotify sem sair do Lume, com o mesmo visual de vidro líquido e fundo dinâmico pela capa.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = LumePalette.TextSecondary
                )
            }
        }

        item(key = "spotify_status_block", contentType = "status") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(LumePalette.SurfaceLow)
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
                        "Configurado via local.properties"
                    } else {
                        "Pendente — definir spotify.client.id no local.properties"
                    },
                    isReady = status.isClientIdConfigured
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
                    text = "Requisitos reais do Spotify App Remote",
                    style = MaterialTheme.typography.titleMedium,
                    color = LumePalette.TextPrimary
                )
                RequirementLine(
                    text = "Conta Spotify Premium ativa para controle completo de faixas, fila e busca."
                )
                RequirementLine(
                    text = "Aplicativo oficial do Spotify instalado e logado no aparelho. O áudio toca pelo app oficial em segundo plano; a interface inteira fica dentro do Lume."
                )
                RequirementLine(
                    text = "O Lume não baixa músicas do Spotify nem contorna DRM. Suas faixas locais continuam funcionando 100% offline."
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
                val canAttemptConnect = status.availability == SpotifyAvailability.READY_AWAITING_APP_REMOTE_SDK
                Button(
                    onClick = onRequestConnect,
                    enabled = canAttemptConnect,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SpotifyBrandGreen,
                        contentColor = Color(0xFF041409),
                        disabledContainerColor = LumePalette.SurfaceHigh,
                        disabledContentColor = LumePalette.TextTertiary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text(
                        text = if (status.isClientIdConfigured) {
                            "Conectar conta Spotify"
                        } else {
                            "Aguardando spotify.client.id"
                        },
                        style = MaterialTheme.typography.titleSmall
                    )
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
