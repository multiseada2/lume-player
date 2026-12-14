# Lume Player — Guia Oficial Spotify, Links Padrão & YouTube Music (v3.2.0)

## 1. Requisitos do Spotify Web API (2026)
- Para usar sua própria conta via **OAuth 2.0 PKCE** no modo *Development / Personal* do Spotify Developer:
  - Crie um aplicativo no [Spotify Developer Dashboard](https://developer.spotify.com/dashboard).
  - Em **Settings > User Management**, confirme que o e-mail da sua conta Spotify está listado.
  - Em 2026, o Spotify exige conta **Premium** para aplicativos pessoais recém-criados acessarem endpoints de catálogo/biblioteca.
  - O Lume **nunca** pede sua senha do Spotify e **nunca** exige Client Secret.

## 2. Redirect URI oficial do Lume
Cadastre exatamente esta Redirect URI nas configurações do app no Spotify Developer Dashboard:

```text
lume://spotify-callback
```

> Não use `http://127.0.0.1:5588/login` (que pertence a implementações de terceiros como librespot/Square).

## 3. Passo a passo dentro do aplicativo
Abra **Configurações > Ajuda e tutoriais** ou toque em **Guia 10 passos** na aba **Spotify**:
1. Abra o Spotify Developer Dashboard pelo botão direto.
2. Copie `lume://spotify-callback` com 1 toque e cole nas Redirect URIs do painel.
3. Copie apenas o **Client ID** (32 caracteres hexadecimais) e salve no Lume.
4. Toque em **Conectar** para autorizar via navegador oficial (OAuth 2.0 PKCE S256).
5. O Lume exibirá "Conectado" **somente** após o callback real e a troca bem-sucedida de token.

## 4. Abrindo links `open.spotify.com` no Lume
- O Lume suporta links `https://open.spotify.com/{track|album|playlist|artist}/...` (incluindo `/intl-xx/` e remoção de `?si=`), URIs `spotify:...`, compartilhamento via `ACTION_SEND` e colagem direta na aba Spotify.
- **Pré-OAuth (sem login)**: exibe prévia pública via `https://open.spotify.com/oembed` (título e capa) + botão **Abrir no Spotify**.
- **Pós-OAuth (conectado)**: carrega detalhes oficiais via Spotify Web API, incluindo lista paginada de faixas de álbuns e playlists (preservando ordem e indicando faixas indisponíveis), além de detectar **correspondências locais** na biblioteca do aparelho.
- **Abrir por padrão no Android**: como `open.spotify.com` pertence ao domínio do Spotify, o Android não ativa App Links automaticamente para terceiros. Use o botão **Abrir 'Abrir por padrão' do Android** na tela de Ajuda (ou compartilhe o link com o Lume).

## 5. Vídeo tutorial opcional
- Em **Ajuda e tutoriais > Assistir ao tutorial em vídeo**, é possível configurar uma URL oficial do YouTube (validada pelo `YouTubeLinkParser`).
- Quando nenhuma URL está configurada, o Lume exibe apenas o guia nativo passo a passo — sem thumbnails falsas e sem links inventados.
