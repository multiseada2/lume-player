# Arquitetura de Provedores, Integrações e Viabilidade Técnica — Lume Player V3.1

---

## 1. Matriz Real de Provedores e Capacidades

| Provedor | Catálogo / Busca | Playlists | Autenticação | Reprodução In-App (Media3) | Reprodução Externa | Limitações Reais |
|---|---|---|---|---|---|---|
| **Local (MediaStore + Room)** | Sim (100% offline) | Sim (CRUD local em Room) | Não requer | **Sim (ExoPlayer + MediaSessionService)** | Compartilhamento de arquivo | Requer permissão `READ_MEDIA_AUDIO`. Escrita de tags em MP3/FLAC sujeita a `MediaStore.createWriteRequest` no Android 11+. |
| **Spotify (`OfficialSpotifyController`)** | Sim (Spotify Web API `limit=10`, conforme regra 2026) | **Sim** (playlists e músicas curtidas da conta via `GET /v1/me/playlists` e `GET /v1/me/tracks` após OAuth PKCE) | **OAuth 2.0 PKCE (S256)** via `lume://spotify-callback` | **Não** (DRM / Termos do Spotify) | **Sim** (App Links / app oficial) | No Spotify Personal Tier (2026), a conta precisa estar autorizada em *User Management* no Developer Dashboard (e possuir Spotify Premium para apps recém-criados). Controle remoto em background exige AAR oficial do Spotify App Remote SDK. |
| **YouTube Music (`YouTubeMusicProvider`)** | Sim (YouTube Data API v3 quando API Key configurada) | **Sim** (`playlistItems` com paginação real, filtro de vídeos privados/removidos) | API Key pública configurável pelo usuário | **Não** (API oficial não entrega stream de áudio) | **Sim** (App Links / app oficial `com.google.android.apps.youtube.music`) | YouTube Data API v3 possui cota diária do Google Cloud. Nunca fazemos scraping nem extração de áudio. |
| **Capas (`ArtworkSearchClient`)** | Google CSE (opcional) + iTunes + Cover Art Archive | N/A | API Key + CX opcionais para Google CSE | N/A | Link de origem | Google CSE tem cota gratuita de 100 consultas/dia; iTunes e Cover Art Archive funcionam sem chave. |

---

## 2. Relatório de Viabilidade Técnica — Investigação do `Yigder/Prism`

Conforme exigido na Fase 4 (`ANTIGRAVITY_PROMPT_V3_1.md`), o repositório público `https://github.com/Yigder/Prism` foi auditado em nível de código:
- **Commit inspecionado:** `f2c5ff3f1855e5985ae434a5b7d2701952e1d606` (branch `main`, 2026-12-11).
- **Licença:** `GNU General Public License v3.0 (GPL-3.0-or-later)`.
- **Módulos e dependências críticas encontradas em `app/build.gradle.kts`:**
  - `com.github.TeamNewPipe:NewPipeExtractor:v0.26.5`
  - Engine JavaScript **Rhino** embutida para decifrar assinaturas/streams privados do YouTube (exigindo desabilitar minificação/R8 por causa de reflection).
  - Media3 ExoPlayer (`1.11.1`) alimentado pelas URLs de stream extraídas pelo `NewPipeExtractor`.
- **Análise de risco e decisão arquitetural para o Lume:**
  1. **Risco jurídico/contratual:** extração de streams via `NewPipeExtractor` contorna anúncios, restrições de reprodução em segundo plano e viola os Termos de Serviço do YouTube; além disso, incorporar código do Prism exigiria licenciamento copyleft GPL-3.0.
  2. **Risco de quebra/manutenção:** qualquer alteração nos scripts/player do YouTube quebra o extrator até nova atualização do `NewPipeExtractor`.
  3. **Decisão adotada:** **não** portar código do Prism nem incluir `NewPipeExtractor`. O Lume mantém a integração YouTube Music 100% oficial (YouTube Data API v3 + oEmbed + App Links) e informa explicitamente na UI que a reprodução é delegada ao aplicativo oficial do YouTube Music.

---

## 3. Credenciais Manuais (Dependem do Proprietário)

Configuráveis diretamente em **Configurações → Serviços e APIs** (armazenadas criptografadas com **Android Keystore AES-256-GCM**, com botão **Testar chave** embutido) ou via `local.properties`:

1. **Spotify Client ID:**
   - Criar app em `https://developer.spotify.com/dashboard`
   - Cadastrar Redirect URI exato: `lume://spotify-callback`
2. **YouTube Data API v3 Key:**
   - Ativar *YouTube Data API v3* no Google Cloud Console → Credenciais → Criar Chave de API
3. **Google Programmable Search (CSE — opcional para Google Imagens):**
   - Criar mecanismo em `https://programmablesearchengine.google.com` com *Pesquisa de imagens* ativada (gera o `cx`)
   - Ativar *Custom Search API* no Google Cloud Console (gera a `API Key`)

---

## 4. Checklist de QA Manual em Android Físico

1. **Navegação & Back:** testar `Aba → Configurações → Categoria → Back (gesto e seta) → Raiz Configurações → Back → mesma Aba e mesmo scroll` em todas as 5 abas.
2. **Personalização ao vivo:** alterar Tema (Escuro/Claro), Cor de destaque, Estilo do Mini-player (3 modos), Estilo do Now Playing (3 modos), Layout da Biblioteca (Lista/Grade), Opacidade do vidro e Spectrum; fechar o app completamente e reabrir para confirmar persistência.
3. **Motor Local Media3:** tocar música local, minimizar app, testar controles da notificação/lockscreen, desconectar fones Bluetooth/P2, ativar Sleep Timer no Now Playing, reordenar/remover da fila.
4. **APIs e Serviços:** testar o botão *Testar chave* em Serviços com chave válida/inválida/offline; abrir playlist salva no YouTube Music; autenticar Spotify OAuth PKCE e verificar retorno em `lume://spotify-callback`.
5. **Editor de Metadados:** editar campos básicos e avançados, salvar só no banco vs gravar em MP3/FLAC com backup `.bak` e restaurar originais.
