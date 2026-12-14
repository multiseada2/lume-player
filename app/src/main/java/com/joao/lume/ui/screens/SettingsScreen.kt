package com.joao.lume.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.joao.lume.BuildConfig
import com.joao.lume.data.backup.BackupOptions
import com.joao.lume.data.settings.AccentPreset
import com.joao.lume.data.settings.ExternalOpenBehavior
import com.joao.lume.data.settings.HeadsetConnectAction
import com.joao.lume.data.settings.HeadsetDisconnectAction
import com.joao.lume.data.settings.LibraryLayout
import com.joao.lume.data.settings.LumeSettings
import com.joao.lume.data.settings.MediaButtonAction
import com.joao.lume.data.settings.MiniPlayerStyle
import com.joao.lume.data.settings.NowPlayingStyle
import com.joao.lume.data.settings.StorageManagerHelper
import com.joao.lume.data.settings.StorageUsageSnapshot
import com.joao.lume.data.settings.ThemeMode
import com.joao.lume.data.youtube.YouTubeMusicEnvironmentStatus
import com.joao.lume.domain.model.SortOption
import com.joao.lume.spotify.SpotifyConnectionStatus
import com.joao.lume.ui.components.formatDurationMs
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LumePalette

enum class SettingsCategory(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
) {
    APPEARANCE("Aparência e personalização", "Tema, cor de destaque, vidro, layout e capas", Icons.Rounded.Palette),
    PLAYBACK("Reprodução", "Crossfade, gapless, normalização, sleep timer e fones", Icons.Rounded.PlayCircle),
    LIBRARY("Biblioteca", "Pastas, filtros, duplicadas, ordenação e metadados", Icons.Rounded.Folder),
    SERVICES("Serviços e integrações", "Spotify, YouTube Music, Google Imagens e local", Icons.Rounded.Hub),
    STORAGE("Armazenamento e cache", "Espaço usado, cache de capas e arquivos temporários", Icons.Rounded.Storage),
    PRIVACY("Privacidade e segurança", "Permissões, histórico, pesquisas e criptografia", Icons.Rounded.Security),
    BACKUP("Backup e restauração", "Exportar e importar playlists, capas e preferências", Icons.Rounded.Backup),
    ABOUT("Sobre o Lume", "Versão, créditos, licenças, privacidade e suporte", Icons.Rounded.Info)
}

@Composable
fun SettingsScreen(
    settings: LumeSettings,
    storageUsage: StorageUsageSnapshot,
    spotifyStatus: SpotifyConnectionStatus,
    youtubeStatus: YouTubeMusicEnvironmentStatus,
    sleepTimerRemainingMs: Long?,
    isKeystoreBacked: Boolean,
    hasAudioPermission: Boolean,
    hasGoogleCseConfigured: Boolean,
    onClose: () -> Unit,
    onUpdateSettings: ((LumeSettings) -> LumeSettings) -> Unit,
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
    onSaveEncryptedSecret: (key: String, value: String) -> Unit,
    onClearHistory: () -> Unit,
    onClearRecentSearches: () -> Unit,
    onResetPrivacy: () -> Unit,
    onOpenAppSystemSettings: () -> Unit,
    onExportBackup: (BackupOptions) -> Unit,
    onImportBackup: () -> Unit
) {
    var activeCategory by remember { mutableStateOf<SettingsCategory?>(null) }

    BackHandler {
        if (activeCategory != null) {
            activeCategory = null
        } else {
            onClose()
        }
    }

    LaunchedEffect(activeCategory) {
        if (activeCategory == SettingsCategory.STORAGE) {
            onRefreshStorage()
        }
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val accent = LocalDynamicPalette.current.accent

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = topInset)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (activeCategory != null) activeCategory = null else onClose()
                }
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeCategory?.title ?: "Configurações",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = activeCategory?.subtitle ?: "Central de personalização e controle do Lume 3.0",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalDivider(color = LumePalette.Hairline)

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
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, LumePalette.Hairline, RoundedCornerShape(18.dp))
                                .clickable { activeCategory = category }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(category.icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(category.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    category.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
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
                when (activeCategory!!) {
                    SettingsCategory.APPEARANCE -> item {
                        AppearanceSettingsSection(settings = settings, accent = accent, onUpdate = onUpdateSettings)
                    }
                    SettingsCategory.PLAYBACK -> item {
                        PlaybackSettingsSection(
                            settings = settings,
                            accent = accent,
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
                            accent = accent,
                            onUpdate = onUpdateSettings,
                            onRefreshLibrary = onRefreshLibrary,
                            onRestoreHiddenTracks = onRestoreHiddenTracks,
                            onRestoreAllMetadata = onRestoreAllMetadata
                        )
                    }
                    SettingsCategory.SERVICES -> item {
                        ServicesSettingsSection(
                            settings = settings,
                            accent = accent,
                            spotifyStatus = spotifyStatus,
                            youtubeStatus = youtubeStatus,
                            hasAudioPermission = hasAudioPermission,
                            hasGoogleCseConfigured = hasGoogleCseConfigured,
                            onUpdate = onUpdateSettings,
                            onOpenSpotifyApp = onOpenSpotifyApp,
                            onConnectSpotify = onConnectSpotify,
                            onReconnectSpotify = onReconnectSpotify,
                            onDisconnectSpotify = onDisconnectSpotify,
                            onOpenYouTubeMusicApp = onOpenYouTubeMusicApp,
                            onSaveSecret = onSaveEncryptedSecret,
                            onOpenSystemSettings = onOpenAppSystemSettings
                        )
                    }
                    SettingsCategory.STORAGE -> item {
                        StorageSettingsSection(
                            storageUsage = storageUsage,
                            accent = accent,
                            onClearImageCache = onClearImageCache,
                            onClearTempCache = onClearTempCache,
                            onClearCustomCovers = onClearCustomCovers
                        )
                    }
                    SettingsCategory.PRIVACY -> item {
                        PrivacySettingsSection(
                            settings = settings,
                            accent = accent,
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
                            accent = accent,
                            onExportBackup = onExportBackup,
                            onImportBackup = onImportBackup
                        )
                    }
                    SettingsCategory.ABOUT -> item {
                        AboutSettingsSection(accent = accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceSettingsSection(
    settings: LumeSettings,
    accent: Color,
    onUpdate: ((LumeSettings) -> LumeSettings) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Tema do aplicativo") {
            ThemeMode.entries.forEach { mode ->
                SettingsChoiceRow(
                    title = mode.label,
                    selected = settings.themeMode == mode,
                    accent = accent,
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

        SettingsCard("Estilo do mini player") {
            MiniPlayerStyle.entries.forEach { style ->
                SettingsChoiceRow(
                    title = style.label,
                    selected = settings.miniPlayerStyle == style,
                    accent = accent,
                    onClick = { onUpdate { it.copy(miniPlayerStyle = style) } }
                )
            }
        }

        SettingsCard("Tela de reprodução e biblioteca") {
            NowPlayingStyle.entries.forEach { style ->
                SettingsChoiceRow(
                    title = "Player: ${style.label}",
                    selected = settings.nowPlayingStyle == style,
                    accent = accent,
                    onClick = { onUpdate { it.copy(nowPlayingStyle = style) } }
                )
            }
            HorizontalDivider(color = LumePalette.Hairline, modifier = Modifier.padding(vertical = 4.dp))
            LibraryLayout.entries.forEach { layout ->
                SettingsChoiceRow(
                    title = "Layout da biblioteca: ${layout.label}",
                    selected = settings.libraryLayout == layout,
                    accent = accent,
                    onClick = { onUpdate { it.copy(libraryLayout = layout) } }
                )
            }
        }

        SettingsCard("Interface e efeitos visuais") {
            SettingsSwitchRow(
                title = "Animações da interface",
                subtitle = "Transições fluidas, fundo dinâmico e microinterações",
                checked = settings.animationsEnabled,
                accent = accent,
                onCheckedChange = { v -> onUpdate { it.copy(animationsEnabled = v) } }
            )
            SettingsSwitchRow(
                title = "Exibição de capas",
                subtitle = "Desative para modo ultraleve sem miniaturas",
                checked = settings.showArtwork,
                accent = accent,
                onCheckedChange = { v -> onUpdate { it.copy(showArtwork = v) } }
            )
            Column {
                Text(
                    "Opacidade dos elementos de vidro (${(settings.glassOpacity * 100).toInt()}%)",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.glassOpacity,
                    onValueChange = { v -> onUpdate { it.copy(glassOpacity = v) } },
                    valueRange = 0.45f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
            }
        }
    }
}

@Composable
private fun PlaybackSettingsSection(
    settings: LumeSettings,
    accent: Color,
    sleepTimerRemainingMs: Long?,
    onUpdate: ((LumeSettings) -> LumeSettings) -> Unit,
    onScheduleSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onOpenSystemNotifications: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Comportamento de reprodução") {
            SettingsSwitchRow(
                title = "Reprodução automática",
                subtitle = "Avança automaticamente para a próxima faixa da fila",
                checked = settings.autoPlay,
                accent = accent,
                onCheckedChange = { v -> onUpdate { it.copy(autoPlay = v) } }
            )
            SettingsSwitchRow(
                title = "Retomar reprodução anterior",
                subtitle = "Restaura a última faixa e posição ao reabrir o Lume",
                checked = settings.resumeLastPlayback,
                accent = accent,
                onCheckedChange = { v -> onUpdate { it.copy(resumeLastPlayback = v) } }
            )
            SettingsSwitchRow(
                title = "Reprodução sem interrupções (Gapless)",
                subtitle = "Transição contínua entre faixas locais consecutivas",
                checked = settings.gaplessPlayback,
                accent = accent,
                onCheckedChange = { v -> onUpdate { it.copy(gaplessPlayback = v) } }
            )
            SettingsSwitchRow(
                title = "Normalização de volume (Local)",
                subtitle = "Usa LoudnessEnhancer apenas em músicas locais; nunca aplicado a serviços externos",
                checked = settings.volumeNormalization,
                accent = accent,
                onCheckedChange = { v -> onUpdate { it.copy(volumeNormalization = v) } }
            )
            SettingsSwitchRow(
                title = "Reprodução em segundo plano",
                subtitle = "Mantém o serviço de mídia ativo ao sair do app",
                checked = settings.backgroundPlayback,
                accent = accent,
                onCheckedChange = { v -> onUpdate { it.copy(backgroundPlayback = v) } }
            )
            SettingsSwitchRow(
                title = "Live Updates (Android 16+)",
                subtitle = "Exibe progresso em tempo real na Now Bar / barra de status",
                checked = settings.liveUpdatesEnabled,
                accent = accent,
                onCheckedChange = { v -> onUpdate { it.copy(liveUpdatesEnabled = v) } }
            )
        }

        SettingsCard("Crossfade (músicas locais)") {
            Text(
                text = if (settings.crossfadeDurationSec == 0) "Desativado" else "${settings.crossfadeDurationSec} segundos",
                style = MaterialTheme.typography.titleSmall,
                color = accent
            )
            Slider(
                value = settings.crossfadeDurationSec.toFloat(),
                onValueChange = { v -> onUpdate { it.copy(crossfadeDurationSec = v.toInt()) } },
                valueRange = 0f..12f,
                steps = 11,
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )
            Text(
                text = "Transição suave de volume entre faixas locais. Não é aplicado a transmissões externas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsCard("Temporizador de desligamento (Sleep Timer)") {
            if (sleepTimerRemainingMs != null) {
                Text(
                    text = "Ativo • pausa em ${formatDurationMs(sleepTimerRemainingMs)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = LumePalette.Positive
                )
                OutlinedButton(onClick = onCancelSleepTimer, modifier = Modifier.fillMaxWidth()) {
                    Text("Cancelar temporizador")
                }
            } else {
                Text(
                    text = "Duração padrão: ${settings.defaultSleepTimerMinutes} min",
                    style = MaterialTheme.typography.titleSmall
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

        SettingsCard("Fones de ouvido e botões de mídia") {
            HeadsetConnectAction.entries.forEach { action ->
                SettingsChoiceRow(
                    title = "Ao conectar fones: ${action.label}",
                    selected = settings.onHeadsetConnect == action,
                    accent = accent,
                    onClick = { onUpdate { it.copy(onHeadsetConnect = action) } }
                )
            }
            HorizontalDivider(color = LumePalette.Hairline, modifier = Modifier.padding(vertical = 4.dp))
            HeadsetDisconnectAction.entries.forEach { action ->
                SettingsChoiceRow(
                    title = "Ao desconectar fones: ${action.label}",
                    selected = settings.onHeadsetDisconnect == action,
                    accent = accent,
                    onClick = { onUpdate { it.copy(onHeadsetDisconnect = action) } }
                )
            }
            HorizontalDivider(color = LumePalette.Hairline, modifier = Modifier.padding(vertical = 4.dp))
            MediaButtonAction.entries.forEach { action ->
                SettingsChoiceRow(
                    title = "Botão de mídia: ${action.label}",
                    selected = settings.mediaButtonAction == action,
                    accent = accent,
                    onClick = { onUpdate { it.copy(mediaButtonAction = action) } }
                )
            }
            OutlinedButton(onClick = onOpenSystemNotifications, modifier = Modifier.fillMaxWidth()) {
                Text("Configurar notificações no sistema")
            }
        }
    }
}

@Composable
private fun LibrarySettingsSection(
    settings: LumeSettings,
    accent: Color,
    onUpdate: ((LumeSettings) -> LumeSettings) -> Unit,
    onRefreshLibrary: () -> Unit,
    onRestoreHiddenTracks: () -> Unit,
    onRestoreAllMetadata: () -> Unit
) {
    var folderInput by remember { mutableStateOf("") }
    var ignoreInput by remember { mutableStateOf("") }
    var confirmRestoreAll by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Atualização e filtros") {
            SettingsSwitchRow(
                title = "Atualização automática",
                subtitle = "Detecta novas músicas adicionadas ao aparelho automaticamente",
                checked = settings.autoRefreshLibrary,
                accent = accent,
                onCheckedChange = { v -> onUpdate { it.copy(autoRefreshLibrary = v) } }
            )
            SettingsSwitchRow(
                title = "Mostrar arquivos ocultos",
                subtitle = "Inclui pastas e arquivos iniciados com ponto (.)",
                checked = settings.showHiddenFiles,
                accent = accent,
                onCheckedChange = { v -> onUpdate { it.copy(showHiddenFiles = v) }; onRefreshLibrary() }
            )
            SettingsSwitchRow(
                title = "Mostrar músicas duplicadas",
                subtitle = "Desative para ocultar faixas com mesmo título, artista e duração",
                checked = settings.showDuplicateTracks,
                accent = accent,
                onCheckedChange = { v -> onUpdate { it.copy(showDuplicateTracks = v) } }
            )
            Column {
                Text(
                    "Ignorar arquivos menores que ${settings.minTrackDurationSec} segundos",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.minTrackDurationSec.toFloat(),
                    onValueChange = { v -> onUpdate { it.copy(minTrackDurationSec = v.toInt()) } },
                    onValueChangeFinished = onRefreshLibrary,
                    valueRange = 5f..60f,
                    steps = 10,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
            }
            Button(
                onClick = onRefreshLibrary,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = LumePalette.DefaultOnAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Atualizar biblioteca agora")
            }
        }

        SettingsCard("Pastas monitoradas e ignoradas") {
            Text(
                text = if (settings.monitoredFolders.isEmpty()) "Monitorando todas as pastas de áudio" else "Monitoradas: ${settings.monitoredFolders.joinToString()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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

            HorizontalDivider(color = LumePalette.Hairline)

            Text(
                text = "Ignoradas: ${settings.ignoredFolders.joinToString().ifBlank { "Nenhuma" }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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

        SettingsCard("Ordenação padrão") {
            SortOption.entries.forEach { option ->
                SettingsChoiceRow(
                    title = option.label,
                    selected = settings.defaultSortOption == option,
                    accent = accent,
                    onClick = { onUpdate { it.copy(defaultSortOptionName = option.name) } }
                )
            }
        }

        SettingsCard("Metadados e capas") {
            OutlinedButton(onClick = onRestoreHiddenTracks, modifier = Modifier.fillMaxWidth()) {
                Text("Reexibir músicas ocultas da biblioteca")
            }
            OutlinedButton(
                onClick = { confirmRestoreAll = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Restaurar todas as informações originais", color = LumePalette.Warning)
            }
        }
    }

    if (confirmRestoreAll) {
        AlertDialog(
            onDismissRequest = { confirmRestoreAll = false },
            title = { Text("Restaurar informações originais?") },
            text = { Text("Isso remove todas as edições de metadados e capas personalizadas do banco do Lume, voltando aos dados originais dos arquivos.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestoreAll = false
                    onRestoreAllMetadata()
                }) { Text("Restaurar", color = LumePalette.Danger) }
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
    accent: Color,
    spotifyStatus: SpotifyConnectionStatus,
    youtubeStatus: YouTubeMusicEnvironmentStatus,
    hasAudioPermission: Boolean,
    hasGoogleCseConfigured: Boolean,
    onUpdate: ((LumeSettings) -> LumeSettings) -> Unit,
    onOpenSpotifyApp: () -> Unit,
    onConnectSpotify: () -> Unit,
    onReconnectSpotify: () -> Unit,
    onDisconnectSpotify: () -> Unit,
    onOpenYouTubeMusicApp: () -> Unit,
    onSaveSecret: (String, String) -> Unit,
    onOpenSystemSettings: () -> Unit
) {
    var spotifyClientId by remember { mutableStateOf("") }
    var youtubeApiKey by remember { mutableStateOf("") }
    var googleApiKey by remember { mutableStateOf("") }
    var googleCx by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Spotify") {
            Text(spotifyStatus.statusHeadline, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(spotifyStatus.statusDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = "App instalado: ${if (spotifyStatus.isSpotifyAppInstalled) "Sim" else "Não"} • Client ID: ${if (spotifyStatus.isClientIdConfigured) "Configurado" else "Pendente"}",
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
            OutlinedTextField(
                value = spotifyClientId,
                onValueChange = { spotifyClientId = it },
                label = { Text("Spotify Client ID (criptografado)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (spotifyClientId.isNotBlank()) {
                            onSaveSecret(com.joao.lume.data.settings.SecureTokenStore.KEY_SPOTIFY_CLIENT_ID, spotifyClientId)
                            spotifyClientId = ""
                        } else {
                            onConnectSpotify()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = LumePalette.DefaultOnAccent),
                    modifier = Modifier.weight(1f)
                ) { Text(if (spotifyClientId.isNotBlank()) "Salvar" else "Conectar") }
                OutlinedButton(onClick = onReconnectSpotify, modifier = Modifier.weight(1f)) { Text("Reconectar") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenSpotifyApp, modifier = Modifier.weight(1f)) { Text("Abrir Spotify") }
                OutlinedButton(onClick = onDisconnectSpotify, modifier = Modifier.weight(1f)) {
                    Text("Desconectar", color = LumePalette.Danger)
                }
            }
        }

        SettingsCard("YouTube Music") {
            Text(
                text = "App instalado: ${if (youtubeStatus.isAppInstalled) "Sim" else "Não"} • Data API v3: ${if (youtubeStatus.isDataApiConfigured) "Configurada" else "Opcional"}",
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
            ExternalOpenBehavior.entries.forEach { behavior ->
                SettingsChoiceRow(
                    title = "Abertura: ${behavior.label}",
                    selected = settings.youtubeOpenBehavior == behavior,
                    accent = accent,
                    onClick = { onUpdate { it.copy(youtubeOpenBehavior = behavior) } }
                )
            }
            OutlinedTextField(
                value = youtubeApiKey,
                onValueChange = { youtubeApiKey = it },
                label = { Text("YouTube Data API v3 Key (opcional)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (youtubeApiKey.isNotBlank()) {
                            onSaveSecret(com.joao.lume.data.settings.SecureTokenStore.KEY_YOUTUBE_API_KEY, youtubeApiKey)
                            youtubeApiKey = ""
                        }
                    },
                    enabled = youtubeApiKey.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = LumePalette.DefaultOnAccent),
                    modifier = Modifier.weight(1f)
                ) { Text("Salvar chave") }
                OutlinedButton(onClick = onOpenYouTubeMusicApp, modifier = Modifier.weight(1f)) { Text("Abrir YouTube Music") }
            }
            Text(
                text = "Limitações oficiais: o YouTube Music não disponibiliza reprodução interna para terceiros. O Lume usa App Links, Intents e APIs oficiais sem contornar anúncios ou DRM.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsCard("Google Imagens (Programmable Search Engine)") {
            Text(
                text = if (hasGoogleCseConfigured) "Google CSE configurado e ativo" else "Opcional: configure API Key + Search Engine ID (CX) para incluir resultados do Google Imagens no buscador de capas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = googleApiKey,
                onValueChange = { googleApiKey = it },
                label = { Text("Google CSE API Key") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = googleCx,
                onValueChange = { googleCx = it },
                label = { Text("Search Engine ID (cx)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    if (googleApiKey.isNotBlank()) {
                        onSaveSecret(com.joao.lume.data.settings.SecureTokenStore.KEY_GOOGLE_CSE_API_KEY, googleApiKey)
                        googleApiKey = ""
                    }
                    if (googleCx.isNotBlank()) {
                        onSaveSecret(com.joao.lume.data.settings.SecureTokenStore.KEY_GOOGLE_CSE_CX, googleCx)
                        googleCx = ""
                    }
                },
                enabled = googleApiKey.isNotBlank() || googleCx.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = LumePalette.DefaultOnAccent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Salvar credenciais Google CSE") }
        }

        SettingsCard("Biblioteca local") {
            Text(
                text = "Permissão de leitura de áudio: ${if (hasAudioPermission) "Concedida" else "Pendente"}",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedButton(onClick = onOpenSystemSettings, modifier = Modifier.fillMaxWidth()) {
                Text("Gerenciar permissões de arquivos no Android")
            }
        }
    }
}

@Composable
private fun StorageSettingsSection(
    storageUsage: StorageUsageSnapshot,
    accent: Color,
    onClearImageCache: () -> Unit,
    onClearTempCache: () -> Unit,
    onClearCustomCovers: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Uso de espaço do Lume") {
            StorageStatRow("Espaço total do aplicativo", StorageManagerHelper.formatBytes(storageUsage.totalAppBytes))
            StorageStatRow("Cache de imagens (Coil)", StorageManagerHelper.formatBytes(storageUsage.imageCacheBytes))
            StorageStatRow("Capas personalizadas (${storageUsage.customCoversCount})", StorageManagerHelper.formatBytes(storageUsage.customCoversBytes))
            StorageStatRow("Imagens de artistas (${storageUsage.artistImagesCount})", StorageManagerHelper.formatBytes(storageUsage.artistImagesBytes))
            StorageStatRow("Backups de segurança de tags (${storageUsage.tagBackupsCount})", StorageManagerHelper.formatBytes(storageUsage.tagBackupsBytes))
            StorageStatRow("Arquivos temporários", StorageManagerHelper.formatBytes(storageUsage.tempFilesBytes))
            StorageStatRow("Banco de dados local", StorageManagerHelper.formatBytes(storageUsage.databaseBytes))
            HorizontalDivider(color = LumePalette.Hairline)
            StorageStatRow("Espaço livre no aparelho", StorageManagerHelper.formatBytes(storageUsage.availableDeviceBytes), highlight = accent)
        }

        SettingsCard("Limpeza segura") {
            Text(
                text = "Seus arquivos musicais originais NUNCA são apagados ao limpar caches ou capas temporárias.",
                style = MaterialTheme.typography.bodySmall,
                color = LumePalette.Positive
            )
            Button(
                onClick = onClearImageCache,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = LumePalette.DefaultOnAccent),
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
                Text("Limpar capas personalizadas em cache", color = LumePalette.Warning)
            }
        }
    }
}

@Composable
private fun PrivacySettingsSection(
    settings: LumeSettings,
    accent: Color,
    isKeystoreBacked: Boolean,
    onUpdate: ((LumeSettings) -> LumeSettings) -> Unit,
    onClearHistory: () -> Unit,
    onClearRecentSearches: () -> Unit,
    onResetPrivacy: () -> Unit,
    onOpenSystemSettings: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Segurança de credenciais") {
            Text(
                text = if (isKeystoreBacked) {
                    "Android Keystore (AES-256-GCM) ativo: tokens e chaves de API nunca são gravados em texto puro."
                } else {
                    "Armazenamento seguro inicializado."
                },
                style = MaterialTheme.typography.bodySmall,
                color = LumePalette.Positive
            )
        }

        SettingsCard("Histórico e pesquisas") {
            SettingsSwitchRow(
                title = "Salvar histórico de reprodução",
                subtitle = "Usado para 'Recentes' e 'Mais tocadas'",
                checked = settings.savePlaybackHistory,
                accent = accent,
                onCheckedChange = { v -> onUpdate { it.copy(savePlaybackHistory = v) } }
            )
            SettingsSwitchRow(
                title = "Salvar pesquisas recentes",
                subtitle = "Exibe sugestões locais na aba Busca",
                checked = settings.saveRecentSearches,
                accent = accent,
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

        SettingsCard("Permissões e transparência") {
            Text(
                text = "Dados usados pelas integrações: buscas de capa enviam apenas o termo pesquisado (título/artista/álbum) às APIs públicas configuradas. O Lume não coleta telemetria nem envia sua biblioteca local a terceiros.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = onOpenSystemSettings, modifier = Modifier.fillMaxWidth()) {
                Text("Gerenciar permissões no Android")
            }
        }
    }
}

@Composable
private fun BackupSettingsSection(
    accent: Color,
    onExportBackup: (BackupOptions) -> Unit,
    onImportBackup: () -> Unit
) {
    var includePlaylists by remember { mutableStateOf(true) }
    var includeFavorites by remember { mutableStateOf(true) }
    var includeHistory by remember { mutableStateOf(false) }
    var includeMetadata by remember { mutableStateOf(true) }
    var includeCovers by remember { mutableStateOf(true) }
    var includeSettings by remember { mutableStateOf(true) }
    var includeYtLinks by remember { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Conteúdo do backup (formato lume_backup_v2.json)") {
            BackupCheckbox("Playlists locais", includePlaylists) { includePlaylists = it }
            BackupCheckbox("Favoritos", includeFavorites) { includeFavorites = it }
            BackupCheckbox("Histórico de reprodução (opcional)", includeHistory) { includeHistory = it }
            BackupCheckbox("Metadados personalizados", includeMetadata) { includeMetadata = it }
            BackupCheckbox("Capas personalizadas", includeCovers) { includeCovers = it }
            BackupCheckbox("Links do YouTube Music", includeYtLinks) { includeYtLinks = it }
            BackupCheckbox("Preferências e configurações", includeSettings) { includeSettings = it }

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
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = LumePalette.DefaultOnAccent),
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
private fun AboutSettingsSection(accent: Color) {
    val context = LocalContext.current
    var modalTitle by remember { mutableStateOf<String?>(null) }
    var modalBody by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Lume Player") {
            StorageStatRow("Versão do aplicativo", BuildConfig.VERSION_NAME, highlight = accent)
            StorageStatRow("Número da versão (build)", BuildConfig.VERSION_CODE.toString())
            Text(
                text = "Desenvolvido em Kotlin + Jetpack Compose + Media3. Rápido, offline-first, personalizável e transparente.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    modalBody = "O Lume processa sua biblioteca local inteiramente no aparelho. Nenhum dado pessoal ou lista de faixas é enviado para servidores próprios. Credenciais opcionais (Spotify, Google CSE, YouTube Data API) são criptografadas com Android Keystore (AES-256-GCM)."
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Política de privacidade") }

            OutlinedButton(
                onClick = {
                    modalTitle = "Termos de uso"
                    modalBody = "O Lume é um reprodutor para arquivos de áudio locais e integrador oficial de links/APIs permitidas (Spotify e YouTube Music). O usuário é responsável pelos arquivos locais e chaves de API configuradas."
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Termos de uso") }

            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/multiseada2/lume-player/releases"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Verificar atualizações") }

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
            ) { Text("Enviar feedback / Relatar problema") }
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, LumePalette.Hairline, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    onClick: () -> Unit
) {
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
                .size(16.dp)
                .clip(CircleShape)
                .background(if (selected) accent else Color.Transparent)
                .border(2.dp, if (selected) accent else LumePalette.TextTertiary, CircleShape)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun StorageStatRow(label: String, value: String, highlight: Color? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            color = highlight ?: MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun BackupCheckbox(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
