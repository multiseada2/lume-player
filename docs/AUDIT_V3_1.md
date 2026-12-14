# Auditoria Técnica e Matriz de Personalização — Lume Player V3.1

**Data:** 2026-12-14  
**Branch:** `feat/lume-v3.1`  
**Versão:** `3.1.0` (`versionCode = 4`, preservando `applicationId = com.joao.lume` e Room schema v2 sem perda de dados).

---

## 1. Bugs Reproduzidos e Causas Raiz Corrigidas na V3.1

| Sintoma Reportado | Causa Raiz no Código Anterior | Correção Implementada na V3.1 |
|---|---|---|
| **Voltar de Configurações fecha o app ou perde a aba/scroll** | `LumeAppRoot` fazia `return@LumeTheme` antecipado ao abrir Configurações/Editor/Enrichment, desmontando o `HorizontalPager` (resetando aba e scroll) e criando `BackHandler`s concorrentes com `enableOnBackInvokedCallback="true"`. Além disso, `activeCategory` era local em `remember`. | Criado `LumeNavigationState` (reducer puro testado em JVM) dentro de `LumeViewModel`. `HorizontalPager` permanece **sempre montado** sob os overlays, e um único `BackHandler(enabled = navState.hasActiveOverlay)` em ordem LIFO controla todos os overlays (Categoria → Raiz Settings → Aba anterior intacta). |
| **Opções de personalização não alteram o player** | `miniPlayerStyle`, `nowPlayingStyle`, `libraryLayout`, `autoPlay`, `defaultLibrarySectionName` e `defaultSleepTimerMinutes` tinham **zero consumidores** fora de `SettingsScreen`. `LocalGlassOpacity` nunca era lido por `LiquidGlass.kt`. As telas usavam `LumePalette.PureBlack` hardcoded ignorando `themeMode`. | Criado `LocalLumeColors` (AMOLED Dark + Warm-Paper Light) aplicado em todas as telas; `LiquidGlass` agora lê `LocalGlassOpacity`; implementados os 3 estilos reais de `MiniPlayerStyle`, 3 estilos reais de `NowPlayingStyle`, layout real `LIST`/`GRID` em `LibraryScreen`, `autoPlay` ligado em `LumePlaybackService` e prévia ao vivo em Aparência. |
| **Spectrum aparecia apenas na aba YouTube Music** | `ObsidianSpectrumPill` estava hardcoded apenas na tela do YouTube Music (duplicando o mini-player global). | Criado `AudioSpectrumEngine` (Media3 `Visualizer` quando permitido + fallback estimado honesto) e componente global `LumeSpectrum` (`BARS`, `WAVEFORM`, `DOTS`, `OFF`) configurável por intensidade, altura e visibilidade em todas as 6 telas principais. |
| **Tela de API/credenciais confusa ou sem ação** | Botão "Conectar" do Spotify falhava silenciosamente sem Client ID; faltava mostrar/ocultar senha, explicar passo a passo de onde obter cada chave, testar se a chave funciona e remover credenciais salvas; `SecureTokenStore.putSecret()` ignorava falha de Keystore. | `ServicesSettingsSection` reconstruída com guias passo a passo, botão de olho (mostrar/ocultar), badge de status, `Salvar`, `Testar chave` (requisição HTTP real em `Dispatchers.IO`), `Remover` e retorno `Boolean` honesto no `SecureTokenStore`. |
| **Aba YouTube Music poluída (`06-current-output-problems-do-not-copy.jpg`)** | A aba empilhava container aninhado + mini-player duplicado + pílula de espectro duplicada acima do mini-player e da tab bar globais, além de bloco longo de texto legal. | Unificada ao shell V3.1 (`LocalLumeColors`), banner Fluted Glass enxuto sem duplicar controles de reprodução, lista limpa de playlists/links e atalho direto para configurar YouTube Data API v3. |

---

## 2. Matriz Completa de Settings (Preferência → Consumidor → Efeito Real)

| Preferência (`LumeSettings`) | Controle na UI (`SettingsScreen`) | Persistência | Consumidor Real | Efeito Observável Imediato | Status |
|---|---|---|---|---|---|
| `themeMode` | Aparência → Tema | JSON `SharedPreferences` | `LumeTheme` → `LocalLumeColors` em todas as telas | Alterna AMOLED `#050506` / Papel Quente Claro / Sistema | **Implementado e testado (JVM)** |
| `accentPreset` | Aparência → Cor de destaque | JSON `SharedPreferences` | `LumeTheme` → `LocalLumeColors.accent` | Muda cor de ação/seleção em tempo real | **Implementado e testado (JVM)** |
| `miniPlayerStyle` | Aparência → Estilo do mini-player | JSON `SharedPreferences` | `LumeMiniPlayer` + `LumeAppRoot` | Alterna Flutuante Glass / Compacto / Barra Fixa | **Implementado** |
| `nowPlayingStyle` | Aparência → Tela de reprodução | JSON `SharedPreferences` | `NowPlayingScreen` | Alterna Imersivo / Minimalista AMOLED / Clássico | **Implementado** |
| `libraryLayout` | Aparência + botão na Biblioteca | JSON `SharedPreferences` | `LibraryScreen` (Músicas, Favoritos, Recentes) | Alterna Lista compacta / Grade 2 colunas | **Implementado** |
| `glassOpacity` | Aparência → Slider 45%–100% | JSON `SharedPreferences` | `LiquidGlass.kt` (`LocalGlassOpacity`) | Altera translucidez e blur (sólido em ≥96%) | **Implementado** |
| `animationsEnabled` | Aparência → Animações | JSON `SharedPreferences` | `LumeTheme` → `LocalReducedMotion` | Desativa transições e drift de fundo/espectro | **Implementado** |
| `hapticsEnabled` | Aparência → Feedback tátil | JSON `SharedPreferences` | `FloatingNavigationChrome`, `NowPlayingScreen` | Ativa/desativa vibração tátil nos controles | **Implementado** |
| `showArtwork` | Aparência → Exibir capas | JSON `SharedPreferences` | `ArtworkThumbnail` (`LocalShowArtwork`) | Exibe capas ou placeholder vetorial Lume | **Implementado** |
| `spectrumEnabled` / `Style` / `Intensity` / `HeightDp` / `ShowIn*` | Spectrum e visualização | JSON `SharedPreferences` | `LumeSpectrum` em Home, Library, Search, Spotify, YTM, NowPlaying | Liga/desliga, alterna Barras/Waveform/Pontos, altura, intensidade e telas | **Implementado e testado (JVM)** |
| `autoPlay` | Reprodução → Autoplay | JSON `SharedPreferences` | `LumePlaybackService` (`pauseAtEndOfMediaItems`) | Avança fila automaticamente ou pausa ao fim da faixa | **Implementado** |
| `resumeLastPlayback` | Reprodução → Retomar sessão | JSON `SharedPreferences` | `PlaybackController` + `LumePreferencesRepository` | Salva/restaura última faixa e posição | **Implementado** |
| `crossfadeDurationSec` | Reprodução → Slider 0–12s | JSON `SharedPreferences` | `PlaybackController` | Rampa de volume local (em 0s mantém gapless nativo) | **Implementado** |
| `volumeNormalization` | Reprodução → Normalização | JSON `SharedPreferences` | `LumePlaybackService` (`LoudnessEnhancer`) | Ganho +3,5 dB apenas em faixas locais | **Implementado** |
| `defaultSleepTimerMinutes` | Reprodução + atalho Now Playing | JSON `SharedPreferences` | `NowPlayingScreen` + `PlaybackController` | Inicia sleep timer com fade-out na duração escolhida | **Implementado** |
| `onHeadsetDisconnect` | Reprodução → Desconectar fones | JSON `SharedPreferences` | `LumePlaybackService` (`handleAudioBecomingNoisy`) | Pausa ou continua ao remover fones | **Implementado** |
| `backgroundPlayback` / `liveUpdatesEnabled` | Reprodução | JSON `SharedPreferences` | `LumePlaybackService` | Controla serviço em background e Live Updates API 36+ | **Implementado** |
| `monitoredFolders` / `ignoredFolders` / `minTrackDurationSec` / `showHiddenFiles` / `showDuplicateTracks` | Biblioteca | JSON `SharedPreferences` | `MediaStoreMusicScanner` + `MusicRepository` | Filtra e deduplica faixas locais | **Implementado** |
| `defaultLibrarySectionName` / `defaultSortOptionName` | Biblioteca | JSON `SharedPreferences` | `LumeViewModel` | Define aba inicial e ordenação padrão | **Implementado** |
| `youtubeOpenBehavior` | Serviços → YouTube Music | JSON `SharedPreferences` | `YouTubeMusicProvider` | Define App oficial / Navegador / Perguntar | **Implementado** |
| `savePlaybackHistory` / `saveRecentSearches` | Privacidade | JSON `SharedPreferences` | `MusicRepository` | Controla gravação de histórico e buscas | **Implementado** |
| ~~`onHeadsetConnect` / `mediaButtonAction`~~ | **Removidos da UI na V3.1** | Mantidos no schema JSON para retrocompatibilidade | N/A | Removidos da UI para cumprir regra zero-opção-falsa (`AGENTS.md`) | **Removidos da UI** |
