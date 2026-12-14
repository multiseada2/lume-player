<div align="center">

<img src="docs/assets/lume-logo.jpg" alt="Lume Player Logo" width="140" style="border-radius: 28px;" />

# Lume Player 3.0

**Reprodutor musical Android offline-first em Kotlin + Jetpack Compose + Media3, com design system AMOLED + Âmbar (`design.md`), estética Fluted Glass + Obsidian Matte, editor real de tags MP3/FLAC, playlists oficiais do YouTube Music e Spotify OAuth 2.0 PKCE.**

[![Version](https://img.shields.io/badge/version-3.0.0-F4A64A?style=for-the-badge)](https://github.com/multiseada2/lume-player/tree/feat/lume-v3)
[![Android](https://img.shields.io/badge/Android-10%2B%20(API%2029--36)-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)

<br />

<a href="https://github.com/multiseada2/lume-player/raw/apk-builds/LumePlayer-v3.0.0-debug.apk">
  <img src="https://img.shields.io/badge/⬇%20Baixar%20APK%20V3.0.0%20(Debug)-F4A64A?style=for-the-badge&logo=android&logoColor=black" alt="Baixar APK V3.0.0" height="40" />
</a>
&nbsp;
<a href="https://github.com/multiseada2/lume-player/archive/refs/heads/feat/lume-v3.zip">
  <img src="https://img.shields.io/badge/📦%20Baixar%20Código--Fonte%20(.zip)-131316?style=for-the-badge&logo=github&logoColor=white" alt="Baixar Código-Fonte ZIP" height="40" />
</a>

<br /><br />

<img src="docs/assets/lume-spectrum.gif" alt="Obsidian Matte Audio Spectrum Pill" width="520" />

</div>

---

## ✨ Referências Visuais & Design System

> **Nota de transparência:** as artes abaixo representam a referência visual oficial ([`design.md`](design.md)) aplicada na V3.0. Para detalhes completos de auditoria técnica, capacidades reais de cada integração e checklist de QA em aparelho físico, consulte [`docs/AUDIT_V3.md`](docs/AUDIT_V3.md), [`docs/INTEGRATIONS.md`](docs/INTEGRATIONS.md) e [`docs/CHANGELOG_V3.md`](docs/CHANGELOG_V3.md).

<div align="center">
  <img src="docs/assets/lume-showcase.gif" alt="Lume Player Showcase" width="280" />
</div>

<br />

| Início AMOLED + Âmbar | Tocando Agora (Halo Âmbar) | YouTube Music (Fluted Glass) | Editor de Metadados (MP3/FLAC) |
| :---: | :---: | :---: | :---: |
| <img src="docs/assets/screen-home.jpg" alt="Tela Inicial" width="210" /> | <img src="docs/assets/screen-now-playing.jpg" alt="Tocando Agora" width="210" /> | <img src="docs/assets/screen-ytmusic-fluted.jpg" alt="YouTube Music Fluted Glass" width="210" /> | <img src="docs/assets/screen-editor-settings.jpg" alt="Editor de Metadados" width="210" /> |

---

## 🚀 Novidades da V3.0 (`3.0.0`)

- **Ícone oficial do app:** logo triangular de vidro com waveform âmbar convertida em Adaptive Icon (`mipmap-anydpi-v26` + `mipmap-*dpi`) com fundo AMOLED `#050505`.
- **Redesign completo AMOLED `#050505` + Âmbar `#F4A64A`:** Home com glifo geométrico `LUME PLAYER` + "Ver tudo" + "Favoritas do momento", Mini-player glass com `|<`, `||`, `>|` e barra âmbar isolada, Tab Bar com 5 abas ícone+rótulo, Now Playing com halo radial âmbar e badge de formato real (`FLAC`/`MP3`/`AAC`/`HQ`), Editor de Metadados com capa centralizada e YouTube Music Fluted Glass + Obsidian Matte.
- **YouTube Music — Playlists reais com paginação:** novo `YouTubeLinkParser` + resolução oficial via **YouTube Data API v3 (`playlistItems`)** preservando ordem original, paginando resultados, filtrando vídeos privados/removidos e delegando reprodução honestamente ao app oficial do YouTube Music.
- **Spotify — OAuth 2.0 PKCE + Web API:** fluxo oficial `lume://spotify-callback` com `code_verifier`/`code_challenge` S256, tokens criptografados via Android Keystore e busca oficial na Spotify Web API.
- **Separação Catálogo vs. Reprodução:** contratos explícitos (`MusicCatalogProvider`, `ExternalPlaylistPage`, `PlaybackEngineKind`) sem jamais simular reprodução in-app para serviços externos.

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
