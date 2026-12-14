package com.joao.lume.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joao.lume.BuildConfig
import com.joao.lume.data.backup.BackupOptions
import com.joao.lume.data.settings.AccentPreset
import com.joao.lume.data.settings.ExternalOpenBehavior
import com.joao.lume.data.settings.GlassQuality
import com.joao.lume.data.settings.HeadsetDisconnectAction
import com.joao.lume.data.settings.LibraryLayout
import com.joao.lume.data.settings.LumeSettings
import com.joao.lume.data.settings.MiniPlayerStyle
import com.joao.lume.data.settings.NowPlayingStyle
import com.joao.lume.data.settings.SecureTokenStore
import com.joao.lume.data.settings.SpectrumStyle
import com.joao.lume.data.settings.StorageManagerHelper
import com.joao.lume.data.settings.StorageUsageSnapshot
import com.joao.lume.data.settings.ThemeMode
import com.joao.lume.data.youtube.YouTubeMusicEnvironmentStatus
import com.joao.lume.domain.model.SortOption
import com.joao.lume.playback.AudioSpectrumEngine
import com.joao.lume.spotify.SpotifyConnectionStatus
import com.joao.lume.spotify.SpotifyOAuthPkce
import com.joao.lume.ui.LibrarySection
import com.joao.lume.ui.ServiceCredentialStatus
import com.joao.lume.ui.components.LumeSpectrum
import com.joao.lume.ui.components.LumeWordmark
import com.joao.lume.ui.components.formatDurationMs
import com.joao.lume.ui.theme.LocalGlassQuality
import com.joao.lume.ui.theme.LocalLumeColors

enum class SettingsCategory(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
) {
    APPEARANCE("Aparência e personalização", "Tema, acento, vidro, mini-player, Now Playing e layout", Icons.Rounded.Palette),
    SPECTRUM("Spectrum e visualização", "Modo visual, intensidade, altura e telas de exibição", Icons.Rounded.GraphicEq),
    PLAYBACK("Reprodução e áudio", "Autoplay, crossfade, normalização, sleep timer e fones", Icons.Rounded.PlayCircle),
    LIBRARY("Biblioteca", "Pastas, filtros, duplicadas, aba inicial e ordenação", Icons.Rounded.Folder),
    SERVICES("Serviços e APIs", "Spotify OAuth, YouTube Data API v3, Google Imagens e testes", Icons.Rounded.Hub),
    STORAGE("Armazenamento e cache", "Espaço usado, cache de capas e arquivos temporários", Icons.Rounded.Storage),
    PRIVACY("Privacidade e segurança", "Keystore AES-GCM, histórico, pesquisas e permissões", Icons.Rounded.Security),
    BACKUP("Backup e restauração", "Exportar e importar playlists, capas e preferências", Icons.Rounded.Backup),
    HELP("Ajuda e tutoriais", "Guia Spotify, links padrão, YouTube Music e diagnóstico", Icons.Rounded.Info),
    ABOUT("Sobre o Lume", "Versão 3.2, licenças, privacidade e suporte", Icons.Rounded.Info)
}

@Composable
fun SettingsScreen(
    settings: LumeSettings,
    activeCategory: SettingsCategory?,
    storageUsage: StorageUsageSnapshot,
    spotifyStatus: SpotifyConnectionStatus,
    youtubeStatus: YouTubeMusicEnvironmentStatus,
    credentialStatus: ServiceCredentialStatus,
    apiTestResults: Map<String, String>,
    isTestingApi: Boolean,
    sleepTimerRemainingMs: Long?,
    isKeystoreBacked: Boolean,
    hasAudioPermission: Boolean,
    hasGoogleCseConfigured: Boolean,
    onSelectCategory: (SettingsCategory?) -> Unit,
    onNavigateBack: () -> Unit,
    onUpdateSettings: ((LumeSettings) -> LumeSettings) -> Unit,
    onResetSettingsToDefaults: () -> Unit,
    onRefreshStorage: () -> Unit,
    onClearImageCache: () -> Unit,
    onClearTempCache: () -> Unit,
    onClearCustomCovers: () -> Unit,
    onRefreshLibrary: () -> Unit,
    onRestoreHiddenTracks: () -> Unit,
    onRestoreAllMetadata: () -> Unit,
    onScheduleSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onOpenSpotifyApp: () -> Unit,
    onConnectSpotify: () -> Unit,
    onReconnectSpotify: () -> Unit,
    onDisconnectSpotify: () -> Unit,
    onOpenYouTubeMusicApp: () -> Unit,
    onSaveEncryptedSecret: (key: String, value: String) -> Boolean,
    onRemoveEncryptedSecret: (key: String, label: String) -> Unit,
    onTestSpotifyConfig: () -> Unit,
    onTestYouTubeApiKey: () -> Unit,
    onTestGoogleCse: () -> Unit,
    onClearHistory: () -> Unit,
    onClearRecentSearches: () -> Unit,
    onResetPrivacy: () -> Unit,
    onOpenAppSystemSettings: () -> Unit,
    onExportBackup: (BackupOptions) -> Unit,
    onImportBackup: () -> Unit,
    onOpenHelp: () -> Unit = {},
    onNotify: (String) -> Unit = {}
) {
    LaunchedEffect(activeCategory) {
        if (activeCategory == SettingsCategory.STORAGE) {
            onRefreshStorage()
        }
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val colors = LocalLumeColors.current
    var confirmResetAll by remember { mutableStateOf(false) }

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
            IconButton(onClick = onNavigateBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Voltar",
                    tint = colors.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeCategory?.title ?: "Configurações",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Text(
                    text = activeCategory?.subtitle ?: "Personalização e controle do Lume 3.1",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        HorizontalDivider(color = colors.divider)

        if (activeCategory == null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 16.dp,
                    bottom = bottomInset + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsCategory.entries.forEach { category ->
                    item(key = category.name) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(colors.surface)
                                .border(1.dp, colors.divider, RoundedCornerShape(18.dp))
                                .clickable { onSelectCategory(category) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(category.icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(category.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(
                                    category.subtitle,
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

                item(key = "reset_defaults_row") {
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { confirmResetAll = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = colors.warning, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Restaurar padrões do Lume", color = colors.warning)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 16.dp,
                    bottom = bottomInset + 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (activeCategory) {
                    SettingsCategory.APPEARANCE -> item {
                        AppearanceSettingsSection(settings = settings, onUpdate = onUpdateSettings)
                    }
                    SettingsCategory.SPECTRUM -> item {
                        SpectrumSettingsSection(settings = settings, onUpdate = onUpdateSettings)
                    }
                    SettingsCategory.PLAYBACK -> item {
                        PlaybackSettingsSection(
                            settings = settings,
                            sleepTimerRemainingMs = sleepTimerRemainingMs,
                            onUpdate = onUpdateSettings,
                            onScheduleSleepTimer = onScheduleSleepTimer,
                            onCancelSleepTimer = onCancelSleepTimer,
                            onOpenSystemNotifications = onOpenAppSystemSettings
                        )
                    }
                    SettingsCategory.LIBRARY -> item {
                        LibrarySettingsSection(
                            settings = settings,
                            onUpdate = onUpdateSettings,
                            onRefreshLibrary = onRefreshLibrary,
                            onRestoreHiddenTracks = onRestoreHiddenTracks,
                            onRestoreAllMetadata = onRestoreAllMetadata
                        )
                    }
                    SettingsCategory.SERVICES -> item {
                        ServicesSettingsSection(
                            settings = settings,
                            spotifyStatus = spotifyStatus,
                            youtubeStatus = youtubeStatus,
                            credentialStatus = credentialStatus,
                            apiTestResults = apiTestResults,
                            isTestingApi = isTestingApi,
                            hasAudioPermission = hasAudioPermission,
                            hasGoogleCseConfigured = hasGoogleCseConfigured,
                            onUpdate = onUpdateSettings,
                            onOpenSpotifyApp = onOpenSpotifyApp,
                            onConnectSpotify = onConnectSpotify,
                            onReconnectSpotify = onReconnectSpotify,
                            onDisconnectSpotify = onDisconnectSpotify,
                            onOpenYouTubeMusicApp = onOpenYouTubeMusicApp,
                            onSaveSecret = onSaveEncryptedSecret,
                            onRemoveSecret = onRemoveEncryptedSecret,
                            onTestSpotify = onTestSpotifyConfig,
                            onTestYouTube = onTestYouTubeApiKey,
                            onTestGoogleCse = onTestGoogleCse,
                            onOpenSystemSettings = onOpenAppSystemSettings,
                            onNotify = onNotify
                        )
                    }
                    SettingsCategory.STORAGE -> item {
                        StorageSettingsSection(
                            storageUsage = storageUsage,
                            onClearImageCache = onClearImageCache,
                            onClearTempCache = onClearTempCache,
                            onClearCustomCovers = onClearCustomCovers
                        )
                    }
                    SettingsCategory.PRIVACY -> item {
                        PrivacySettingsSection(
                            settings = settings,
                            isKeystoreBacked = isKeystoreBacked,
                            onUpdate = onUpdateSettings,
                            onClearHistory = onClearHistory,
                            onClearRecentSearches = onClearRecentSearches,
                            onResetPrivacy = onResetPrivacy,
                            onOpenSystemSettings = onOpenAppSystemSettings
                        )
                    }
                    SettingsCategory.BACKUP -> item {
                        BackupSettingsSection(
                            onExportBackup = onExportBackup,
                            onImportBackup = onImportBackup
                        )
                    }
                    SettingsCategory.HELP -> item {
                        LaunchedEffect(Unit) {
                            onSelectCategory(null)
                            onOpenHelp()
                        }
                    }
                    SettingsCategory.ABOUT -> item {
                        AboutSettingsSection()
                    }
                }
            }
        }
    }

    if (confirmResetAll) {
        AlertDialog(
            onDismissRequest = { confirmResetAll = false },
            title = { Text("Restaurar configurações padrão?") },
            text = { Text("Restaura tema AMOLED, acento Âmbar, estilos do player, Spectrum e preferências de biblioteca para o padrão 3.1. Suas músicas, playlists, favoritos e credenciais não serão apagados.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmResetAll = false
                    onResetSettingsToDefaults()
                }) { Text("Restaurar", color = colors.warning) }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetAll = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun AppearanceSettingsSection(
    settings: LumeSettings,
    onUpdate: ((LumeSettings) -> LumeSettings) -> Unit
) {
    val colors = LocalLumeColors.current

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Real-time Live Preview card reflecting every change immediately
        SettingsCard("Prévia em tempo real") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.background)
                    .border(1.dp, colors.divider, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LumeWordmark(showPlayerLabel = true, iconSize = 15.dp)
                    Text(
                        text = "${settings.miniPlayerStyle.label.substringBefore(" (")} • ${(settings.glassOpacity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                if (settings.isSpectrumActive) {
                    LumeSpectrum(
                        isPlaying = true,
                        allowRealAudioCapture = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(
                            RoundedCornerShape(
                                when (settings.miniPlayerStyle) {
                                    MiniPlayerStyle.FLOATING_GLASS -> 16.dp
                                    MiniPlayerStyle.COMPACT -> 12.dp
                                    MiniPlayerStyle.DOCKED_BAR -> 6.dp
                                }
                            )
                        )
                        .background(colors.glassTint.copy(alpha = settings.glassOpacity))
                        .border(1.dp, colors.divider, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Prévia do Mini-player", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                        Text(
                            "Now Playing: ${settings.nowPlayingStyle.label.substringBefore(" (")} • ${settings.libraryLayout.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(colors.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        SettingsCard("Tema do aplicativo") {
            ThemeMode.entries.forEach { mode ->
                SettingsChoiceRow(
                    title = mode.label,
                    selected = settings.themeMode == mode,
                    accent = colors.accent,
                    onClick = { onUpdate { it.copy(themeMode = mode) } }
                )
            }
        }

        SettingsCard("Cor de destaque") {
            AccentPreset.entries.forEach { preset ->
                SettingsChoiceRow(
                    title = preset.label,
                    selected = settings.accentPreset == preset,
                    accent = Color(preset.colorHex),
                    onClick = { onUpdate { it.copy(accentPreset = preset) } }
                )
            }
        }

        SettingsCard("Estilo do mini-player") {
            MiniPlayerStyle.entries.forEach { style ->
                SettingsChoiceRow(
                    title = style.label,
                    subtitle = style.description,
                    selected = settings.miniPlayerStyle == style,
                    accent = colors.accent,
                    onClick = { onUpdate { it.copy(miniPlayerStyle = style) } }
                )
            }
        }

        SettingsCard("Tela de reprodução (Now Playing)") {
            NowPlayingStyle.entries.forEach { style ->
                SettingsChoiceRow(
                    title = style.label,
                    subtitle = style.description,
                    selected = settings.nowPlayingStyle == style,
                    accent = colors.accent,
                    onClick = { onUpdate { it.copy(nowPlayingStyle = style) } }
                )
            }
        }

        SettingsCard("Layout da biblioteca") {
            LibraryLayout.entries.forEach { layout ->
                SettingsChoiceRow(
                    title = layout.label,
                    selected = settings.libraryLayout == layout,
                    accent = colors.accent,
                    onClick = { onUpdate { it.copy(libraryLayout = layout) } }
                )
            }
        }

        SettingsCard("Qualidade do Liquid Glass") {
            val effectiveQuality = LocalGlassQuality.current
            Text(
                text = "Perfil ativo neste aparelho: ${effectiveQuality.label}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.accent
            )
            GlassQuality.entries.forEach { quality ->
                SettingsChoiceRow(
                    title = quality.label,
                    subtitle = quality.description,
                    selected = settings.glassQuality == quality,
                    accent = colors.accent,
                    onClick = { onUpdate { it.copy(glassQuality = quality) } }
                )
            }
        }

        SettingsCard("Efeitos, movimento e tátil") {
            SettingsSwitchRow(
                title = "Animações da interface",
                subtitle = "Transições, iluminação ambiente e microinterações",
                checked = settings.animationsEnabled,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(animationsEnabled = v) } }
            )
            SettingsSwitchRow(
                title = "Feedback tátil (vibração)",
                subtitle = "Pulso sutil ao trocar abas, favoritar e acionar controles",
                checked = settings.hapticsEnabled,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(hapticsEnabled = v) } }
            )
            SettingsSwitchRow(
                title = "Exibir capas de álbuns",
                subtitle = "Desative para modo ultraleve com placeholder Lume",
                checked = settings.showArtwork,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(showArtwork = v) } }
            )
            Column {
                Text(
                    "Opacidade do vidro flutuante (${(settings.glassOpacity * 100).toInt()}%)",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Text(
                    text = if (settings.glassOpacity >= 0.96f) "Modo sólido (menor uso de GPU)" else "Translúcido com blur contextual",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Slider(
                    value = settings.glassOpacity,
                    onValueChange = { v -> onUpdate { it.copy(glassOpacity = v) } },
                    valueRange = 0.45f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                )
            }
        }
    }
}

@Composable
private fun SpectrumSettingsSection(
    settings: LumeSettings,
    onUpdate: ((LumeSettings) -> LumeSettings) -> Unit
) {
    val colors = LocalLumeColors.current
    val signalSource by AudioSpectrumEngine.signalSource.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Prévia e estado do sinal") {
            Text(
                text = "Fonte atual: ${signalSource.label}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.accent
            )
            Text(
                text = "Durante áudio local Media3 usa Visualizer quando permitido pelo aparelho; caso contrário ou em fontes externas usa modo estimado sem capturar áudio de outros apps.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.background)
                    .border(1.dp, colors.divider, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                if (settings.isSpectrumActive) {
                    LumeSpectrum(
                        isPlaying = true,
                        allowRealAudioCapture = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = "Spectrum desativado",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }

        SettingsCard("Estilo e sensibilidade") {
            SettingsSwitchRow(
                title = "Ativar Spectrum global",
                subtitle = "Exibe a visualização nas telas escolhidas abaixo",
                checked = settings.spectrumEnabled,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(spectrumEnabled = v) } }
            )
            HorizontalDivider(color = colors.divider)
            SpectrumStyle.entries.forEach { style ->
                SettingsChoiceRow(
                    title = style.label,
                    selected = settings.spectrumStyle == style,
                    accent = colors.accent,
                    onClick = {
                        onUpdate {
                            it.copy(
                                spectrumStyle = style,
                                spectrumEnabled = style != SpectrumStyle.OFF
                            )
                        }
                    }
                )
            }
            HorizontalDivider(color = colors.divider)
            Column {
                Text("Intensidade (${(settings.spectrumIntensity * 100).toInt()}%)", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Slider(
                    value = settings.spectrumIntensity,
                    onValueChange = { v -> onUpdate { it.copy(spectrumIntensity = v) } },
                    valueRange = 0.30f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                )
            }
            Column {
                Text("Altura (${settings.spectrumHeightDp} dp)", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Slider(
                    value = settings.spectrumHeightDp.toFloat(),
                    onValueChange = { v -> onUpdate { it.copy(spectrumHeightDp = v.toInt()) } },
                    valueRange = 18f..48f,
                    steps = 5,
                    colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                )
            }
        }

        SettingsCard("Onde exibir o Spectrum") {
            SettingsSwitchRow("Início (Home)", "Faixa atmosférica discreta no topo", settings.spectrumShowInHome, colors.accent) { v ->
                onUpdate { it.copy(spectrumShowInHome = v) }
            }
            SettingsSwitchRow("Biblioteca", "Acima dos filtros de biblioteca", settings.spectrumShowInLibrary, colors.accent) { v ->
                onUpdate { it.copy(spectrumShowInLibrary = v) }
            }
            SettingsSwitchRow("Busca", "No cabeçalho da tela de busca", settings.spectrumShowInSearch, colors.accent) { v ->
                onUpdate { it.copy(spectrumShowInSearch = v) }
            }
            SettingsSwitchRow("Spotify", "Na aba de integração Spotify", settings.spectrumShowInSpotify, colors.accent) { v ->
                onUpdate { it.copy(spectrumShowInSpotify = v) }
            }
            SettingsSwitchRow("YouTube Music", "Na aba de integração YouTube Music", settings.spectrumShowInYouTubeMusic, colors.accent) { v ->
                onUpdate { it.copy(spectrumShowInYouTubeMusic = v) }
            }
            SettingsSwitchRow("Tocando agora (Now Playing)", "Entre metadados e scrubber", settings.spectrumShowInNowPlaying, colors.accent) { v ->
                onUpdate { it.copy(spectrumShowInNowPlaying = v) }
            }
        }
    }
}

@Composable
private fun PlaybackSettingsSection(
    settings: LumeSettings,
    sleepTimerRemainingMs: Long?,
    onUpdate: ((LumeSettings) -> LumeSettings) -> Unit,
    onScheduleSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onOpenSystemNotifications: () -> Unit
) {
    val colors = LocalLumeColors.current

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Motor local (Media3 / ExoPlayer)") {
            SettingsSwitchRow(
                title = "Reprodução automática da fila",
                subtitle = "Avança automaticamente para a próxima faixa local ao terminar",
                checked = settings.autoPlay,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(autoPlay = v) } }
            )
            SettingsSwitchRow(
                title = "Retomar última sessão",
                subtitle = "Restaura a última música e posição ao reabrir o aplicativo",
                checked = settings.resumeLastPlayback,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(resumeLastPlayback = v) } }
            )
            SettingsSwitchRow(
                title = "Normalização de volume (Local)",
                subtitle = "Aplica LoudnessEnhancer (+3,5 dB) apenas em músicas locais",
                checked = settings.volumeNormalization,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(volumeNormalization = v) } }
            )
            SettingsSwitchRow(
                title = "Reprodução em segundo plano",
                subtitle = "Mantém o MediaSessionService tocando ao sair do Lume",
                checked = settings.backgroundPlayback,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(backgroundPlayback = v) } }
            )
            SettingsSwitchRow(
                title = "Live Updates (Android 16+)",
                subtitle = "Progresso promovido na Now Bar / barra de status em API 36+",
                checked = settings.liveUpdatesEnabled,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(liveUpdatesEnabled = v) } }
            )
        }

        SettingsCard("Crossfade (músicas locais)") {
            Text(
                text = if (settings.crossfadeDurationSec == 0) "Desativado (Gapless ativo)" else "${settings.crossfadeDurationSec} segundos",
                style = MaterialTheme.typography.titleSmall,
                color = colors.accent
            )
            Slider(
                value = settings.crossfadeDurationSec.toFloat(),
                onValueChange = { v -> onUpdate { it.copy(crossfadeDurationSec = v.toInt()) } },
                valueRange = 0f..12f,
                steps = 11,
                colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
            )
            Text(
                text = "Transição de volume entre faixas locais. Em 0s o ExoPlayer mantém reprodução contínua (gapless).",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        SettingsCard("Temporizador (Sleep Timer)") {
            if (sleepTimerRemainingMs != null) {
                Text(
                    text = "Ativo • pausa em ${formatDurationMs(sleepTimerRemainingMs)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.success
                )
                OutlinedButton(onClick = onCancelSleepTimer, modifier = Modifier.fillMaxWidth()) {
                    Text("Cancelar temporizador")
                }
            } else {
                Text(
                    text = "Duração padrão do atalho no Now Playing: ${settings.defaultSleepTimerMinutes} min",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15, 30, 45, 60).forEach { mins ->
                        OutlinedButton(
                            onClick = {
                                onUpdate { it.copy(defaultSleepTimerMinutes = mins) }
                                onScheduleSleepTimer(mins)
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                        ) {
                            Text("${mins}m", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        SettingsCard("Fones de ouvido e notificações") {
            HeadsetDisconnectAction.entries.forEach { action ->
                SettingsChoiceRow(
                    title = "Ao desconectar fones: ${action.label}",
                    selected = settings.onHeadsetDisconnect == action,
                    accent = colors.accent,
                    onClick = { onUpdate { it.copy(onHeadsetDisconnect = action) } }
                )
            }
            OutlinedButton(onClick = onOpenSystemNotifications, modifier = Modifier.fillMaxWidth()) {
                Text("Gerenciar notificações no Android")
            }
        }
    }
}

@Composable
private fun LibrarySettingsSection(
    settings: LumeSettings,
    onUpdate: ((LumeSettings) -> LumeSettings) -> Unit,
    onRefreshLibrary: () -> Unit,
    onRestoreHiddenTracks: () -> Unit,
    onRestoreAllMetadata: () -> Unit
) {
    val colors = LocalLumeColors.current
    var folderInput by remember { mutableStateOf("") }
    var ignoreInput by remember { mutableStateOf("") }
    var confirmRestoreAll by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Atualização e filtros") {
            SettingsSwitchRow(
                title = "Atualização automática",
                subtitle = "Detecta novas músicas adicionadas ao aparelho",
                checked = settings.autoRefreshLibrary,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(autoRefreshLibrary = v) } }
            )
            SettingsSwitchRow(
                title = "Mostrar arquivos ocultos",
                subtitle = "Inclui pastas e arquivos iniciados com ponto (.)",
                checked = settings.showHiddenFiles,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(showHiddenFiles = v) }; onRefreshLibrary() }
            )
            SettingsSwitchRow(
                title = "Mostrar músicas duplicadas",
                subtitle = "Desative para ocultar faixas com mesmo título, artista e duração",
                checked = settings.showDuplicateTracks,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(showDuplicateTracks = v) } }
            )
            Column {
                Text(
                    "Ignorar arquivos menores que ${settings.minTrackDurationSec} segundos",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Slider(
                    value = settings.minTrackDurationSec.toFloat(),
                    onValueChange = { v -> onUpdate { it.copy(minTrackDurationSec = v.toInt()) } },
                    onValueChangeFinished = onRefreshLibrary,
                    valueRange = 5f..60f,
                    steps = 10,
                    colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                )
            }
            Button(
                onClick = onRefreshLibrary,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Atualizar biblioteca agora")
            }
        }

        SettingsCard("Aba inicial da Biblioteca e ordenação") {
            LibrarySection.entries.forEach { sec ->
                SettingsChoiceRow(
                    title = "Abrir em: ${sec.label}",
                    selected = settings.defaultLibrarySectionName == sec.name,
                    accent = colors.accent,
                    onClick = { onUpdate { it.copy(defaultLibrarySectionName = sec.name) } }
                )
            }
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(vertical = 4.dp))
            SortOption.entries.forEach { option ->
                SettingsChoiceRow(
                    title = "Ordenar por: ${option.label}",
                    selected = settings.defaultSortOption == option,
                    accent = colors.accent,
                    onClick = { onUpdate { it.copy(defaultSortOptionName = option.name) } }
                )
            }
        }

        SettingsCard("Pastas monitoradas e ignoradas") {
            Text(
                text = if (settings.monitoredFolders.isEmpty()) "Monitorando todas as pastas de áudio" else "Monitoradas: ${settings.monitoredFolders.joinToString()}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = folderInput,
                    onValueChange = { folderInput = it },
                    placeholder = { Text("Ex: Music/FLAC") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val clean = folderInput.trim()
                        if (clean.isNotEmpty()) {
                            onUpdate { it.copy(monitoredFolders = (it.monitoredFolders + clean).distinct()) }
                            folderInput = ""
                            onRefreshLibrary()
                        }
                    }
                ) { Text("Incluir") }
            }
            if (settings.monitoredFolders.isNotEmpty()) {
                TextButton(onClick = {
                    onUpdate { it.copy(monitoredFolders = emptyList()) }
                    onRefreshLibrary()
                }) { Text("Monitorar todas novamente") }
            }

            HorizontalDivider(color = colors.divider)

            Text(
                text = "Ignoradas: ${settings.ignoredFolders.joinToString().ifBlank { "Nenhuma" }}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = ignoreInput,
                    onValueChange = { ignoreInput = it },
                    placeholder = { Text("Ex: Recordings") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val clean = ignoreInput.trim()
                        if (clean.isNotEmpty()) {
                            onUpdate { it.copy(ignoredFolders = (it.ignoredFolders + clean).distinct()) }
                            ignoreInput = ""
                            onRefreshLibrary()
                        }
                    }
                ) { Text("Ignorar") }
            }
        }

        SettingsCard("Metadados e faixas ocultas") {
            OutlinedButton(onClick = onRestoreHiddenTracks, modifier = Modifier.fillMaxWidth()) {
                Text("Reexibir músicas ocultas")
            }
            OutlinedButton(
                onClick = { confirmRestoreAll = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Restaurar todos os metadados originais", color = colors.warning)
            }
        }
    }

    if (confirmRestoreAll) {
        AlertDialog(
            onDismissRequest = { confirmRestoreAll = false },
            title = { Text("Restaurar informações originais?") },
            text = { Text("Remove todas as edições de metadados e capas personalizadas do banco do Lume, voltando aos dados dos arquivos.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestoreAll = false
                    onRestoreAllMetadata()
                }) { Text("Restaurar", color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestoreAll = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun ServicesSettingsSection(
    settings: LumeSettings,
    spotifyStatus: SpotifyConnectionStatus,
    youtubeStatus: YouTubeMusicEnvironmentStatus,
    credentialStatus: ServiceCredentialStatus,
    apiTestResults: Map<String, String>,
    isTestingApi: Boolean,
    hasAudioPermission: Boolean,
    hasGoogleCseConfigured: Boolean,
    onUpdate: ((LumeSettings) -> LumeSettings) -> Unit,
    onOpenSpotifyApp: () -> Unit,
    onConnectSpotify: () -> Unit,
    onReconnectSpotify: () -> Unit,
    onDisconnectSpotify: () -> Unit,
    onOpenYouTubeMusicApp: () -> Unit,
    onSaveSecret: (String, String) -> Boolean,
    onRemoveSecret: (String, String) -> Unit,
    onTestSpotify: () -> Unit,
    onTestYouTube: () -> Unit,
    onTestGoogleCse: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onNotify: (String) -> Unit
) {
    val colors = LocalLumeColors.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var spotifyClientId by remember { mutableStateOf("") }
    // Client ID is a public OAuth 2.0 PKCE identifier (RFC 7636); default visible so paste errors are caught immediately.
    var showSpotifyKey by remember { mutableStateOf(true) }

    var youtubeApiKey by remember { mutableStateOf("") }
    var showYoutubeKey by remember { mutableStateOf(false) }

    var googleApiKey by remember { mutableStateOf("") }
    var showGoogleKey by remember { mutableStateOf(false) }
    var googleCx by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. SPOTIFY
        SettingsCard("Spotify (OAuth 2.0 PKCE + Web API)") {
            val spPreview = credentialStatus.spotifyClientIdPreview.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            CredentialStatusBadge(
                configured = credentialStatus.hasSpotifyClientId,
                detail = when {
                    spotifyStatus.isOAuthAuthenticated -> "Client ID salvo$spPreview • Conta OAuth conectada"
                    credentialStatus.hasSpotifyClientId -> "Client ID salvo$spPreview • Falta conectar conta OAuth"
                    else -> "Client ID pendente"
                }
            )
            Text(
                text = "1. Em developer.spotify.com/dashboard, abra seu app e cadastre o Redirect URI exato abaixo.\n" +
                    "2. Cole o Client ID (32 caracteres) e toque em Salvar.\n" +
                    "3. Toque em Conectar OAuth para autorizar sua conta e carregar playlists.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceRaised)
                    .border(1.dp, colors.divider, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Redirect URI (obrigatório no Dashboard)",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    Text(
                        text = SpotifyOAuthPkce.REDIRECT_URI,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(SpotifyOAuthPkce.REDIRECT_URI))
                        onNotify("Redirect URI copiado: ${SpotifyOAuthPkce.REDIRECT_URI}")
                    }
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copiar")
                }
            }

            OutlinedTextField(
                value = spotifyClientId,
                onValueChange = { spotifyClientId = it },
                label = {
                    Text(
                        if (credentialStatus.hasSpotifyClientId) {
                            "Substituir Spotify Client ID$spPreview"
                        } else {
                            "Cole seu Spotify Client ID (32 caracteres)"
                        }
                    )
                },
                visualTransformation = if (showSpotifyKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showSpotifyKey = !showSpotifyKey }) {
                        Icon(
                            if (showSpotifyKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Mostrar ou ocultar"
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (spotifyClientId.isNotBlank()) {
                    Button(
                        onClick = {
                            if (onSaveSecret(SecureTokenStore.KEY_SPOTIFY_CLIENT_ID, spotifyClientId)) {
                                spotifyClientId = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Salvar Client ID")
                    }
                    OutlinedButton(
                        onClick = {
                            if (onSaveSecret(SecureTokenStore.KEY_SPOTIFY_CLIENT_ID, spotifyClientId)) {
                                spotifyClientId = ""
                                onConnectSpotify()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Salvar e conectar")
                    }
                } else {
                    Button(
                        onClick = onConnectSpotify,
                        enabled = credentialStatus.hasSpotifyClientId,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (spotifyStatus.isOAuthAuthenticated) "Reconectar OAuth" else "Conectar OAuth")
                    }
                    OutlinedButton(
                        onClick = onTestSpotify,
                        enabled = !isTestingApi,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isTestingApi) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp), color = colors.accent)
                        } else {
                            Text("Validar")
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onReconnectSpotify, modifier = Modifier.weight(1f)) { Text("Renovar") }
                OutlinedButton(onClick = onOpenSpotifyApp, modifier = Modifier.weight(1f)) { Text("Abrir app") }
            }
            if (credentialStatus.hasSpotifyClientId || spotifyStatus.isOAuthAuthenticated) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (spotifyStatus.isOAuthAuthenticated) {
                        OutlinedButton(onClick = onDisconnectSpotify, modifier = Modifier.weight(1f)) {
                            Text("Sair OAuth", color = colors.error)
                        }
                    }
                    if (credentialStatus.hasSpotifyClientId) {
                        OutlinedButton(
                            onClick = { onRemoveSecret(SecureTokenStore.KEY_SPOTIFY_CLIENT_ID, "Spotify Client ID") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.error, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Remover ID", color = colors.error)
                        }
                    }
                }
            }
            apiTestResults["spotify"]?.let { DiagnosticFeedbackBox(it) }
        }

        // 2. YOUTUBE DATA API V3
        SettingsCard("YouTube Music (Data API v3 + App Links)") {
            val ytPreview = credentialStatus.youtubeApiKeyPreview.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            CredentialStatusBadge(
                configured = credentialStatus.hasYouTubeApiKey,
                detail = if (credentialStatus.hasYouTubeApiKey) "API Key salva$ytPreview • Listagem de playlists ativa"
                else "Opcional • Necessária para listar faixas de playlists"
            )
            Text(
                text = "Como obter: no Google Cloud Console ative 'YouTube Data API v3', crie uma Chave de API (API Key) e cole abaixo. A reprodução das faixas abre no app oficial do YouTube Music.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            ExternalOpenBehavior.entries.forEach { behavior ->
                SettingsChoiceRow(
                    title = "Abertura: ${behavior.label}",
                    selected = settings.youtubeOpenBehavior == behavior,
                    accent = colors.accent,
                    onClick = { onUpdate { it.copy(youtubeOpenBehavior = behavior) } }
                )
            }
            OutlinedTextField(
                value = youtubeApiKey,
                onValueChange = { youtubeApiKey = it },
                label = { Text(if (credentialStatus.hasYouTubeApiKey) "Substituir YouTube Data API v3 Key$ytPreview" else "YouTube Data API v3 Key") },
                visualTransformation = if (showYoutubeKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showYoutubeKey = !showYoutubeKey }) {
                        Icon(
                            if (showYoutubeKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Mostrar ou ocultar"
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (youtubeApiKey.isNotBlank()) {
                            if (onSaveSecret(SecureTokenStore.KEY_YOUTUBE_API_KEY, youtubeApiKey)) {
                                youtubeApiKey = ""
                            }
                        }
                    },
                    enabled = youtubeApiKey.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    modifier = Modifier.weight(1f)
                ) { Text("Salvar chave") }
                OutlinedButton(
                    onClick = onTestYouTube,
                    enabled = !isTestingApi,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isTestingApi) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp), color = colors.accent)
                    } else {
                        Text("Testar chave")
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenYouTubeMusicApp, modifier = Modifier.weight(1f)) { Text("Abrir YT Music") }
                if (credentialStatus.hasYouTubeApiKey) {
                    OutlinedButton(
                        onClick = { onRemoveSecret(SecureTokenStore.KEY_YOUTUBE_API_KEY, "YouTube API Key") },
                        modifier = Modifier.weight(1f)
                    ) { Text("Remover chave", color = colors.error) }
                }
            }
            apiTestResults["youtube"]?.let { DiagnosticFeedbackBox(it) }
        }

        // 3. GOOGLE PROGRAMMABLE SEARCH (CSE)
        SettingsCard("Google Imagens (Programmable Search / CSE)") {
            val cseSummary = buildString {
                if (credentialStatus.hasGoogleCseApiKey) append("Key ${credentialStatus.googleCseApiKeyPreview}")
                if (credentialStatus.hasGoogleCseCx) {
                    if (isNotEmpty()) append(" • ")
                    append("CX ${credentialStatus.googleCseCxPreview}")
                }
            }
            CredentialStatusBadge(
                configured = hasGoogleCseConfigured,
                detail = if (hasGoogleCseConfigured) "Configurado ($cseSummary)"
                else "Opcional • iTunes e Cover Art Archive já funcionam sem chave"
            )
            Text(
                text = "Como obter: crie um mecanismo em programmablesearchengine.google.com com 'Pesquisa de imagens' ativada para pegar o ID (cx), e ative 'Custom Search API' no Google Cloud para a API Key (cota gratuita de 100 consultas/dia).",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            OutlinedTextField(
                value = googleApiKey,
                onValueChange = { googleApiKey = it },
                label = { Text(if (credentialStatus.hasGoogleCseApiKey) "Substituir Google CSE API Key" else "Google CSE API Key") },
                visualTransformation = if (showGoogleKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showGoogleKey = !showGoogleKey }) {
                        Icon(
                            if (showGoogleKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Mostrar ou ocultar"
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = googleCx,
                onValueChange = { googleCx = it },
                label = { Text(if (credentialStatus.hasGoogleCseCx) "Substituir Search Engine ID (cx)" else "Search Engine ID (cx)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (googleApiKey.isNotBlank() && onSaveSecret(SecureTokenStore.KEY_GOOGLE_CSE_API_KEY, googleApiKey)) {
                            googleApiKey = ""
                        }
                        if (googleCx.isNotBlank() && onSaveSecret(SecureTokenStore.KEY_GOOGLE_CSE_CX, googleCx)) {
                            googleCx = ""
                        }
                    },
                    enabled = googleApiKey.isNotBlank() || googleCx.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    modifier = Modifier.weight(1f)
                ) { Text("Salvar CSE") }
                OutlinedButton(
                    onClick = onTestGoogleCse,
                    enabled = !isTestingApi,
                    modifier = Modifier.weight(1f)
                ) { Text("Testar CSE") }
            }
            if (credentialStatus.hasGoogleCseApiKey || credentialStatus.hasGoogleCseCx) {
                OutlinedButton(
                    onClick = {
                        onRemoveSecret(SecureTokenStore.KEY_GOOGLE_CSE_API_KEY, "Google CSE Key")
                        onRemoveSecret(SecureTokenStore.KEY_GOOGLE_CSE_CX, "Google CSE CX")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Remover credenciais Google CSE", color = colors.error) }
            }
            apiTestResults["google_cse"]?.let { DiagnosticFeedbackBox(it) }
        }

        SettingsCard("Biblioteca local") {
            Text(
                text = "Permissão de áudio local: ${if (hasAudioPermission) "Concedida" else "Pendente"}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
            OutlinedButton(onClick = onOpenSystemSettings, modifier = Modifier.fillMaxWidth()) {
                Text("Gerenciar permissões no Android")
            }
        }
    }
}

@Composable
private fun CredentialStatusBadge(configured: Boolean, detail: String) {
    val colors = LocalLumeColors.current
    val tint = if (configured) colors.success else colors.warning
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(tint)
        )
        Text(detail, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
private fun DiagnosticFeedbackBox(message: String) {
    val colors = LocalLumeColors.current
    val tint = when {
        message.startsWith("OK") -> colors.success
        message.startsWith("Erro") ||
            message.startsWith("Falha") ||
            message.startsWith("Acesso negado") ||
            message.startsWith("Spotify recusou") -> colors.error
        else -> colors.warning
    }
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = tint,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
private fun StorageSettingsSection(
    storageUsage: StorageUsageSnapshot,
    onClearImageCache: () -> Unit,
    onClearTempCache: () -> Unit,
    onClearCustomCovers: () -> Unit
) {
    val colors = LocalLumeColors.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Uso de espaço do Lume") {
            StorageStatRow("Espaço total do aplicativo", StorageManagerHelper.formatBytes(storageUsage.totalAppBytes))
            StorageStatRow("Cache de imagens (Coil)", StorageManagerHelper.formatBytes(storageUsage.imageCacheBytes))
            StorageStatRow("Capas personalizadas (${storageUsage.customCoversCount})", StorageManagerHelper.formatBytes(storageUsage.customCoversBytes))
            StorageStatRow("Imagens de artistas (${storageUsage.artistImagesCount})", StorageManagerHelper.formatBytes(storageUsage.artistImagesBytes))
            StorageStatRow("Backups de segurança de tags (${storageUsage.tagBackupsCount})", StorageManagerHelper.formatBytes(storageUsage.tagBackupsBytes))
            StorageStatRow("Arquivos temporários", StorageManagerHelper.formatBytes(storageUsage.tempFilesBytes))
            StorageStatRow("Banco de dados local", StorageManagerHelper.formatBytes(storageUsage.databaseBytes))
            HorizontalDivider(color = colors.divider)
            StorageStatRow("Espaço livre no aparelho", StorageManagerHelper.formatBytes(storageUsage.availableDeviceBytes), highlight = colors.accent)
        }

        SettingsCard("Limpeza segura") {
            Text(
                text = "Seus arquivos musicais originais NUNCA são apagados ao limpar caches.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.success
            )
            Button(
                onClick = onClearImageCache,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Limpar cache de imagens")
            }
            OutlinedButton(onClick = onClearTempCache, modifier = Modifier.fillMaxWidth()) {
                Text("Limpar cache temporário")
            }
            OutlinedButton(onClick = onClearCustomCovers, modifier = Modifier.fillMaxWidth()) {
                Text("Limpar capas personalizadas em cache", color = colors.warning)
            }
        }
    }
}

@Composable
private fun PrivacySettingsSection(
    settings: LumeSettings,
    isKeystoreBacked: Boolean,
    onUpdate: ((LumeSettings) -> LumeSettings) -> Unit,
    onClearHistory: () -> Unit,
    onClearRecentSearches: () -> Unit,
    onResetPrivacy: () -> Unit,
    onOpenSystemSettings: () -> Unit
) {
    val colors = LocalLumeColors.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Segurança de credenciais") {
            Text(
                text = if (isKeystoreBacked) {
                    "Android Keystore (AES-256-GCM) ativo: tokens OAuth e API Keys nunca são gravados em texto puro."
                } else {
                    "Android Keystore indisponível neste momento. Tokens e API Keys exigem Keystore ativo; apenas IDs públicos (como Client ID) usam armazenamento privado do app."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isKeystoreBacked) colors.success else colors.warning
            )
        }

        SettingsCard("Histórico e pesquisas") {
            SettingsSwitchRow(
                title = "Salvar histórico de reprodução",
                subtitle = "Usado para 'Recentes' e 'Mais tocadas'",
                checked = settings.savePlaybackHistory,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(savePlaybackHistory = v) } }
            )
            SettingsSwitchRow(
                title = "Salvar pesquisas recentes",
                subtitle = "Exibe sugestões locais na aba Busca",
                checked = settings.saveRecentSearches,
                accent = colors.accent,
                onCheckedChange = { v -> onUpdate { it.copy(saveRecentSearches = v) } }
            )
            OutlinedButton(onClick = onClearHistory, modifier = Modifier.fillMaxWidth()) {
                Text("Limpar histórico de reprodução")
            }
            OutlinedButton(onClick = onClearRecentSearches, modifier = Modifier.fillMaxWidth()) {
                Text("Limpar pesquisas recentes")
            }
            OutlinedButton(onClick = onResetPrivacy, modifier = Modifier.fillMaxWidth()) {
                Text("Restaurar configurações de privacidade")
            }
        }

        SettingsCard("Permissões") {
            Text(
                text = "O Lume não envia sua biblioteca local nem telemetria a servidores próprios.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            OutlinedButton(onClick = onOpenSystemSettings, modifier = Modifier.fillMaxWidth()) {
                Text("Gerenciar permissões no Android")
            }
        }
    }
}

@Composable
private fun BackupSettingsSection(
    onExportBackup: (BackupOptions) -> Unit,
    onImportBackup: () -> Unit
) {
    val colors = LocalLumeColors.current
    var includePlaylists by remember { mutableStateOf(true) }
    var includeFavorites by remember { mutableStateOf(true) }
    var includeHistory by remember { mutableStateOf(false) }
    var includeMetadata by remember { mutableStateOf(true) }
    var includeCovers by remember { mutableStateOf(true) }
    var includeSettings by remember { mutableStateOf(true) }
    var includeYtLinks by remember { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Conteúdo do backup (lume_backup_v3.json)") {
            BackupCheckbox("Playlists locais", includePlaylists) { includePlaylists = it }
            BackupCheckbox("Favoritos", includeFavorites) { includeFavorites = it }
            BackupCheckbox("Histórico de reprodução (opcional)", includeHistory) { includeHistory = it }
            BackupCheckbox("Metadados personalizados", includeMetadata) { includeMetadata = it }
            BackupCheckbox("Capas personalizadas", includeCovers) { includeCovers = it }
            BackupCheckbox("Links do YouTube Music", includeYtLinks) { includeYtLinks = it }
            BackupCheckbox("Preferências e personalização", includeSettings) { includeSettings = it }

            Spacer(Modifier.height(6.dp))
            Button(
                onClick = {
                    onExportBackup(
                        BackupOptions(
                            includePlaylists = includePlaylists,
                            includeFavorites = includeFavorites,
                            includeHistory = includeHistory,
                            includeMetadataOverrides = includeMetadata,
                            includeCustomCovers = includeCovers,
                            includeSettings = includeSettings,
                            includeYouTubeLinks = includeYtLinks
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Exportar backup (.json)")
            }
            OutlinedButton(onClick = onImportBackup, modifier = Modifier.fillMaxWidth()) {
                Text("Importar e restaurar backup")
            }
        }
    }
}

@Composable
private fun AboutSettingsSection() {
    val context = LocalContext.current
    val colors = LocalLumeColors.current
    var modalTitle by remember { mutableStateOf<String?>(null) }
    var modalBody by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Lume Player") {
            LumeWordmark(showPlayerLabel = true, iconSize = 20.dp)
            Spacer(Modifier.height(4.dp))
            StorageStatRow("Versão do aplicativo", BuildConfig.VERSION_NAME, highlight = colors.accent)
            StorageStatRow("Build", BuildConfig.VERSION_CODE.toString())
            Text(
                text = "Kotlin + Jetpack Compose + Media3. Offline-first, personalizável e transparente sobre capacidades reais de cada serviço.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        SettingsCard("Documentação e suporte") {
            OutlinedButton(
                onClick = {
                    modalTitle = "Licenças de código aberto"
                    modalBody = "Jetpack Compose (Apache 2.0)\nAndroidX Media3 / ExoPlayer (Apache 2.0)\nRoom Persistence Library (Apache 2.0)\nCoil 3 (Apache 2.0)\nHaze Liquid Glass (Apache 2.0)\nOkHttp (Apache 2.0)\nKotlinx Serialization & Coroutines (Apache 2.0)"
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Licenças de código aberto") }

            OutlinedButton(
                onClick = {
                    modalTitle = "Política de privacidade"
                    modalBody = "O Lume processa sua biblioteca local inteiramente no aparelho. Credenciais opcionais (Spotify, Google CSE, YouTube Data API) são criptografadas com Android Keystore (AES-256-GCM) e nunca exportadas em backups."
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Política de privacidade") }

            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/multiseada2/lume-player"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Repositório no GitHub") }

            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Feedback — Lume Player ${BuildConfig.VERSION_NAME}")
                        putExtra(Intent.EXTRA_TEXT, "Lume Player ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})\n\nMeu feedback:\n")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(Intent.createChooser(intent, "Enviar feedback")) }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Enviar feedback") }
        }
    }

    if (modalTitle != null) {
        AlertDialog(
            onDismissRequest = { modalTitle = null },
            title = { Text(modalTitle!!) },
            text = { Text(modalBody, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { modalTitle = null }) { Text("Fechar") }
            }
        )
    }
}

@Composable
private fun SettingsCard(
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
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
        content()
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalLumeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent)
        )
    }
}

@Composable
private fun SettingsChoiceRow(
    title: String,
    selected: Boolean,
    accent: Color,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    val colors = LocalLumeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(if (selected) accent else Color.Transparent)
                .border(2.dp, if (selected) accent else colors.textMuted, CircleShape)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = colors.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun StorageStatRow(
    label: String,
    value: String,
    highlight: Color? = null
) {
    val colors = LocalLumeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = highlight ?: colors.textPrimary
        )
    }
}

@Composable
private fun BackupCheckbox(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalLumeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
    }
}
