# Auditoria Técnica e Arquitetural — Lume Player V3.0

**Data:** 2026-12-14  
**Branch:** `feat/lume-v3`  
**Versão alvo:** `3.0.0` (`versionCode = 3`)

---

## 1. Arquitetura Atual e Fluxo de Dados

O Lume Player é um aplicativo Android nativo em **Kotlin + Jetpack Compose + Media3/ExoPlayer + Room + Coil 3 + OkHttp + Kotlin Serialization**.

```text
MediaStore (local audio) ──► MediaStoreMusicScanner ──► MusicRepository ◄──► Room (LumeDatabase v2)
                                                               │
                                                               ▼
YouTubeMusicProvider (Data API v3 + oEmbed + App Links) ──► LumeViewModel ──► LumeAppRoot (Compose UI)
SpotifyController (OAuth PKCE / Web API / App Remote)   ──┘       │
                                                                  ▼
                                                          PlaybackController ──► LumePlaybackService (Media3)
```

### Contratos de Provedor (Evolução V3.0)
Na V2 havia apenas `MusicProvider` genérico. Na V3.0 separamos explicitamente:
- `MusicCatalogProvider`: busca, playlists, resolução de itens e metadados sem prometer stream de áudio.
- `PlaybackSessionProvider`: estado observável de conexão e capacidades reais de controle de reprodução.
- `ProviderCapabilities`: flags verificadas por fonte (`canPlayInApp`, `canQueueInApp`, `canEditMetadata`, `canSearch`, `canResolvePlaylists`, `canOpenExternal`, `supportsAudioEffects`, `supportsOffline`).

---

## 2. Matriz de Funcionalidades (Honestidade Técnica)

| Módulo / Recurso | Status Real | Detalhes e Limites |
|---|---|---|
| Biblioteca local (MediaStore + Room) | **Funciona (código + testes JVM)** | Scan fora da Main Thread, overrides em Room v2, pastas/álbuns/artistas/playlists. Não testado em aparelho físico. |
| Reprodução local (Media3 / ExoPlayer) | **Funciona (código)** | `LumePlaybackService` com `MediaSessionService`, fila editável, velocidade, sleep timer. Aceita apenas `Track` local. |
| Editor de metadados (ID3v2.3 MP3 / FLAC) | **Funciona (testado em JVM)** | Escrita real via `AudioTagWriter` com backup `.bak` automático; fallback transparente para banco local Room em formatos não suportados. |
| Busca de capas (Google CSE / iTunes / CAA) | **Funciona (código)** | Google Programmable Search exige `google.cse.api.key` e `google.cse.cx`; iTunes/Cover Art Archive funcionam sem chave. Prévia + confirmação obrigatória. |
| YouTube Music — Links, Busca e Playlists | **Parcial (Catálogo oficial + delegação externa)** | Usa apenas YouTube Data API v3 (`search`, `playlistItems` com paginação real) + oEmbed oficial + Android Intents/App Links. **Não reproduz áudio no ExoPlayer** (restrição oficial da API). |
| Spotify — OAuth PKCE + Web API + App Links | **Parcial (requer credencial e AAR oficial)** | V3.0 adiciona cliente oficial OAuth 2.0 PKCE + Web API (perfil/playlists/busca) com `SecureTokenStore` (Android Keystore). Controle remoto em background exige o AAR oficial do Spotify App Remote SDK + Client ID + Spotify Premium. |
| Backup & Restauração JSON | **Funciona (testado em JVM)** | Exporta/importa playlists, favoritos, metadados e configurações sem exportar tokens nem chaves privadas. |
| Testes em aparelho físico / emulador | **Não verificado** | Ambiente remoto Linux sem emulador Android/dispositivo conectado; validação feita via `testDebugUnitTest` e `assembleDebug`. |

---

## 3. Investigação Técnica do Repositório `Yigder/Prism`

Conforme solicitado na especificação de auditoria, o repositório público `https://github.com/Yigder/Prism` foi inspecionado:
- **Licença:** `GNU General Public License v3.0 (GPL-3.0-or-later)`.
- **Natureza:** Cliente independente e **não oficial** de YouTube Music ("no ads, no tracking", extração de stream e reprodução direta fora das APIs oficiais do Google/YouTube).
- **Decisão arquitetural e jurídica para o Lume Player:**
  1. **Não reutilizamos nem copiamos código do Prism**, preservando compatibilidade de licença e conformidade com os Termos de Serviço do YouTube.
  2. **Não adotamos extração de stream, scraping de sessão ou contorno de anúncios/DRM.**
  3. **Solução oficial adotada na V3.0:** Resolução real de playlists via **YouTube Data API v3 (`playlistItems`)** com paginação, tratamento de vídeos privados/removidos e limites de quota, exibindo todas as faixas da playlist dentro do Lume e delegando a reprodução de forma honesta ao aplicativo oficial do YouTube Music via Intent/App Link (exibindo explicitamente o estado "Reprodução externa — YouTube Music").

---

## 4. Riscos Identificados na V2 e Correções Aplicadas na V3.0

1. **`SpotifyController.kt` (V2):** Era apenas `StubSpotifyController` com busca sempre vazia e sem máquina de estados de OAuth/Web API.  
   → **Correção V3.0:** Implementado `SpotifyAuthManager` (OAuth 2.0 Authorization Code + PKCE com `code_verifier`/`code_challenge` S256, `state`, expiração e refresh) + `SpotifyWebApiClient` (busca e playlists via Bearer token oficial quando autenticado) + estados observáveis (`DISCONNECTED`, `AUTHORIZING`, `CONNECTED`, `EXPIRED`, `ERROR`, `NOT_CONFIGURED`, `APP_NOT_INSTALLED`).
2. **`YouTubeMusicProvider.kt` (V2):** `saveLink()` salvava a URL da playlist mas não resolvia as faixas reais da playlist.  
   → **Correção V3.0:** Adicionado `YouTubeLinkParser` (classificação precisa de vídeo, playlist, vídeo-em-playlist, `youtu.be`, `music.youtube.com`, IDs brutos) e `fetchPlaylistItems()` usando a YouTube Data API v3 com paginação (`nextPageToken`), preservação de ordem, detecção de itens privados/removidos e tratamento de HTTP 403/429 (quota).
3. **`LumeAppRoot.kt` (V2):** Coleta direta de `playbackPositionMs` dentro da aba `YOUTUBE_MUSIC` causava recomposição da tela inteira a cada 250 ms.  
   → **Correção V3.0:** Isolar a leitura de `positionMsFlow` apenas nos subcomponentes de timer/barra de progresso.
4. **Ícones depreciados:** `Icons.Rounded.OpenInNew` e `Icons.Rounded.QueueMusic` → migrados para `Icons.AutoMirrored.Rounded.*`.
5. **Segurança e `allowBackup`:** Tokens continuam armazenados apenas em `SecureTokenStore` (Android Keystore AES-GCM), excluídos de backup e nunca logados.
6. **Alinhamento visual (`design.md`):** Unificação total da paleta AMOLED `#050505` + Âmbar `#F4A64A`, ícone oficial do launcher, Home com cabeçalho LUME PLAYER, Now Playing com halo âmbar e barra de ferramentas completa, Editor de Metadados com capa centralizada e tela YouTube Music fiel à estética Fluted Glass + Obsidian Matte.
