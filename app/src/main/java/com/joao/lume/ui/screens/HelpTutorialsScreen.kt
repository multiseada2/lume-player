package com.joao.lume.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joao.lume.BuildConfig
import com.joao.lume.data.settings.LumeSettings
import com.joao.lume.data.settings.SecureTokenStore
import com.joao.lume.data.youtube.YouTubeLinkParser
import com.joao.lume.data.youtube.YouTubeMusicEnvironmentStatus
import com.joao.lume.spotify.SpotifyConnectionStatus
import com.joao.lume.spotify.SpotifyOAuthPkce
import com.joao.lume.ui.theme.LocalGlassQuality
import com.joao.lume.ui.theme.LocalLumeColors

private val SpotifyAccent = Color(0xFF1ED760)
private const val SPOTIFY_DASHBOARD_URL = "https://developer.spotify.com/dashboard"

/**
 * Native Help & Tutorials Hub for Lume Player:
 * - 10-step guided Spotify OAuth PKCE & deep-link setup (never asks for password, never fakes success).
 * - Android "Abrir por padrão" shortcut for open.spotify.com links.
 * - Honest YouTube Music guide (catalog vs local playback).
 * - Configurable "Assistir ao tutorial" YouTube video slot (no invented URLs or fake thumbnails).
 * - Secret-free diagnostic report copy.
 */
@Composable
fun HelpTutorialsScreen(
    settings: LumeSettings,
    spotifyStatus: SpotifyConnectionStatus,
    youtubeStatus: YouTubeMusicEnvironmentStatus,
    hasAudioPermission: Boolean,
    onBack: () -> Unit,
    onSaveSpotifyClientId: (String) -> Boolean,
    onConnectSpotify: () -> Unit,
    onTestSpotifyLink: (String) -> Unit,
    onSaveTutorialVideoUrl: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalLumeColors.current
    val effectiveGlass = LocalGlassQuality.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var clientIdInput by remember { mutableStateOf("") }
    var testSpotifyUrl by remember { mutableStateOf("") }
    var videoUrlInput by remember(settings.tutorialVideoUrl) { mutableStateOf(settings.tutorialVideoUrl) }

    val validatedVideoUrl = remember(settings.tutorialVideoUrl) {
        if (settings.tutorialVideoUrl.isBlank()) {
            null
        } else {
            val parsed = YouTubeLinkParser.parse(settings.tutorialVideoUrl)
            if (parsed.kind != com.joao.lume.data.youtube.YouTubeLinkKind.INVALID) parsed.normalizedUrl else null
        }
    }

    fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            onNotify("Não foi possível abrir o link externo neste aparelho.")
        }
    }

    fun openDefaultLinksSettings() {
        val opened = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        } else {
            false
        }
        if (!opened) {
            runCatching {
                val fallback = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(fallback)
            }.onFailure {
                onNotify("Abra Configurações do Android > Aplicativos > Lume > Abrir por padrão.")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(top = topInset)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar", tint = colors.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Ajuda e tutoriais", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                Text(
                    "Guia Spotify, links padrão, YouTube Music e diagnóstico",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
        HorizontalDivider(color = colors.divider)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = bottomInset + 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Live Status Summary Card
            item(key = "help_live_status") {
                HelpSectionCard(title = "Status real das integrações") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (spotifyStatus.isOAuthAuthenticated) SpotifyAccent else colors.warning)
                        )
                        Text(
                            text = "Spotify: ${spotifyStatus.statusHeadline}",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = spotifyStatus.statusDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    if (spotifyStatus.clientIdPreview.isNotBlank()) {
                        Text(
                            text = "Client ID salvo: ${spotifyStatus.clientIdPreview}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent
                        )
                    }
                    Text(
                        text = buildString {
                            append("YouTube Music: ")
                            append(if (youtubeStatus.isAppInstalled) "app oficial instalado" else "via navegador")
                            append(" • ")
                            append(if (youtubeStatus.isDataApiConfigured) "Data API v3 configurada" else "sem API key (oEmbed/links ativos)")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            // 2. Spotify 10-step wizard
            item(key = "help_spotify_wizard") {
                HelpSectionCard(title = "Configurar Spotify (Passo a passo)") {
                    WizardStepRow(
                        number = 1,
                        title = "Verifique os requisitos 2026",
                        body = "O modo Personal do Spotify Developer exige conta Premium para novos apps e seu e-mail adicionado em User Management no painel.",
                        done = spotifyStatus.isOAuthAuthenticated
                    )
                    WizardStepRow(
                        number = 2,
                        title = "Crie um app no Spotify Developer Dashboard",
                        body = "Abra o painel oficial, faça login na sua conta Spotify (o Lume nunca pede sua senha) e clique em Create app.",
                        done = spotifyStatus.isClientIdConfigured
                    )
                    OutlinedButton(
                        onClick = { openExternalUrl(SPOTIFY_DASHBOARD_URL) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Abrir Spotify Developer Dashboard")
                    }

                    WizardStepRow(
                        number = 3,
                        title = "Adicione a Redirect URI exata do Lume",
                        body = "Em Settings > Redirect URIs do seu app Spotify, adicione exatamente: ${SpotifyOAuthPkce.REDIRECT_URI}",
                        done = spotifyStatus.isOAuthAuthenticated
                    )
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(SpotifyOAuthPkce.REDIRECT_URI))
                            onNotify("Redirect URI copiada: ${SpotifyOAuthPkce.REDIRECT_URI}")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Copiar ${SpotifyOAuthPkce.REDIRECT_URI}")
                    }

                    WizardStepRow(
                        number = 4,
                        title = "Cole e salve o Client ID (32 caracteres)",
                        body = "Copie apenas o Client ID (nunca o Client Secret) e salve abaixo.",
                        done = spotifyStatus.isClientIdConfigured
                    )
                    OutlinedTextField(
                        value = clientIdInput,
                        onValueChange = { clientIdInput = it },
                        singleLine = true,
                        label = { Text("Spotify Client ID") },
                        placeholder = { Text("Ex.: 32 caracteres hexadecimais") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    val trimmedClient = SecureTokenStore.sanitizeCredentialInput(clientIdInput)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (onSaveSpotifyClientId(trimmedClient)) {
                                    clientIdInput = ""
                                }
                            },
                            enabled = trimmedClient.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Salvar ID")
                        }
                        Button(
                            onClick = {
                                if (trimmedClient.isNotBlank()) {
                                    if (onSaveSpotifyClientId(trimmedClient)) {
                                        clientIdInput = ""
                                        onConnectSpotify()
                                    }
                                } else {
                                    onConnectSpotify()
                                }
                            },
                            enabled = trimmedClient.isNotBlank() || spotifyStatus.isClientIdConfigured,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SpotifyAccent,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.VpnKey, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Conectar")
                        }
                    }

                    WizardStepRow(
                        number = 5,
                        title = "Autorize os escopos oficiais no navegador",
                        body = "O Lume solicita leitura de perfil, playlists e biblioteca via OAuth 2.0 PKCE e retorna automaticamente para o app.",
                        done = spotifyStatus.isOAuthAuthenticated
                    )
                    WizardStepRow(
                        number = 6,
                        title = "Configure 'Abrir por padrão' no Android",
                        body = "Links open.spotify.com só abrem automaticamente se você habilitar open.spotify.com em 'Abrir por padrão' nas configurações do Android (ou escolher o Lume ao compartilhar).",
                        done = false
                    )
                    OutlinedButton(
                        onClick = ::openDefaultLinksSettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.SettingsApplications, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Abrir 'Abrir por padrão' do Android")
                    }

                    WizardStepRow(
                        number = 7,
                        title = "Teste um link do Spotify agora",
                        body = "Cole um link de faixa, álbum ou playlist (open.spotify.com/...) para testar a prévia e correspondência local.",
                        done = false
                    )
                    OutlinedTextField(
                        value = testSpotifyUrl,
                        onValueChange = { testSpotifyUrl = it },
                        singleLine = true,
                        label = { Text("Link do Spotify para testar") },
                        placeholder = { Text("https://open.spotify.com/track/...") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { onTestSpotifyLink(testSpotifyUrl) },
                        enabled = testSpotifyUrl.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Link, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Abrir prévia do link")
                    }

                    WizardStepRow(
                        number = 8,
                        title = "Catálogo x Reprodução",
                        body = "Sem login, links abrem prévia pública (oEmbed). Com OAuth PKCE, o Lume lista faixas de álbuns/playlists. A reprodução de áudio Spotify ocorre no app oficial ou em arquivos locais correspondentes.",
                        done = false
                    )
                }
            }

            // 3. YouTube Music Guide
            item(key = "help_youtube_guide") {
                HelpSectionCard(title = "Guia YouTube Music no Lume") {
                    Text(
                        text = "• Biblioteca local vs Catálogo externo: arquivos do aparelho tocam nativamente via Media3/ExoPlayer com Spectrum, equalização e fila offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Text(
                        text = "• Importação de links: cole URLs de vídeos ou playlists do YouTube / YouTube Music na aba YouTube Music ou compartilhe diretamente com o Lume.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Text(
                        text = "• Vídeos privados ou removidos: a YouTube Data API v3 não retorna metadados de vídeos privados; eles são marcados claramente como indisponíveis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Text(
                        text = "• Abertura oficial: o comportamento ao tocar (app oficial YouTube Music, navegador ou escolher) é configurável em Configurações > Serviços e APIs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            // 4. Configurable Video Tutorial Slot (no fake URL or fake thumbnail)
            item(key = "help_video_slot") {
                HelpSectionCard(title = "Assistir ao tutorial em vídeo") {
                    if (!validatedVideoUrl.isNullOrBlank()) {
                        Text(
                            text = "Vídeo oficial configurado:",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = validatedVideoUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.accent
                        )
                        Button(
                            onClick = { openExternalUrl(validatedVideoUrl) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.OndemandVideo, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Abrir no YouTube")
                        }
                    } else {
                        Text(
                            text = "Nenhum vídeo tutorial configurado ainda. Use o passo a passo nativo acima ou cole abaixo o link oficial do YouTube quando disponível.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }

                    OutlinedTextField(
                        value = videoUrlInput,
                        onValueChange = { videoUrlInput = it },
                        singleLine = true,
                        label = { Text("URL do vídeo tutorial no YouTube (opcional)") },
                        placeholder = { Text("https://www.youtube.com/watch?v=...") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val trimmed = videoUrlInput.trim()
                                if (trimmed.isEmpty()) {
                                    onSaveTutorialVideoUrl("")
                                    onNotify("Link de vídeo tutorial removido.")
                                } else {
                                    val parsed = YouTubeLinkParser.parse(trimmed)
                                    val normalized = parsed.normalizedUrl
                                    if (parsed.kind != com.joao.lume.data.youtube.YouTubeLinkKind.INVALID && !normalized.isNullOrBlank()) {
                                        onSaveTutorialVideoUrl(normalized)
                                        onNotify("Link do vídeo tutorial salvo.")
                                    } else {
                                        onNotify("Informe uma URL válida do YouTube (youtube.com ou youtu.be).")
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Salvar link de vídeo")
                        }
                        if (settings.tutorialVideoUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    videoUrlInput = ""
                                    onSaveTutorialVideoUrl("")
                                    onNotify("Link de vídeo tutorial limpo.")
                                }
                            ) {
                                Text("Limpar")
                            }
                        }
                    }
                }
            }

            // 5. Secret-free Diagnostic Report
            item(key = "help_diagnostics") {
                HelpSectionCard(title = "Diagnóstico sem segredos") {
                    Text(
                        text = "Copia um resumo técnico do ambiente (versão, Android SDK, perfil Liquid Glass e status das integrações) sem incluir Client ID, API keys ou tokens.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            val report = buildString {
                                appendLine("Lume Player — Relatório de Diagnóstico")
                                appendLine("Versão: ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
                                appendLine("Android API: ${Build.VERSION.SDK_INT} (${Build.MANUFACTURER} ${Build.MODEL})")
                                appendLine("Permissão de áudio: ${if (hasAudioPermission) "concedida" else "pendente"}")
                                appendLine("Liquid Glass solicitado: ${settings.glassQuality.name} | efetivo: ${effectiveGlass.name}")
                                appendLine("Spotify status: ${spotifyStatus.availability.name} (app instalado: ${spotifyStatus.isSpotifyAppInstalled}, clientId configurado: ${spotifyStatus.isClientIdConfigured}, OAuth ativo: ${spotifyStatus.isOAuthAuthenticated})")
                                appendLine("YouTube Music status: app instalado=${youtubeStatus.isAppInstalled}, Data API v3 configurada=${youtubeStatus.isDataApiConfigured}, comportamento=${youtubeStatus.openBehavior.name}")
                                appendLine("Nota: nenhum token, segredo ou credencial é incluído neste relatório.")
                            }
                            clipboard.setText(AnnotatedString(report))
                            onNotify("Relatório de diagnóstico copiado (sem segredos).")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Copiar relatório de diagnóstico")
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = LocalLumeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .border(1.dp, colors.divider, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        content()
    }
}

@Composable
private fun WizardStepRow(
    number: Int,
    title: String,
    body: String,
    done: Boolean
) {
    val colors = LocalLumeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (done) SpotifyAccent.copy(alpha = 0.2f) else colors.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            if (done) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SpotifyAccent, modifier = Modifier.size(16.dp))
            } else {
                Text(
                    text = "$number",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.accent
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Text(body, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
    }
}
