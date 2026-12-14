# Prompt melhorado — Player de música Android (Liquid Glass + Spotify + Live Updates)

> Cole este prompt no AntiGravity com o modelo Gemini mais forte disponível.
> Ele já carrega as regras de design que o Joao definiu: liquid glass só no que flutua,
> navegação que não parece feita por IA, cor 60-30-10, micro-interações e anti-slop.

---

Você é um engenheiro Android sênior e designer de produto. Crie um aplicativo Android
de player de música completo, moderno, no nível visual do Apple Music, com liquid glass
de verdade. Trabalhe em etapas, mostrando o plano antes de codar cada parte, e prove
cada entrega com build compilando e prints/telas verificadas.

## Stack (decisão fechada, não troque sem justificar)

- **Kotlin + Jetpack Compose**, app nativo Android (minSdk 29, targetSdk 36).
  Motivo: Media3/ExoPlayer, MediaSession, Android Live Updates e o Spotify App Remote
  SDK são nativos; é o caminho mais forte para este app.
- **Media3 (ExoPlayer + MediaSessionService)** para reprodução local e em segundo plano.
- **Liquid glass no Android**: o `expo-glass-effect` da Apple/Expo é só iOS, não renderiza
  no Android. O equivalente real aqui é **Haze** (backdrop blur) + **AGSL RuntimeShader**
  para refração e brilho especular na borda. Regra de ouro, inegociável: vidro SÓ no que
  flutua (barra de abas, mini-player, controles do "Tocando agora", menus). Nunca no
  conteúdo, nunca vidro sobre vidro.
- **Coil** para capas, **Palette API** para extrair as cores da capa.
- **Room** para biblioteca, favoritos, histórico e cache de capas/metadados.
- Permissões: `READ_MEDIA_AUDIO`, `POST_NOTIFICATIONS`, foreground service `mediaPlayback`.

## Design (regras do Joao, aplicar todas)

- **Base AMOLED preto puro** (#000) com superfícies em cinza bem escuro; a cor vem da capa.
- **Fundo dinâmico sincronizado com a capa**: na tela "Tocando agora", extraia as cores
  dominantes/vibrantes da capa e gere um degradê animado (mesh gradient suave) atrás de
  tudo. Ao trocar de faixa, o fundo faz morph animado da paleta antiga para a nova,
  sem corte seco. Aplique a regra de cor **60-30-10**: 60% fundo escuro neutro,
  30% cor da capa, 10% acento (botão play, progresso, destaques).
- **Navegação que não parece IA**: barra de abas em **pílula flutuante** de liquid glass,
  com ícones animados (preenchem/movem ao selecionar), que **encolhe ao rolar** a lista
  e volta ao parar. Abas: Início, Biblioteca, Spotify, Busca. **Busca embaixo**, perto do
  polegar. Deslizar entre abas com o dedo. Mini-player flutuante logo acima da pílula,
  também em vidro, que expande para o "Tocando agora" com transição compartilhada
  (a capa cresce do mini-player para a tela cheia, sem salto).
- **Micro-interações** (estilo "ABC of UI"): play/pause com morph de ícone, coração de
  favorito com burst, barra de progresso que engrossa ao arrastar com haptic leve,
  fila com swipe para remover, toast de confirmação em vidro, skeleton de carregamento
  na biblioteca, seletor de quantidade/velocidade com feedback tátil.
- **Movimento**: animações suaves com física (spring), nada de corte seco; respeitar
  `prefers-reduced-motion`. Tela de conclusão com regra Pico-Fim (ex.: ao terminar de
  completar as capas da biblioteca, uma tela de sucesso caprichada).
- **Anti-slop** (design-taste-frontend + unslop + Hallmark): nada de degradê roxo genérico,
  nada de emoji como ícone, nada de card dentro de card, rótulos em frase normal
  (sem CAIXA ALTA espaçada), escala tipográfica de verdade, ícones vetoriais consistentes.

## Biblioteca offline + completar capas e artistas

- Escanear as músicas do aparelho via **MediaStore** e ler as tags (título, artista,
  álbum, capa embutida).
- Detectar o que falta: sem capa, sem artista, sem álbum, capa em baixa resolução.
- **Completar automaticamente**: buscar no **MusicBrainz + Cover Art Archive** e, como
  reserva, na **iTunes Search API** (capa em alta, 1000x1000) e Deezer. Mostrar prévia
  do que foi achado e deixar o usuário confirmar antes de aplicar em lote.
- Salvar o resultado em cache local (Room + arquivos) e, com permissão, gravar as tags
  de volta nos arquivos. Botão "Completar minha biblioteca" com progresso por etapas
  (fluxo guiado, linguagem simples) e tela final de sucesso.
- Telas: Músicas, Álbuns, Artistas, Playlists locais, Favoritos, Recentes. Busca local
  instantânea. Ordenar por título, artista, data, mais tocadas.

## Spotify dentro do app (sem sair do app)

- Usar o **Spotify App Remote SDK** (Android) para controlar a reprodução: a interface é
  toda dentro do nosso app; o áudio toca pelo app do Spotify em segundo plano.
  Requisitos reais, deixar claros na tela de conexão: **Spotify Premium** e o app do
  Spotify instalado e logado. Não existe streaming direto do Spotify fora disso
  (o Spotify não libera o áudio bruto), então não prometa o impossível.
- **Spotify Web API** (OAuth) para navegar: minhas playlists, álbuns salvos, artistas,
  busca, lançamentos, curtir/salvar na biblioteca.
- Aba Spotify com a mesma cara do resto do app (não uma webview disfarçada): listas com
  capa, tocar álbum/playlist/faixa, fila, embaralhar, repetir, favorito sincronizado.
- O "Tocando agora" e o mini-player funcionam igual para faixa local e faixa do Spotify,
  incluindo o fundo dinâmico pela capa.

## Android Live Updates + notificação de mídia

- **MediaSession** completa (controles na tela de bloqueio, fones, Android Auto).
- **Live Updates (Android 16)**: notificação promovida contínua
  (`setRequestPromotedOngoing(true)` + `ProgressStyle`) para aparecer no chip/Now Bar
  do Galaxy S25 Ultra (One UI 8) com capa, título, artista, progresso e play/pause.
  Em aparelhos sem suporte, cair para a notificação de mídia padrão sem quebrar nada.

## Player (o capricho)

- Fila editável (arrastar para reordenar, swipe para remover, "tocar a seguir").
- Embaralhar, repetir (tudo/uma), crossfade opcional, gapless nas faixas locais.
- **Letras sincronizadas** via LRCLIB, com a linha atual destacada e rolagem suave.
- Temporizador de sono, velocidade de reprodução, equalizador do sistema.
- Widget de tela inicial (Glance) em vidro escuro com capa e controles.
- Tudo offline-first: biblioteca local funciona sem internet; Spotify e completar capas
  degradam com mensagem clara quando não há rede.

## Entrega e prova

1. Plano em etapas antes de codar; uma etapa por vez, build compilando ao fim de cada uma.
2. APK de debug instalável no Galaxy S25 Ultra para testar de verdade.
3. Prints das telas principais (Início, Biblioteca, Tocando agora com fundo da capa,
   aba Spotify, notificação/Live Update) para aprovação visual antes de seguir.
4. Nada de dados de exemplo disfarçados de reais: biblioteca vem do aparelho,
   Spotify vem da conta do usuário.

## Fora de escopo (não inventar)

- Não baixar músicas do Spotify nem contornar DRM.
- Não criar conta própria nem servidor: tudo local + APIs oficiais.
- Não publicar na Play Store nesta etapa.
