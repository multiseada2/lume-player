# TASK — Etapa 1: Player de música Android (Liquid Glass + Spotify + Live Updates)

Leia o `PROMPT.md` nesta pasta inteiro: ele é o brief fechado e aprovado pelo Joao.
Não mude as decisões dele. Este arquivo define o escopo e a ordem desta primeira etapa.

## Skills disponíveis

As skills do Joao estão instaladas globalmente para o AntiGravity
(`~/.gemini/config/skills/`). Use principalmente: `jorgedaweb-ux-motion`,
`jorgedaweb-cores`, `jorgedaweb-conversao`, `expo-liquid-glass` (a regra do vidro:
só no que flutua, nunca no conteúdo, nunca vidro sobre vidro — no Android o
equivalente é Haze + AGSL, como manda o PROMPT.md), `design-taste-frontend`,
`unslop-anything`, `hallmark` e `android-skills`.

## Escopo desta etapa (nesta ordem de prioridade)

1. **Estrutura do projeto compilando**: Gradle wrapper, version catalog, módulo `app`,
   Kotlin + Jetpack Compose, minSdk 29, compileSdk/targetSdk 36.
   Nome de trabalho do app: **Lume** (placeholder, o Joao pode trocar depois).
   Package: `com.joao.lume`.
2. **Biblioteca offline via MediaStore**: permissão `READ_MEDIA_AUDIO` com tela de
   pedido guiada e linguagem simples; listar músicas, álbuns e artistas reais do
   aparelho (título, artista, álbum, duração, capa do álbum); busca local instantânea.
   Nada de dados de exemplo disfarçados de reais.
3. **Tela "Tocando agora" com fundo dinâmico pela capa**: Palette API extrai as cores,
   degradê animado atrás, morph suave da paleta ao trocar de faixa, regra 60-30-10,
   base AMOLED preto puro (#000).
4. **Pílula flutuante de vidro + mini-player**: barra de abas em pílula de liquid glass
   (Haze backdrop blur + AGSL RuntimeShader para refração/brilho de borda), ícones
   animados, encolhe ao rolar; abas Início, Biblioteca, Spotify, Busca (busca embaixo);
   mini-player flutuante em vidro logo acima da pílula, expandindo para o
   "Tocando agora". Vidro SÓ nesses elementos flutuantes e nos controles.
5. **Reprodução local com Media3**: ExoPlayer + `MediaSessionService`, fila, play/pause,
   próxima/anterior, embaralhar, repetir, seek com haptic, favorito com burst.
6. **Notificação de mídia + Live Updates**: MediaSession completa; no Android 16,
   notificação promovida contínua (`setRequestPromotedOngoing(true)` + `ProgressStyle`,
   com guarda de versão) para o Now Bar; fallback limpo para a notificação de mídia
   padrão em aparelhos sem suporte.
7. **Completar capas/artistas**: detectar faixas sem capa/artista/álbum; buscar em
   MusicBrainz + Cover Art Archive, reserva iTunes Search API (capa 1000x1000);
   tela de prévia para o usuário confirmar antes de aplicar; cache em Room + arquivos;
   botão "Completar minha biblioteca" com progresso por etapas e tela final de sucesso
   (regra Pico-Fim). Sem rede: mensagem clara, sem quebrar.

Fora desta etapa (só deixar a estrutura pronta, sem implementar): letras LRCLIB,
widget Glance, temporizador de sono, equalizador, crossfade. Não gaste tempo neles agora.

## Spotify (regra dura)

O App Remote SDK precisa de um **client ID do Spotify Developer que só o Joao pode
criar na conta dele**. Portanto:

- NÃO invente credencial, NÃO registre nada, NÃO coloque client ID falso no código.
- Deixe o módulo Spotify atrás de uma interface (`SpotifyController`) com implementação
  stub que reporta "não configurado", e a aba Spotify com a tela de conexão pronta,
  deixando claro o requisito: **Spotify Premium + app do Spotify instalado e logado**.
- O client ID, quando existir, deve ser lido de `local.properties`
  (`spotify.client.id`) via BuildConfig, vazio por padrão. Documente isso no README.
- Nada de baixar música do Spotify nem contornar DRM. Nunca.

## Ambiente de build (VM compartilhada, pouca RAM)

- JDK 17 em `~/.local/jdk17`, Android SDK em `~/.local/android-sdk`
  (platform 36, build-tools 36). Se ainda não existirem quando você começar,
  gere o código completo mesmo assim e compile quando estiverem prontos.
- Limites obrigatórios no `gradle.properties` (a VM tem ~8 GB e outros trabalhos rodando):
  `org.gradle.jvmargs=-Xmx1024m -XX:MaxMetaspaceSize=384m`,
  `org.gradle.workers.max=1`, `kotlin.daemon.jvmargs=-Xmx768m`.
- Compile com: `JAVA_HOME=~/.local/jdk17 ANDROID_HOME=~/.local/android-sdk ./gradlew :app:assembleDebug`
- O APK deve sair em `app/build/outputs/apk/debug/app-debug.apk`.

## Entrega desta etapa

- Código completo do escopo acima, compilando (ou, se travar, o erro exato registrado).
- `README.md` do projeto: como compilar, o que falta do Joao (client ID do Spotify),
  decisões tomadas.
- `PROGRESS.md`: o que foi feito, o que ficou pendente, o que não foi verificado
  em aparelho real. Sem inventar verificação que não aconteceu.
- Anti-slop sempre: sem degradê roxo genérico, sem emoji como ícone, sem card dentro
  de card, rótulos em frase normal, ícones vetoriais consistentes.
