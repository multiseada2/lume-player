# Integrações de Serviços Musicais — Lume Player 3.0

Este documento descreve com transparência total a separação entre **catálogo/metadados** e **motor de reprodução**, o que funciona **in-app**, o que **delega para o aplicativo oficial** e quais credenciais opcionais o proprietário precisa configurar.

---

## 1. Catálogo vs. Reprodução (Separação Arquitetural)

| Origem | Motor de Catálogo / Descoberta | Motor de Reprodução | O que funciona In-App | O que delega / Não é suportado |
|---|---|---|---|---|
| **Local (Offline)** | `MediaStoreMusicScanner` + Room (`LumeDatabase`) | **Media3 / ExoPlayer** (`LumePlaybackService`) | Biblioteca, álbuns, artistas, playlists, fila editável, busca, editor de tags ID3v2.3/FLAC, capas, sleep timer, velocidade. | 100% nativo in-app (offline). |
| **YouTube Music** | **YouTube Data API v3** (`search`, `playlistItems` com paginação) + **YouTube oEmbed** | **Delegação oficial** (`Intent.ACTION_VIEW` / App Links `music.youtube.com`) | Salvar links/playlists, resolver metadados via oEmbed, listar faixas reais da playlist com paginação e filtrar vídeos privados/removidos. | **Sem reprodução de áudio no ExoPlayer.** A API oficial do YouTube não fornece streams de áudio para reprodução em players terceiros. O Lume nunca faz scraping nem extração de áudio. |
| **Spotify** | **Spotify Web API** (via **OAuth 2.0 PKCE**) | **Delegação oficial** (App Links) ou **Spotify App Remote SDK** (quando AAR oficial for adicionado) | Autenticação OAuth 2.0 PKCE (`lume://spotify-callback`), refresh de token, busca na Web API quando autenticado, abertura de faixas/buscas no app oficial. | **Sem stream de áudio no ExoPlayer.** Controle remoto em segundo plano (play/pause/seek) exige o AAR oficial do Spotify App Remote SDK + conta Spotify Premium + app oficial instalado. |
| **Busca de Capas** | **Google Programmable Search (CSE)** + **iTunes Search API** + **Cover Art Archive** | N/A | Busca com prévia, origem, resolução, recorte/zoom e confirmação explícita do usuário antes de salvar. | Google CSE requer API Key + CX configurados pelo proprietário (cota diária do Google). |

---

## 2. Credenciais Opcionais (Configuração pelo Proprietário)

Nenhuma chave ou segredo é embutido no código-fonte ou no repositório Git. Você pode configurar cada credencial **dentro do próprio app** (Configurações → Serviços, armazenadas criptografadas com **Android Keystore AES-256-GCM**) ou em `local.properties` antes de compilar:

```properties
# Spotify Developer Dashboard (https://developer.spotify.com/dashboard)
# Adicione como Redirect URI: lume://spotify-callback
spotify.client.id=SEU_SPOTIFY_CLIENT_ID

# Google Cloud Console — YouTube Data API v3
youtube.api.key=SUA_YOUTUBE_DATA_API_V3_KEY

# Google Programmable Search Engine (opcional para busca extra de capas)
google.cse.api.key=SUA_GOOGLE_CSE_API_KEY
google.cse.cx=SEU_GOOGLE_CSE_CX
```

---

## 3. Checklist de QA Manual para Android Real

Como o build 3.0.0 foi validado apenas via testes unitários JVM e compilação Gradle (sem emulador ou aparelho físico conectado no ambiente remoto), recomenda-se validar em dispositivo real:

1. **Biblioteca Local & Media3:** conceder `READ_MEDIA_AUDIO`, testar reprodução em segundo plano, controles de notificação, mini-player (`|<`, `||`, `>|`), expansão para Now Playing e fila editável.
2. **Editor de Metadados:** editar título/artista/capa com switch "Gravar também no arquivo" desativado (apenas banco Room) e ativado em um arquivo MP3/FLAC (verificar prompt `MediaStore.createWriteRequest` no Android 11+ e criação de backup `.bak`).
3. **YouTube Music:** colar link de playlist pública, abrir a lista de faixas (com YouTube API Key configurada), testar paginação ("Carregar mais faixas") e confirmar que tocar numa faixa abre o app oficial do YouTube Music.
4. **Spotify:** configurar `spotify.client.id`, tocar em "Conectar Spotify (OAuth PKCE)", concluir login no navegador e confirmar retorno para `lume://spotify-callback` com status "Conectado via Spotify Web API".
5. **Visual & Acessibilidade:** verificar contraste AMOLED em brilho baixo, alvos de toque de 48 dp, navegação por gestos/insets e modo "Reduzir animações" do Android.
