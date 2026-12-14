---
name: lume-audio-provider-architecture
description: >-
  Audita e implementa a arquitetura de áudio do Lume, Media3, serviço em
  segundo plano, fila, notificações, Spectrum, provedores Spotify e YouTube
  Music, autenticação e estados reais de reprodução. Use para playback ou
  integrações. Não use para redesenho visual isolado.
---

# Lume Audio & Provider Architecture

## Objetivo

Manter uma única experiência de player local no Lume, com fonte de estado central e adaptadores por origem. Não misture metadados/catalogação com entrega de áudio.

## Inspeção inicial

Leia `PlaybackController.kt`, `LumePlaybackService.kt`, `MusicProvider.kt`, `MusicModels.kt`, `YouTubeMusicProvider.kt`, `SpotifyController.kt`, `AppContainer.kt` e `LumeViewModel.kt`.

Mapeie:
- que origens realmente entregam mídia reproduzível;
- qual componente cria/destroi o Player;
- de onde vem a fila e o estado atual;
- como funciona áudio em background, AudioFocus, wake lock, notification e MediaSession;
- o que acontece em troca de aba, rotação, Activity recreation e process death.

## Contratos

Manter contratos distintos para:
- catálogo e pesquisa;
- playlists e biblioteca;
- fonte de mídia/URI reproduzível;
- sessão de reprodução/controlador externo;
- capabilities verificadas por origem.

Cada item deve ter provider/source, ID estável com namespace, metadados, artwork, duração conhecida/desconhecida, tipo de mídia e URI externa se houver. Nunca converter URL de página/playlist em URI de áudio por adivinhação.

## Motor local Media3

- Uma instância central de Player gerenciada pelo serviço.
- Fila única para fontes locais e streams legalmente autorizados que Media3 possa decodificar.
- Playback state e posição separados para evitar recomposição excessiva.
- Implementar shuffle, repeat, seek, fila editável, persistência de posição, audio focus e tratamento de interrupção.
- Gapless/crossfade só aparecem se tiverem implementação real e testes de transição.
- Notificação, lock screen e controles de headset devem refletir o estado real.
- Tratar formatos/containers/codecs suportados, erro de decoder, buffering, rede lenta e desconexão.

## Spotify

A documentação Android do Spotify descreve App Remote como controle do aplicativo Spotify instalado; o áudio é executado no app Spotify, não entregue como stream para o ExoPlayer do Lume. O scope `app-remote-control` é distinto de `streaming`, que a documentação associa ao Web Playback SDK e Premium. Verificar documentação oficial e política atual antes de implementar.

Portanto:
- implementar App Remote se compatível com os requisitos e termos atuais;
- mapear autenticação, conexão, disconnect, PlayerState, fila/context URI e capabilities do usuário;
- identificar claramente reprodução controlada pelo Spotify;
- não inserir conteúdo Spotify diretamente no ExoPlayer nem tentar extrair stream;
- não garantir reprodução de faixa individual sem verificar a capacidade on-demand.

## YouTube Music e Prism

- Estudar o Prism como referência técnica, registrando commit, módulos, dependências, licença e endpoints utilizados.
- Separar fluxo oficial (Google OAuth/Data API para operações autorizadas de metadados/playlist) de qualquer cliente não oficial.
- OAuth Google não equivale a uma API oficial de reprodução YouTube Music.
- Não pedir senha da conta no Lume nem armazenar senha/cookie cru.
- Não contornar DRM, anúncios, assinatura, restrições de reprodução, nem obter áudio por endpoints privados sem revisão explícita de termos e risco.
- Se Prism depender de protocolo não documentado, não tratá-lo como API estável. Isolar como integração experimental opcional, documentar a fragilidade e só usar após análise de licença/segurança/termos.
- Se não existir solução autorizada e confiável para playback in-app, comunicar a limitação e oferecer abertura externa honesta. Nunca exibir playback local falso.

## Spectrum

- Local Media3: investigar Android `Visualizer`/efeitos compatíveis, autorização, ownership e lifecycle; não consumir áudio global do dispositivo.
- External playback: sem captura do áudio externo. Exibir apenas animação de estado estimado e deixar essa diferença clara.
- Evitar serviço de análise ativo em background se a UI estiver escondida.

## Segurança

Tokens no Android Keystore/Encrypted storage quando apropriado; refresh, revogação, expiração, logout e erros de escopo. Nunca logar tokens, cookies, API keys ou URLs sensíveis. Nenhuma chave privada de cliente deve ser considerada segredo se embutida no APK; projetar configuração de acordo com o tipo de credencial.

## Fontes oficiais para reconfirmar

- Spotify Android SDK: https://developer.spotify.com/documentation/android
- Spotify App Remote: https://spotify.github.io/android-sdk/app-remote-lib/
- Spotify scopes: https://developer.spotify.com/documentation/web-api/concepts/scopes
- Spotify playback API: https://developer.spotify.com/documentation/web-api/reference/start-a-users-playback
- Google OAuth native apps: https://developers.google.com/identity/protocols/oauth2/native-app
- YouTube Data API: https://developers.google.com/youtube/v3/docs

Antes de depender de qualquer endpoint/SDK, verificar documentação vigente, escopos, termos, requisitos e restrições de acesso.
