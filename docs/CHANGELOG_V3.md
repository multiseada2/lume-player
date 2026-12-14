# Changelog — Lume Player 3.0.0

**Versão:** `3.0.0` (`versionCode = 3`)  
**Branch:** `feat/lume-v3`

## Destaques da V3.0

### Identidade Visual & Redesign Completo (`design.md`)
- **Ícone oficial do app:** logo triangular de vidro com waveform âmbar convertida em Adaptive Icon (`mipmap-anydpi-v26` + `mipmap-*dpi` com fundo AMOLED `#050505`).
- **Paleta AMOLED + Âmbar unificada:** `#050505` fundo principal, `#0B0B0B` superfícies elevadas, `#151515` painéis, `#F4A64A` / `#FFB85C` acento âmbar, `#292929` divisores.
- **HomeScreen:** cabeçalho com glifo geométrico `LumeBrandGlyph` + `LUME PLAYER`, saudação contextual, botão de configurações + shuffle circular âmbar, carrossel "Ouvidas recentemente" com link âmbar "Ver tudo" e lista "Favoritas do momento".
- **Mini-Player & Tab Bar Flutuantes:** mini-player glass com botões `|<`, `||`, `>|` e barra de progresso âmbar isolada; barra inferior flutuante com 5 abas ícone+rótulo destacadas em âmbar.
- **Now Playing:** top bar `"NOW PLAYING / Lume Player"` + menu `•••`, capa grande com halo radial âmbar suave, badge de formato real (`FLAC`/`MP3`/`AAC`/`HQ`), scrubber âmbar com escopo isolado, pílula glass de controles com Play/Pause âmbar iluminado e barra inferior honesta ("Áudio local • Media3", velocidade e fila editável).
- **YouTube Music (Fluted Glass + Obsidian Matte):** hero canelado full-bleed com marca `"LUME PLAYER"` + indicador vermelho `"YouTube Music"` e card glassmorphism `HI-RES`, card Now Playing com timer isolado e controles `|<`, círculo branco, `>|`, card de biblioteca com chevrons `>` e pílula de espectro inferior com título em caixa alta.
- **Editor de Metadados:** top bar com voltar + check âmbar, capa quadrada grande centralizada, botões full-width `"Buscar capa"` (âmbar) e `"Galeria"` (outlined), switch explícito de gravação no arquivo e botão primário âmbar `"Salvar alterações"`.

### Arquitetura & Integrações Oficiais
- **Separação Catálogo vs. Reprodução:** novos contratos `MusicCatalogProvider`, `ExternalPlaylistPage` e `PlaybackEngineKind`.
- **YouTube Music Playlists Reais:** `YouTubeLinkParser` + `resolvePlaylistPage()` via YouTube Data API v3 (`playlistItems`) com paginação (`nextPageToken`), preservação de ordem, contagem de vídeos privados/removidos e delegação honesta ao app oficial.
- **Spotify OAuth 2.0 PKCE + Web API:** `SpotifyOAuthPkce` (RFC 7636 S256), `OfficialSpotifyController`, callback `lume://spotify-callback` no `AndroidManifest.xml` e `MainActivity.kt`, armazenamento criptografado via Android Keystore e busca oficial na Web API.
- **Performance & Qualidade:** removida recomposição global de 250 ms na aba YouTube Music e no mini-player; migrados ícones depreciados (`OpenInNew`, `QueueMusic`) para `AutoMirrored`.
