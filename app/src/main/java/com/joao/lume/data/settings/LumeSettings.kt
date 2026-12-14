package com.joao.lume.data.settings

import com.joao.lume.domain.model.SortOption
import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode(val label: String) {
    DARK("Escuro (AMOLED)"),
    LIGHT("Claro"),
    SYSTEM("Automático do sistema")
}

@Serializable
enum class AccentPreset(val label: String, val colorHex: Long) {
    DYNAMIC_ARTWORK("Dinâmica pela capa", 0xFFF2A65A),
    AMBER("Âmbar Lume", 0xFFF2A65A),
    EMERALD("Esmeralda", 0xFF34D399),
    INDIGO("Índigo", 0xFF818CF8),
    ROSE("Rosa", 0xFFFB7185),
    CYAN("Ciano", 0xFF38BDF8)
}

@Serializable
enum class MiniPlayerStyle(val label: String) {
    FLOATING_GLASS("Flutuante (Liquid Glass)"),
    COMPACT("Compacto"),
    DOCKED_BAR("Barra fixa inferior")
}

@Serializable
enum class NowPlayingStyle(val label: String) {
    IMMERSIVE("Imersivo (Capa grande)"),
    MINIMAL("Minimalista"),
    CLASSIC("Clássico")
}

@Serializable
enum class LibraryLayout(val label: String) {
    LIST("Lista"),
    GRID("Grade")
}

@Serializable
enum class HeadsetConnectAction(val label: String) {
    NONE("Não fazer nada"),
    RESUME("Retomar reprodução")
}

@Serializable
enum class HeadsetDisconnectAction(val label: String) {
    PAUSE("Pausar reprodução"),
    NONE("Continuar tocando")
}

@Serializable
enum class MediaButtonAction(val label: String) {
    PLAY_PAUSE("Reproduzir / Pausar"),
    SKIP_NEXT("Avançar faixa")
}

@Serializable
enum class ExternalOpenBehavior(val label: String) {
    APP_FIRST("Abrir no aplicativo oficial"),
    BROWSER("Abrir no navegador"),
    ASK("Escolher ao abrir")
}

@Serializable
data class LumeSettings(
    // 5.1 Aparência e personalização
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.DYNAMIC_ARTWORK,
    val miniPlayerStyle: MiniPlayerStyle = MiniPlayerStyle.FLOATING_GLASS,
    val animationsEnabled: Boolean = true,
    val glassOpacity: Float = 0.82f,
    val showArtwork: Boolean = true,
    val nowPlayingStyle: NowPlayingStyle = NowPlayingStyle.IMMERSIVE,
    val libraryLayout: LibraryLayout = LibraryLayout.LIST,

    // 5.2 Reprodução
    val autoPlay: Boolean = true,
    val resumeLastPlayback: Boolean = true,
    val crossfadeDurationSec: Int = 0,
    val gaplessPlayback: Boolean = true,
    val volumeNormalization: Boolean = false,
    val defaultSleepTimerMinutes: Int = 30,
    val onHeadsetConnect: HeadsetConnectAction = HeadsetConnectAction.NONE,
    val onHeadsetDisconnect: HeadsetDisconnectAction = HeadsetDisconnectAction.PAUSE,
    val mediaButtonAction: MediaButtonAction = MediaButtonAction.PLAY_PAUSE,
    val backgroundPlayback: Boolean = true,
    val liveUpdatesEnabled: Boolean = true,
    val audioFocusEnabled: Boolean = true,

    // 5.3 Biblioteca
    val monitoredFolders: List<String> = emptyList(),
    val ignoredFolders: List<String> = listOf("Notifications", "Ringtones", "Alarms", "WhatsApp Audio"),
    val autoRefreshLibrary: Boolean = true,
    val minTrackDurationSec: Int = 5,
    val showHiddenFiles: Boolean = false,
    val showDuplicateTracks: Boolean = true,
    val defaultSortOptionName: String = SortOption.TITLE.name,
    val defaultLibrarySectionName: String = "SONGS",

    // 5.4 Serviços e integrações
    val youtubeOpenBehavior: ExternalOpenBehavior = ExternalOpenBehavior.APP_FIRST,

    // 5.6 Privacidade e segurança
    val savePlaybackHistory: Boolean = true,
    val saveRecentSearches: Boolean = true,

    // Estado de retomada (persistido quando resumeLastPlayback está ativo)
    val lastPlayedTrackId: String? = null,
    val lastPlayedPositionMs: Long = 0L
) {
    val defaultSortOption: SortOption
        get() = SortOption.entries.firstOrNull { it.name == defaultSortOptionName } ?: SortOption.TITLE
}
