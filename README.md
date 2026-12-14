<div align="center">

<img src="docs/assets/lume-logo.jpg" alt="Lume Player Logo" width="140" style="border-radius: 28px;" />

# Lume Player 3.1

**Reprodutor musical Android offline-first em Kotlin + Jetpack Compose + Media3, com rebrand completo V3.1 (`design.md`), personalização funcional em tempo real (AMOLED + Papel Quente Claro), Spectrum global configurável, navegação Back estável e integrações oficiais transparentes.**

[![Version](https://img.shields.io/badge/version-3.1.0-F3A35B?style=for-the-badge)](https://github.com/multiseada2/lume-player/tree/feat/lume-v3.1)
[![Android](https://img.shields.io/badge/Android-10%2B%20(API%2029--36)-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)

<br />

<a href="https://github.com/multiseada2/lume-player/raw/apk-builds/LumePlayer-v3.1.0-debug.apk">
  <img src="https://img.shields.io/badge/⬇%20Baixar%20APK%20V3.1.0%20(Debug)-F3A35B?style=for-the-badge&logo=android&logoColor=black" alt="Baixar APK V3.1.0" height="40" />
</a>
&nbsp;
<a href="https://github.com/multiseada2/lume-player/archive/refs/heads/feat/lume-v3.1.zip">
  <img src="https://img.shields.io/badge/📦%20Baixar%20Código--Fonte%20(.zip)-151619?style=for-the-badge&logo=github&logoColor=white" alt="Baixar Código-Fonte ZIP" height="40" />
</a>

<br /><br />

<img src="docs/assets/lume-spectrum.gif" alt="Lume Audio Spectrum" width="520" />

</div>

---

## ✨ Documentação, Auditoria e Referências Visuais

> **Nota de transparência:** as artes abaixo são referências visuais do design system ([`design.md`](design.md)), não capturas de tela de aparelho físico. Consulte a auditoria completa de bugs, matriz de personalização, análise do `Yigder/Prism` e checklist de QA em dispositivo real:
> - [`docs/AUDIT_V3_1.md`](docs/AUDIT_V3_1.md) — Auditoria técnica, correções de navegação/Back e matriz completa de Settings
> - [`docs/BRAND_QA_V3_1.md`](docs/BRAND_QA_V3_1.md) — Revisão visual anti-slop e sistema vetorial de marca
> - [`docs/INTEGRATIONS_V3_1.md`](docs/INTEGRATIONS_V3_1.md) — Matriz de provedores, análise do `Yigder/Prism` e guia de credenciais

<br />

| Início AMOLED + Âmbar | Tocando Agora (Halo Âmbar) | YouTube Music (Fluted Glass) | Editor de Metadados (MP3/FLAC) |
| :---: | :---: | :---: | :---: |
| <img src="docs/assets/screen-home.jpg" alt="Referência Tela Inicial" width="210" /> | <img src="docs/assets/screen-now-playing.jpg" alt="Referência Tocando Agora" width="210" /> | <img src="docs/assets/screen-ytmusic-fluted.jpg" alt="Referência YouTube Music" width="210" /> | <img src="docs/assets/screen-editor-settings.jpg" alt="Referência Editor de Metadados" width="210" /> |

---

## 🚀 Novidades da V3.1 (`3.1.0`)

- **Navegação & Back Stack Corrigidos (`LumeNavigationState`):** `HorizontalPager` permanece sempre montado sob os overlays; voltar de qualquer categoria ou raiz de Configurações nunca fecha o aplicativo e preserva exatamente a aba e posição de scroll.
- **Personalização 100% Real com Prévia ao Vivo:** `ThemeMode` (AMOLED `#050506` + Claro Papel Quente `#F6F3EE` via `LocalLumeColors`), `AccentPreset`, `MiniPlayerStyle` (3 layouts reais), `NowPlayingStyle` (3 layouts reais), `LibraryLayout` (Lista/Grade), `GlassOpacity` reativo em `LiquidGlass`, `autoPlay`, `hapticsEnabled` e botão **Restaurar padrões**.
- **Spectrum Global Configurável (`LumeSpectrum` + `AudioSpectrumEngine`):** disponível em Home, Biblioteca, Busca, Spotify, YouTube Music e Now Playing; 4 modos (`Barras`, `Waveform`, `Pontos`, `Desligado`), intensidade, altura e análise real via Media3 `Visualizer` quando permitido (com fallback estimado honesto sem capturar áudio externo).
- **Serviços e APIs Funcionais:** guias passo a passo inline, mostrar/ocultar chave, status, **Salvar / Testar chave (HTTP real) / Remover** para Spotify OAuth 2.0 PKCE (`lume://spotify-callback`), YouTube Data API v3 (playlists com paginação) e Google CSE.
- **Rebrand Total & Marca Vetorial:** `ic_lume_brand_mark.xml`, `ic_lume_notification.xml`, `LumeBrandMark`, `LumeWordmark` e `LumeArtworkPlaceholder`; aba YouTube Music unificada ao shell do Lume sem duplicação de mini-player ou barra de espectro; busca unificada com abas separadas por origem.

---

## 📦 Recursos Base (V2 → V3)

### 1. Editor Completo de Músicas e Metadados
- Edição individual e **em lote** (seleção múltipla na Biblioteca) de **11 campos**: título, artista, álbum, artista do álbum, gênero, ano, nº da faixa, nº do disco, compositor, capa do álbum e imagem do artista.
- **Gravação binária real** em **MP3 (ID3v2.3 + APIC)** e **FLAC (Vorbis Comment + PICTURE)** com backup automático `.bak` antes de sobrescrever, verificação de integridade, rollback em falha e suporte a `MediaStore.createWriteRequest()` no Android 11+.
- Diferenciação transparente entre **alteração no banco de dados do app** vs **gravação direta no arquivo de áudio**, além de **Restaurar informações originais**.

### 2. Buscador de Capas e Imagens com Corte 1:1
- Sugestões automáticas baseadas nos metadados existentes.
- Suporte oficial ao **Google Programmable Search Engine (Image Search)** quando configurado + **iTunes** e **Deezer** (zero scraping), priorizando capas quadradas em alta resolução.
- Importação da **galeria**, **URL direta**, prévia em tamanho grande, **ajuste interativo de corte/zoom/enquadramento 1:1** e cache local inteligente.

### 3. YouTube Music + Visual Fluted Glass & Obsidian Matte
- Terceira fonte oficial via **Android Intents**, **App Links**, **YouTube Data API v3** (opcional) e **YouTube oEmbed oficial** para salvar links/playlists e vincular a músicas locais — 100% em conformidade com os termos da plataforma.
- Interface em **Fluted Glass (vidro canelado vertical via AGSL Shader no Android 13+ / Canvas fallback)** + cartões **Obsidian Matte (`#070708` / `#0B0B0D` / `#131316`)**, badge glassmorphism `HI-RES`, botão Play/Pause branco puro de alto contraste e cápsula inferior com **12+12 barras de espectro simétricas em 60fps**.

### 4. Nova Central de Configurações (8 Categorias Reais)
- **Aparência e personalização:** Tema Escuro AMOLED / Claro / Sistema, cores de destaque, estilo do mini-player, animações, opacidade do vidro, exibição de capas e layout.
- **Reprodução:** Autoplay, Retomar reprodução anterior, **Crossfade local (0–12s)**, **Gapless**, **Normalização de volume (`LoudnessEnhancer` local)**, **Sleep Timer** com fade-out, comportamento de fones e Live Updates (Android 16+).
- **Biblioteca:** Pastas monitoradas/ignoradas, duração mínima, arquivos ocultos, deduplicação, ordenação padrão e restauração.
- **Serviços e integrações:** Spotify, YouTube Music, Google CSE e Biblioteca local com credenciais criptografadas via **Android Keystore (AES-256-GCM)**.
- **Armazenamento e cache:** Medição real de uso + limpeza segura (nunca apaga músicas originais).
- **Privacidade e segurança:** Controle de histórico, pesquisas recentes, permissões e transparência.
- **Backup e restauração:** Exportação/importação em JSON documentado (`lume_backup_v2.json`).
- **Sobre o Lume:** Versão, licenças de código aberto, política de privacidade, termos e feedback.

---

## ⚡ Performance Auditada (V1 → V2)

Resultados medidos em benchmark JVM com **2.000 faixas** ([`PERFORMANCE_AUDIT_V2.md`](docs/PERFORMANCE_AUDIT_V2.md)):

| Métrica / Gargalo | V1 (`0.1.0`) | V2 (`2.0.0`) | Ganho |
| :--- | :--- | :--- | :--- |
| Resolução de capas (2.000 faixas) | `4,11 ms` + 2.000 syscalls `stat` na Main Thread | **`0,225 ms`** (zero disk I/O na Main Thread) | **18,2× mais rápido** |
| Ticks de scrubber (250ms) | Recompunha `LumeAppRoot` + todas as abas | Isolado em `StateFlow<Long>` só na barra de progresso | **0 recomposições globais** |
| Transição de paleta dinâmica | `staticCompositionLocalOf` (árvore inteira) | `compositionLocalOf` (somente consumidores) | **Sem jank em 120Hz** |
| Cold-start da biblioteca | Aguardava scan completo do MediaStore | Cache instantâneo Room (`cached_local_tracks`) + paginação | **Abertura imediata** |

---

## 🏗️ Arquitetura Modular Multi-Fonte

```text
app/src/main/java/com/joao/lume/
├── domain/
│   ├── model/         # Track, ExternalMusicItem, AlbumSummary, ArtistSummary, PlaybackState
│   └── provider/      # MusicProvider, ProviderCapabilities, MultiSourceMusicHub
├── data/
│   ├── local/         # Room DB v2 (MIGRATION_1_2, cached_local_tracks, overrides, yt_links)
│   ├── mediastore/    # MediaStoreMusicScanner (filtros por pasta, duração e ocultos)
│   ├── metadata/      # AudioTagWriter (MP3 ID3v2.3 + FLAC Vorbis/Picture + backup .bak)
│   ├── artwork/       # ArtworkSearchClient (Google CSE + iTunes + Deezer + Crop 1:1)
│   ├── youtube/       # YouTubeMusicProvider (App Links, Intents, Data API v3, oEmbed)
│   ├── provider/      # LocalMusicProvider
│   ├── settings/      # LumeSettings, LumePreferencesRepository, SecureTokenStore, StorageManager
│   └── backup/        # LumeBackupManager (JSON v2)
├── playback/          # LumePlaybackService (ExoPlayer, LoudnessEnhancer, Live Updates) + PlaybackController
├── spotify/           # SpotifyController + MusicProvider adapter
└── ui/
    ├── glass/         # LiquidGlass.kt + FlutedGlass.kt (AGSL Shaders + Obsidian Matte)
    ├── components/    # FloatingNavigationChrome, TrackListComponents, MicroInteractions
    └── screens/       # Home, Library, NowPlaying, YouTubeMusic, Spotify, Search, Editor, ArtworkSearch, Settings
```

---

## 🛠️ Como Compilar

1. Clone o repositório na branch `feat/lume-v2`:
   ```bash
   git clone -b feat/lume-v2 https://github.com/multiseada2/lume-player.git
   cd lume-player
   ```
2. *(Opcional)* Copie `local.properties.example` para `local.properties` caso deseje embutir chaves opcionais (`spotify.client.id`, `google.cse.api.key`, `google.cse.cx`, `youtube.api.key`). Todas também podem ser configuradas dentro do app (criptografadas via Android Keystore).
3. Execute os testes e gere o APK:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
   O APK será gerado em `app/build/outputs/apk/debug/app-debug.apk`.
