package com.joao.lume.data.settings

import com.joao.lume.domain.model.SortOption
import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode(val label: String) {
    DARK("Escuro (AMOLED)"),
    LIGHT("Claro (Papel Quente)"),
    SYSTEM("Automático do sistema")
}

@Serializable
enum class AccentPreset(val label: String, val colorHex: Long) {
    AMBER("Âmbar Lume (Padrão)", 0xFFF3A35B),
    DYNAMIC_ARTWORK("Dinâmica pela capa", 0xFFF3A35B),
    CHAMPAGNE("Champagne Quente", 0xFFF5D8B4),
    EMERALD("Esmeralda", 0xFF67B88A),
    INDIGO("Índigo", 0xFF818CF8),
    ROSE("Rosa", 0xFFFB7185)
}

@Serializable
enum class MiniPlayerStyle(val label: String, val description: String = "") {
    FLOATING_GLASS("Flutuante (Liquid Glass)", "Cápsula de vidro com controles completos"),
    COMPACT("Compacto", "Barra flutuante enxuta com mais área de lista"),
    DOCKED_BAR("Barra fixa inferior", "Faixa contínua acima da navegação")
}

@Serializable
enum class NowPlayingStyle(val label: String, val description: String = "") {
    IMMERSIVE("Imersivo (Atmosfera da capa)", "Iluminação ambiente suave derivada da capa"),
    MINIMAL("Minimalista (AMOLED puro)", "Fundo sólido de alto contraste sem gradiente"),
    CLASSIC("Clássico", "Capa quadrada com painel de controles sólido")
}

@Serializable
enum class LibraryLayout(val label: String) {
    LIST("Lista compacta"),
    GRID("Grade de capas")
}

@Serializable
enum class SpectrumStyle(val label: String) {
    BARS("Barras verticais"),
    WAVEFORM("Waveform linear"),
    DOTS("Pontos discretos"),
    OFF("Desligado")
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
enum class GlassQuality(val label: String, val description: String) {
    AUTO("Automático (Recomendado)", "Adapta blur e efeitos à capacidade do aparelho"),
    FULL("Completo (Liquid Glass)", "Blur dinâmico + shader especular nas superfícies flutuantes"),
    BALANCED("Equilibrado", "Blur suave sem shader AGSL para maior estabilidade de FPS"),
    LITE("Leve (Máximo desempenho)", "Superfícies translúcidas sólidas sem blur em tempo real")
}

@Serializable
data class LumeSettings(
    // 1. Aparência e personalização
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.AMBER,
    val miniPlayerStyle: MiniPlayerStyle = MiniPlayerStyle.FLOATING_GLASS,
    val glassQuality: GlassQuality = GlassQuality.AUTO,
    val animationsEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val glassOpacity: Float = 0.72f,
    val showArtwork: Boolean = true,
    val nowPlayingStyle: NowPlayingStyle = NowPlayingStyle.IMMERSIVE,
    val libraryLayout: LibraryLayout = LibraryLayout.LIST,

    // 2. Spectrum global configurável (V3.1)
    val spectrumEnabled: Boolean = true,
    val spectrumStyle: SpectrumStyle = SpectrumStyle.BARS,
    val spectrumIntensity: Float = 0.75f,
    val spectrumHeightDp: Int = 26,
    val spectrumShowInHome: Boolean = true,
    val spectrumShowInLibrary: Boolean = true,
    val spectrumShowInSearch: Boolean = false,
    val spectrumShowInSpotify: Boolean = true,
    val spectrumShowInYouTubeMusic: Boolean = true,
    val spectrumShowInNowPlaying: Boolean = true,

    // 3. Reprodução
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

    // 4. Biblioteca
    val monitoredFolders: List<String> = emptyList(),
    val ignoredFolders: List<String> = listOf("Notifications", "Ringtones", "Alarms", "WhatsApp Audio"),
    val autoRefreshLibrary: Boolean = true,
    val minTrackDurationSec: Int = 5,
    val showHiddenFiles: Boolean = false,
    val showDuplicateTracks: Boolean = true,
    val defaultSortOptionName: String = SortOption.TITLE.name,
    val defaultLibrarySectionName: String = "SONGS",

    // 5. Serviços e integrações
    val youtubeOpenBehavior: ExternalOpenBehavior = ExternalOpenBehavior.APP_FIRST,
    val tutorialVideoUrl: String = "",
    val hasSeenOnboarding: Boolean = false,

    // 6. Privacidade e segurança
    val savePlaybackHistory: Boolean = true,
    val saveRecentSearches: Boolean = true,

    // Estado de retomada (persistido quando resumeLastPlayback está ativo)
    val lastPlayedTrackId: String? = null,
    val lastPlayedPositionMs: Long = 0L
) {
    val defaultSortOption: SortOption
        get() = SortOption.entries.firstOrNull { it.name == defaultSortOptionName } ?: SortOption.TITLE

    val isSpectrumActive: Boolean
        get() = spectrumEnabled && spectrumStyle != SpectrumStyle.OFF
}
